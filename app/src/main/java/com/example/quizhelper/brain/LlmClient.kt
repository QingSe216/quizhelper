package com.example.quizhelper.brain

import android.util.Log
import com.example.quizhelper.data.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class ChatMessage(val role: String, val content: String)

class LlmException(message: String) : Exception(message)

/**
 * OpenAI 兼容的 Chat Completions 客户端（非流式）。
 * 只依赖 HttpURLConnection；API Key 不写入任何日志或异常信息。
 */
object LlmClient {
    private const val TAG = "LlmClient"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 45_000
    private const val MAX_ATTEMPTS = 3

    // 已确认不接受 enable_thinking 参数的「接口|模型」组合（避免每次都多一次失败请求）
    private val thinkingParamUnsupported = java.util.Collections.synchronizedSet(HashSet<String>())

    suspend fun chat(
        settings: AppSettings,
        messages: List<ChatMessage>,
        temperature: Double = 0.1,
    ): String = withContext(Dispatchers.IO) {
        val endpoint = chatEndpoint(settings.baseUrl)
        val chatKey = endpoint + "|" + settings.textModel
        var useDisableThinking = settings.disableThinking && !thinkingParamUnsupported.contains(chatKey)
        var lastError: String? = null
        var attempt = 1
        while (attempt <= MAX_ATTEMPTS) {
            if (attempt > 1) delay(800L * (attempt - 1))
            val body = buildRequestBody(settings, messages, temperature, useDisableThinking)
            val response = try {
                post(endpoint, settings.apiKey, body)
            } catch (e: IOException) {
                lastError = "网络请求失败：${e.message ?: e.javaClass.simpleName}"
                Log.w(TAG, "attempt $attempt io error: ${e.message}")
                attempt++
                continue
            }
            if (response.code in 200..299) {
                return@withContext parseContent(response.body)
            }
            // 部分 OpenAI 兼容服务不接受 enable_thinking：识别后记住并立即去掉该参数重试，不消耗重试次数
            if (useDisableThinking && response.code in 400..499 && thinkingParamRejected(response.body)) {
                thinkingParamUnsupported.add(chatKey)
                useDisableThinking = false
                Log.i(TAG, "endpoint rejects enable_thinking (HTTP ${response.code}), retry without it")
                continue
            }
            val detail = extractErrorMessage(response.body)
            val suffix = if (detail != null) "：$detail" else ""
            when {
                response.code == 401 || response.code == 403 ->
                    throw LlmException("API Key 无效或无权限（HTTP ${response.code}）$suffix")
                response.code == 429 || response.code >= 500 -> {
                    lastError = "模型服务返回 HTTP ${response.code}$suffix"
                    Log.w(TAG, "attempt $attempt http ${response.code}: $detail")
                    attempt++
                    continue
                }
                else -> throw LlmException("模型服务返回 HTTP ${response.code}$suffix")
            }
        }
        throw LlmException(lastError ?: "模型服务请求失败")
    }

    private fun buildRequestBody(
        settings: AppSettings,
        messages: List<ChatMessage>,
        temperature: Double,
        disableThinking: Boolean,
    ): String = JSONObject().apply {
        put("model", settings.textModel)
        put("stream", false)
        put("temperature", temperature)
        if (disableThinking) put("enable_thinking", false)
        put(
            "messages",
            JSONArray().apply {
                messages.forEach { message ->
                    put(
                        JSONObject().apply {
                            put("role", message.role)
                            put("content", message.content)
                        },
                    )
                }
            },
        )
    }.toString()

    /** 判断 4xx 响应是否因为服务端不认识 enable_thinking 参数。 */
    private fun thinkingParamRejected(body: String): Boolean {
        val text = body.lowercase()
        return text.contains("enable_thinking") || text.contains("unrecognized") || text.contains("unknown") ||
            text.contains("extra") || text.contains("not permitted") || text.contains("unsupported")
    }
    private data class HttpResponse(val code: Int, val body: String)

    private fun post(endpoint: String, apiKey: String, body: String): HttpResponse {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            useCaches = false
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Connection", "keep-alive")
            setRequestProperty("Authorization", "Bearer $apiKey")
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            // 正常读完响应后不调用 disconnect()，让底层连接回到 keep-alive 连接池，
            // 后续解题/决策请求可复用同一条 TCP/TLS 连接，省去每次握手耗时。
            return HttpResponse(code, text)
        } catch (e: Exception) {
            runCatching { conn.disconnect() }
            throw e
        }
    }

    private fun parseContent(body: String): String {
        val json = try {
            JSONObject(body)
        } catch (_: Exception) {
            throw LlmException("模型返回无法解析为 JSON")
        }
        json.optJSONObject("error")?.let { error ->
            throw LlmException("模型服务返回错误：${error.optString("message").take(200)}")
        }
        val choices = json.optJSONArray("choices")
        val message = choices?.optJSONObject(0)?.optJSONObject("message")
        val content = message?.optString("content")?.trim().orEmpty()
        if (content.isBlank()) throw LlmException("模型返回内容为空")
        return content
    }

    private fun extractErrorMessage(body: String): String? = runCatching {
        val json = JSONObject(body)
        json.optJSONObject("error")?.optString("message")?.take(200)?.ifBlank { null }
            ?: json.optString("message").take(200).ifBlank { null }
    }.getOrNull()

    private fun chatEndpoint(baseUrl: String): String {
        val base = baseUrl.trim().trimEnd('/')
        if (base.isBlank()) throw LlmException("Base URL 不能为空")
        return if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
    }
}
