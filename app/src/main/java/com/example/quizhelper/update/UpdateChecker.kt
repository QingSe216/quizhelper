package com.example.quizhelper.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** GitHub Releases 上的最新版本信息。 */
data class ReleaseInfo(
    val version: String,
    val tagName: String,
    val title: String,
    val notes: String,
    val releaseUrl: String,
    val apkUrl: String?,
    val apkSize: Long = 0L,
)

sealed interface UpdateResult {
    data class UpToDate(val current: String) : UpdateResult
    data class Available(val current: String, val release: ReleaseInfo) : UpdateResult
    data class Failed(val message: String) : UpdateResult
}

/** 通过 GitHub Releases API 检查更新（公开仓库，无需登录）。 */
object UpdateChecker {
    private const val REPO = "QingSe216/quizhelper"
    private const val LATEST_API = "https://api.github.com/repos/$REPO/releases/latest"
    const val REPO_URL = "https://github.com/$REPO"

    fun currentVersion(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull() ?: "0.0.0"

    suspend fun check(context: Context): UpdateResult = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(LATEST_API).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "QuizHelper-Android")
            }
            try {
                val code = conn.responseCode
                if (code != 200) {
                    val msg = when (code) {
                        403, 429 -> "请求过于频繁，请稍后再试"
                        404 -> "尚未发布可用版本"
                        else -> "服务返回 HTTP $code"
                    }
                    return@withContext UpdateResult.Failed(msg)
                }
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val tag = json.optString("tag_name")
                val version = tag.trimStart('v', 'V')
                var apkUrl: String? = null
                var apkSize = 0L
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                            apkUrl = a.optString("browser_download_url").ifBlank { null }
                            apkSize = a.optLong("size")
                            break
                        }
                    }
                }
                val info = ReleaseInfo(
                    version = version,
                    tagName = tag,
                    title = json.optString("name").ifBlank { "v$version" },
                    notes = json.optString("body"),
                    releaseUrl = json.optString("html_url").ifBlank { "$REPO_URL/releases" },
                    apkUrl = apkUrl,
                    apkSize = apkSize,
                )
                val current = currentVersion(context)
                if (compareVersions(version, current) > 0) {
                    UpdateResult.Available(current, info)
                } else {
                    UpdateResult.UpToDate(current)
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            UpdateResult.Failed("网络异常，请检查网络后重试（${e.javaClass.simpleName}）")
        }
    }

    /** 语义化版本比较：a > b 返回正数，相等返回 0，a < b 返回负数。 */
    fun compareVersions(a: String, b: String): Int {
        fun parts(v: String): List<Int> =
            v.trim().trimStart('v', 'V').split('-', '+').first().split('.').map { it.toIntOrNull() ?: 0 }
        val pa = parts(a)
        val pb = parts(b)
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }

    fun openUrl(context: Context, url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
