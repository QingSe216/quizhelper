package com.example.quizhelper.update

import android.content.Context
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class DownloadProgress(
    val downloaded: Long = 0L,
    val total: Long = 0L,
    val bytesPerSecond: Long = 0L,
    val source: String = "",
    val threads: Int = 1,
) {
    val fraction: Float
        get() = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    val percent: Int get() = (fraction * 100f).toInt()
    val speedText: String
        get() = when {
            bytesPerSecond >= 1048576L -> String.format(Locale.US, "%.1f MB/s", bytesPerSecond / 1048576f)
            bytesPerSecond >= 1024L -> String.format(Locale.US, "%.0f KB/s", bytesPerSecond / 1024f)
            bytesPerSecond > 0L -> "$bytesPerSecond B/s"
            else -> "--"
        }
}

class DownloadException(message: String) : Exception(message)

/**
 * 简易多线程更新下载器：
 * 1. 并发探测所有候选源（GitHub 直链 + 镜像）下载 64KB 的速度，自动选择最快的可用源；
 * 2. 4 个线程按 1MB 分片并发下载，单片失败自动切换到其他源续传重试；
 * 3. 源不支持 Range 时回退为单线程整文件下载；
 * 4. 实时回调进度、速度与所选下载源。
 */
object UpdateDownloader {
    private const val TAG = "UpdateDownloader"
    const val THREAD_COUNT = 4
    private const val CHUNK_SIZE = 1024L * 1024L
    private const val PROBE_BYTES = 64L * 1024L
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 12_000
    private const val PROBE_CONNECT_TIMEOUT_MS = 3_000
    private const val PROBE_READ_TIMEOUT_MS = 4_000
    private const val MAX_REDIRECTS = 5

    /** 镜像前缀（拼在 GitHub Release 原始下载链接前）；实际使用哪个由测速决定。 */
    private val MIRROR_PREFIXES = listOf(
        "https://ghproxy.net/",
        "https://gh-proxy.com/",
    )

    fun candidateUrls(apkUrl: String): List<String> {
        val result = LinkedHashSet<String>()
        result.add(apkUrl)
        if (apkUrl.startsWith("https://github.com/")) {
            MIRROR_PREFIXES.forEach { prefix -> result.add(prefix + apkUrl) }
        }
        return result.toList()
    }

    data class DownloadResult(val file: File, val source: String, val threads: Int)

    private data class Source(
        val url: String,
        val speedBps: Long,
        val supportsRange: Boolean,
        val total: Long,
    )

    suspend fun download(
        context: Context,
        apkUrl: String,
        destFile: File,
        onProgress: (DownloadProgress) -> Unit,
    ): DownloadResult = withContext(Dispatchers.IO) {
        val active = Collections.synchronizedSet(HashSet<HttpURLConnection>())
        // 协程被取消时立刻断开所有在途连接，让阻塞中的 read() 尽快退出
        val watcher = launch {
            try {
                awaitCancellation()
            } finally {
                synchronized(active) { active.forEach { conn -> runCatching { conn.disconnect() } } }
            }
        }
        var raf: RandomAccessFile? = null
        try {
            onProgress(DownloadProgress(source = "正在测速选择最快镜像…", threads = THREAD_COUNT))
            val candidates = candidateUrls(apkUrl)
            val probes = coroutineScope {
                candidates.map { url -> async { probe(url, active) } }.awaitAll().filterNotNull()
            }
            if (probes.isEmpty()) throw DownloadException("所有下载源均不可用，请检查网络后重试")
            val sorted = probes.sortedByDescending { it.speedBps }
            logSources(sorted)
            val rangeSources = CopyOnWriteArrayList(sorted.filter { it.supportsRange && it.total > 0L })
            val totalRef = AtomicLong(
                rangeSources.firstOrNull()?.total
                    ?: sorted.firstNotNullOfOrNull { src -> src.total.takeIf { it > 0L } }
                    ?: -1L,
            )
            val multiThread = rangeSources.isNotEmpty() && totalRef.get() > 0L
            val threadsUsed = if (multiThread) THREAD_COUNT else 1
            var currentSource = sourceName(if (multiThread) rangeSources.first().url else sorted.first().url)

            // 进度与速度统计
            val emitLock = Any()
            var lastEmitTime = 0L
            var lastEmitBytes = 0L
            var smoothed = 0L
            val done = AtomicLong(0L)
            fun emit(force: Boolean) {
                val snapshot: DownloadProgress
                synchronized(emitLock) {
                    val now = SystemClock.elapsedRealtime()
                    if (!force && now - lastEmitTime < 150L) return
                    val bytes = done.get()
                    val dt = now - lastEmitTime
                    val inst = if (dt > 0L) (bytes - lastEmitBytes) * 1000L / dt else 0L
                    smoothed = if (smoothed <= 0L) inst else (smoothed * 2L + inst) / 3L
                    lastEmitTime = now
                    lastEmitBytes = bytes
                    snapshot = DownloadProgress(bytes, totalRef.get(), smoothed, currentSource, threadsUsed)
                }
                onProgress(snapshot)
            }

            destFile.parentFile?.mkdirs()
            if (destFile.exists()) destFile.delete()

            if (multiThread) {
                val total = totalRef.get()
                val file = RandomAccessFile(destFile, "rw")
                raf = file
                file.setLength(total)
                val chunkCount = ((total + CHUNK_SIZE - 1L) / CHUNK_SIZE).toInt()
                val nextChunk = AtomicInteger(0)
                val workerCount = minOf(THREAD_COUNT, chunkCount).coerceAtLeast(1)
                coroutineScope {
                    val jobs = (0 until workerCount).map {
                        launch {
                            val buf = ByteArray(32 * 1024)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val idx = nextChunk.getAndIncrement()
                                if (idx >= chunkCount) break
                                val start = idx * CHUNK_SIZE
                                val end = minOf(start + CHUNK_SIZE - 1L, total - 1L)
                                var position = start
                                var attempt = 0
                                var lastErr: String? = null
                                while (position <= end) {
                                    currentCoroutineContext().ensureActive()
                                    val source = rangeSources[(idx + attempt) % rangeSources.size]
                                    var failed = false
                                    try {
                                        val conn = open(source.url, position, end, active)
                                        try {
                                            val code = conn.responseCode
                                            if (code != 206) throw DownloadException("HTTP $code")
                                            conn.inputStream.use { input ->
                                                while (position <= end) {
                                                    currentCoroutineContext().ensureActive()
                                                    val want = minOf(buf.size.toLong(), end - position + 1L).toInt()
                                                    val n = input.read(buf, 0, want)
                                                    if (n < 0) break
                                                    if (n == 0) continue
                                                    synchronized(file) {
                                                        file.seek(position)
                                                        file.write(buf, 0, n)
                                                    }
                                                    position += n
                                                    done.addAndGet(n.toLong())
                                                    emit(false)
                                                }
                                            }
                                            if (position <= end) throw DownloadException("连接提前结束")
                                        } finally {
                                            active.remove(conn)
                                            runCatching { conn.disconnect() }
                                        }
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        lastErr = e.message ?: e.javaClass.simpleName
                                        failed = true
                                    }
                                    if (failed) {
                                        // 失败源排到队尾，后续分片优先使用其他更快/可用源
                                        if (rangeSources.size > 1 && rangeSources.remove(source)) rangeSources.add(source)
                                        attempt++
                                        if (attempt > sorted.size + 2) {
                                            throw DownloadException("下载分片 #$idx 失败：${lastErr ?: "未知错误"}")
                                        }
                                        delay(250L * attempt)
                                    } else {
                                        currentSource = sourceName(source.url)
                                    }
                                }
                            }
                        }
                    }
                    jobs.joinAll()
                }
                emit(true)
                if (destFile.length() != total) throw DownloadException("文件大小校验失败，请重试")
                return@withContext DownloadResult(destFile, currentSource, workerCount)
            }

            // 兜底：源不支持 Range 或拿不到文件大小时，回退单线程整文件下载
            var lastErr: String? = null
            for (src in sorted) {
                try {
                    val conn = open(src.url, null, null, active)
                    try {
                        val code = conn.responseCode
                        if (code !in 200..299) throw DownloadException("HTTP $code")
                        val fileTotal = if (src.total > 0L) src.total else conn.contentLengthLong
                        if (fileTotal > 0L) totalRef.set(fileTotal)
                        currentSource = sourceName(src.url)
                        var bytes = 0L
                        val buf = ByteArray(32 * 1024)
                        conn.inputStream.use { input ->
                            FileOutputStream(destFile).use { out ->
                                while (true) {
                                    currentCoroutineContext().ensureActive()
                                    val n = input.read(buf)
                                    if (n < 0) break
                                    if (n == 0) continue
                                    out.write(buf, 0, n)
                                    bytes += n
                                    done.set(bytes)
                                    emit(false)
                                }
                            }
                        }
                        val size = destFile.length()
                        if (fileTotal > 0L && size != fileTotal) throw DownloadException("文件大小校验失败")
                        emit(true)
                        return@withContext DownloadResult(destFile, currentSource, 1)
                    } finally {
                        active.remove(conn)
                        runCatching { conn.disconnect() }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastErr = e.message ?: e.javaClass.simpleName
                }
            }
            throw DownloadException("下载失败：${lastErr ?: "未知错误"}")
        } catch (e: CancellationException) {
            throw e
        } finally {
            watcher.cancel()
            synchronized(active) {
                active.forEach { conn -> runCatching { conn.disconnect() } }
                active.clear()
            }
            runCatching { raf?.close() }
        }
    }

    /** 探测单个源：请求 64KB 测速并解析文件总大小与是否支持 Range。 */
    private fun probe(url: String, active: MutableSet<HttpURLConnection>): Source? {
        var conn: HttpURLConnection? = null
        return try {
            val t0 = SystemClock.elapsedRealtime()
            conn = open(url, 0L, PROBE_BYTES - 1L, active, PROBE_CONNECT_TIMEOUT_MS, PROBE_READ_TIMEOUT_MS)
            val code = conn.responseCode
            if (code !in 200..299) return null
            val range = code == 206
            var total = -1L
            val contentRange = conn.getHeaderField("Content-Range")
            if (contentRange != null) total = contentRange.substringAfterLast(47.toChar()).trim().toLongOrNull() ?: -1L
            if (total <= 0L) total = conn.contentLengthLong.takeIf { it > 0L } ?: -1L
            val buf = ByteArray(16 * 1024)
            var read = 0L
            val limit = if (range) PROBE_BYTES else minOf(PROBE_BYTES, if (total > 0L) total else PROBE_BYTES)
            val input = conn.inputStream
            while (read < limit) {
                val n = input.read(buf, 0, minOf(buf.size.toLong(), limit - read).toInt())
                if (n < 0) break
                read += n
            }
            val ms = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(1L)
            if (read <= 0L) return null
            val bps = read * 1000L / ms
            Log.i(TAG, "probe ${sourceName(url)} speed=${bps}B/s range=$range total=$total")
            Source(url, bps, range, total)
        } catch (e: Exception) {
            Log.w(TAG, "probe ${sourceName(url)} failed: ${e.javaClass.simpleName}: ${e.message}")
            null
        } finally {
            conn?.let {
                active.remove(it)
                runCatching { it.disconnect() }
            }
        }
    }

    /** 手动跟随重定向，保证每一跳都带上 Range 头。 */
    private fun open(
        url: String,
        rangeStart: Long?,
        rangeEnd: Long?,
        active: MutableSet<HttpURLConnection>,
        connectTimeoutMs: Int = CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = READ_TIMEOUT_MS,
    ): HttpURLConnection {
        var current = URL(url)
        var redirects = 0
        while (true) {
            val conn = (current.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                useCaches = false
                setRequestProperty("User-Agent", "QuizHelper-Android")
                setRequestProperty("Accept", "*/*")
                if (rangeStart != null && rangeEnd != null) {
                    setRequestProperty("Range", "bytes=$rangeStart-$rangeEnd")
                }
            }
            val code = try {
                conn.responseCode
            } catch (e: Exception) {
                runCatching { conn.disconnect() }
                throw e
            }
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank() || redirects >= MAX_REDIRECTS) {
                    throw DownloadException("重定向异常（HTTP $code）")
                }
                current = URL(current, location)
                redirects++
                continue
            }
            active.add(conn)
            return conn
        }
    }

    private fun sourceName(url: String): String = try {
        val host = URL(url).host
        if (host.equals("github.com", true) || host.endsWith("githubusercontent.com")) "GitHub 直链" else host
    } catch (e: Exception) {
        "下载源"
    }

    private fun logSources(sources: List<Source>) {
        val text = sources.joinToString { "${sourceName(it.url)}=${it.speedBps}B/s(range=${it.supportsRange},total=${it.total})" }
        Log.i(TAG, "sources: $text")
    }
}
