package com.example.quizhelper.update

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** App 内公告（来源：仓库 docs/announcement.json）。 */
data class Announcement(
    val id: String,
    val title: String,
    val date: String,
    val body: String,
    val linkText: String?,
    val linkUrl: String?,
)

/** 从 GitHub 仓库拉取最新公告（GitHub API 优先，jsDelivr / raw 兜底，均无需登录）。 */
object AnnouncementFetcher {
    private const val API_URL =
        "https://api.github.com/repos/QingSe216/quizhelper/contents/docs/announcement.json"
    private const val JSDELIVR_URL =
        "https://cdn.jsdelivr.net/gh/QingSe216/quizhelper@main/docs/announcement.json"
    private const val RAW_URL =
        "https://raw.githubusercontent.com/QingSe216/quizhelper/main/docs/announcement.json"

    suspend fun fetch(): Announcement? = withContext(Dispatchers.IO) {
        val text = fetchText(API_URL, "application/vnd.github.raw+json")
            ?: fetchText(JSDELIVR_URL, null)
            ?: fetchText(RAW_URL, null)
            ?: return@withContext null
        try {
            val json = JSONObject(text)
            val id = json.optString("id").ifBlank { return@withContext null }
            val title = json.optString("title").ifBlank { "公告" }
            Announcement(
                id = id,
                title = title,
                date = json.optString("date"),
                body = json.optString("body"),
                linkText = json.optString("link_text").ifBlank { null },
                linkUrl = json.optString("link_url").ifBlank { null },
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun fetchText(url: String, accept: String?): String? {
        try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                requestMethod = "GET"
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", "QuizHelper-Android")
                if (accept != null) setRequestProperty("Accept", accept)
            }
            try {
                val code = conn.responseCode
                if (code != 200) {
                    Log.w("QuizAnn", "GET $url -> HTTP $code")
                    return null
                }
                return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Log.w("QuizAnn", "GET $url failed: ${e.javaClass.simpleName}: ${e.message}")
            return null
        }
    }
    /** 将公告正文的简单 Markdown 清洗为易读纯文本。 */
    fun readableBody(body: String): String {
        val sb = StringBuilder()
        for (raw in body.lines()) {
            var line = raw.trim()
            if (line.isEmpty()) {
                if (sb.isNotEmpty() && !sb.endsWith("\n")) sb.append('\n')
                continue
            }
            line = line.replace("**", "")
            line = line.trimStart('#').trimStart()
            if (line.startsWith(">")) line = line.trimStart('>').trim()
            if (line.startsWith("- ") || line.startsWith("* ")) line = "• " + line.substring(2)
            if (line.isBlank()) continue
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append(line)
        }
        return sb.toString().trim()
    }
}
