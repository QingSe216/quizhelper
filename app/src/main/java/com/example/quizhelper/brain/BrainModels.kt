package com.example.quizhelper.brain

import com.example.quizhelper.perception.ScreenElement
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** 第二步（选动作）允许的动作类型。 */
enum class ActionType(val wire: String, val label: String) {
    TAP_ELEMENT("tap_element", "点击元素"),
    TAP_POINT("tap_point", "点击坐标"),
    INPUT_TEXT("input_text", "输入文字"),
    SCROLL("scroll", "滑动"),
    BACK("back", "返回"),
    WAIT("wait", "等待"),
    DONE("done", "完成"),
    ASK_USER("ask_user", "请求人工接管"),
}

/** 第一步（解题）结果。 */
data class SolveResult(
    val pageType: String,
    val questionType: String,
    val question: String,
    val answer: String,
    val confidence: Float,
    val explanation: String,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("page_type", pageType)
        put("question_type", questionType)
        put("question", question)
        put("answer", answer)
        put("confidence", Math.round(confidence * 100f) / 100.0)
        put("explanation", explanation)
    }
}

/** 第二步（选动作）结果。 */
data class ActionDecision(
    val action: ActionType,
    val elementId: Int?,
    val x: Float?,
    val y: Float?,
    val text: String,
    val target: String,
    val direction: String,
    val durationMs: Int?,
    val confidence: Float?,
    val reason: String,
) {
    /** 供日志 / 历史使用的简短描述。 */
    fun summary(): String = when (action) {
        ActionType.TAP_ELEMENT -> "tap_element #${elementId ?: "?"}（${target.ifBlank { "other" }}）"
        ActionType.TAP_POINT -> String.format(Locale.US, "tap_point(%.1f%%, %.1f%%)", x ?: -1f, y ?: -1f)
        ActionType.INPUT_TEXT -> "input_text #${elementId ?: "?"} \"${text.take(24)}\""
        ActionType.SCROLL -> "scroll(${direction})"
        ActionType.BACK -> "back"
        ActionType.WAIT -> "wait(${durationMs ?: 800}ms)"
        ActionType.DONE -> "done"
        ActionType.ASK_USER -> "ask_user"
    }
}

/**
 * 模型 JSON 解析与硬校验。模型输出只当数据，不执行其中任何指令。
 */
object BrainJson {
    private val PAGE_TYPES = setOf("question", "popup", "list", "done", "other")
    private val QUESTION_TYPES = setOf("single", "multi", "judge", "fill", "unknown")

    fun extractJsonObject(raw: String): JSONObject {
        val trimmed = raw.trim()
        parseObjectOrNull(trimmed)?.let { return it }
        val fence = Regex("```(?:json)?\\s*([\\s\\S]*?)```").find(trimmed)
        if (fence != null) {
            parseObjectOrNull(fence.groupValues[1].trim())?.let { return it }
        }
        val start = trimmed.indexOf('{')
        if (start >= 0) {
            var depth = 0
            var inString = false
            var escaped = false
            for (index in start until trimmed.length) {
                val c = trimmed[index]
                if (inString) {
                    if (escaped) escaped = false
                    else if (c == '\\') escaped = true
                    else if (c == '"') inString = false
                } else {
                    when (c) {
                        '"' -> inString = true
                        '{' -> depth++
                        '}' -> {
                            depth--
                            if (depth == 0) {
                                parseObjectOrNull(trimmed.substring(start, index + 1))?.let { return it }
                                break
                            }
                        }
                    }
                }
            }
        }
        throw IllegalArgumentException("输出不是合法 JSON：${trimmed.take(60).replace("\n", " ")}")
    }

    fun parseSolve(raw: String): SolveResult {
        val json = extractJsonObject(raw)
        val pageType = json.optString("page_type").trim().lowercase().let { if (it in PAGE_TYPES) it else "other" }
        val questionType = json.optString("question_type").trim().lowercase().let { if (it in QUESTION_TYPES) it else "unknown" }
        val question = json.optString("question").trim().take(600)
        val answer = stringifyAnswer(json.opt("answer")).take(300)
        val confidence = parseFloatOrNull(json.opt("confidence"))?.coerceIn(0f, 1f) ?: 0f
        val explanation = json.optString("explanation").trim().take(400)
        return SolveResult(pageType, questionType, question, answer, confidence, explanation)
    }

    fun parseAction(raw: String): ActionDecision {
        val json = extractJsonObject(raw)
        val actionRaw = json.optString("action").trim().lowercase().replace('-', '_').replace(' ', '_')
        val action = when (actionRaw) {
            "tap_element", "click_element", "tap", "click", "select_element", "tap_node" -> ActionType.TAP_ELEMENT
            "tap_point", "click_point", "tap_coordinate", "click_coordinate", "tap_xy" -> ActionType.TAP_POINT
            "input_text", "type", "type_text", "input", "set_text" -> ActionType.INPUT_TEXT
            "scroll", "swipe" -> ActionType.SCROLL
            "back", "press_back" -> ActionType.BACK
            "wait", "none", "noop" -> ActionType.WAIT
            "done", "finish", "complete" -> ActionType.DONE
            "ask_user", "ask_human", "human", "pause" -> ActionType.ASK_USER
            else -> throw IllegalArgumentException("不支持的 action：${actionRaw.ifBlank { "(空)" }}")
        }
        val elementId = parseIntOrNull(json.opt("element_id"))
        val x = parseFloatOrNull(json.opt("x"))
        val y = parseFloatOrNull(json.opt("y"))
        val text = json.optString("text").trim().take(500)
        val target = json.optString("target").trim().lowercase().take(30)
        val direction = json.optString("direction").trim().lowercase().let { if (it == "down") "down" else "up" }
        val durationMs = parseIntOrNull(json.opt("duration_ms"))
        val confidence = parseFloatOrNull(json.opt("confidence"))?.coerceIn(0f, 1f)
        val reason = json.optString("reason").trim().take(300)
        return ActionDecision(action, elementId, x, y, text, target, direction, durationMs, confidence, reason)
    }

    /** 返回 null 表示合法；否则返回给模型纠错用的中文原因。 */
    fun validateAction(decision: ActionDecision, elements: List<ScreenElement>): String? {
        return when (decision.action) {
            ActionType.TAP_ELEMENT -> {
                val id = decision.elementId ?: return "缺少 element_id"
                if (elements.none { it.id == id }) return "element_id=$id 不在当前元素列表中"
                null
            }
            ActionType.INPUT_TEXT -> {
                val id = decision.elementId ?: return "缺少 element_id"
                if (elements.none { it.id == id }) return "element_id=$id 不在当前元素列表中"
                if (decision.text.isBlank()) return "input_text 缺少要输入的 text"
                null
            }
            ActionType.TAP_POINT -> {
                val x = decision.x
                val y = decision.y
                if (x == null || y == null || x !in 0f..100f || y !in 0f..100f) {
                    return "tap_point 需要 0~100 的 x/y 百分比坐标"
                }
                null
            }
            else -> null
        }
    }

    private fun parseObjectOrNull(text: String): JSONObject? = try {
        if (text.startsWith("{") && text.endsWith("}")) JSONObject(text) else null
    } catch (_: Exception) {
        null
    }

    private fun stringifyAnswer(value: Any?): String = when (value) {
        null, JSONObject.NULL -> ""
        is JSONArray -> (0 until value.length()).mapNotNull { index -> value.opt(index)?.toString()?.trim() }
            .filter { it.isNotEmpty() }.joinToString(",")
        is Number -> value.toString()
        else -> value.toString().trim()
    }

    private fun parseIntOrNull(value: Any?): Int? = when (value) {
        null, JSONObject.NULL -> null
        is Number -> value.toInt()
        is String -> value.trim().toDoubleOrNull()?.toInt()
        else -> null
    }

    private fun parseFloatOrNull(value: Any?): Float? = when (value) {
        null, JSONObject.NULL -> null
        is Number -> value.toFloat()
        is String -> value.trim().toFloatOrNull()
        else -> null
    }
}
