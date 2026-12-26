package com.example.quizhelper.brain

import android.util.Log
import com.example.quizhelper.data.AppSettings
import com.example.quizhelper.perception.ScreenElement
import com.example.quizhelper.perception.ScreenSnapshot

class BrainException(message: String) : Exception(message)

private const val TAG = "AnswerAgent"

/**
 * 两步决策：先解题（solve），再基于解题结果与元素列表选择动作（decide）。
 * 解析失败或动作非法时会把错误信息回传给模型重试一次。
 */
class AnswerAgent(private val settings: AppSettings) {

    suspend fun solve(snapshot: ScreenSnapshot, elements: List<ScreenElement>): SolveResult {
        var feedback: String? = null
        var lastError: String? = null
        var lastRawSnippet = ""
        repeat(2) { attempt ->
            val messages = PromptBuilder.buildSolveMessages(snapshot, elements, feedback)
            val raw = try {
                LlmClient.chat(settings, messages)
            } catch (e: LlmException) {
                throw BrainException(e.message ?: "模型调用失败")
            }
            lastRawSnippet = raw.take(80).replace("\n", " ")
            try {
                return BrainJson.parseSolve(raw)
            } catch (e: Exception) {
                lastError = e.message ?: "解析失败"
                Log.w(TAG, "solve output invalid (attempt ${attempt + 1}): $lastError")
                feedback = if (attempt == 0) {
                    "上次输出无法解析为合法 JSON（$lastError）。请只输出一个 JSON 对象，不要 markdown 代码块或多余文字。"
                } else {
                    null
                }
            }
        }
        throw BrainException("解题输出无效：$lastError（原始输出片段：$lastRawSnippet）")
    }

    suspend fun decide(
        snapshot: ScreenSnapshot,
        elements: List<ScreenElement>,
        solve: SolveResult,
        history: List<ActionRecord>,
        tappedOptions: List<String>,
    ): ActionDecision {
        var feedback: String? = null
        var lastError: String? = null
        repeat(2) { attempt ->
            val messages = PromptBuilder.buildDecideMessages(
                snapshot, elements, solve, history, tappedOptions, settings.submitAnswers, feedback,
            )
            val raw = try {
                LlmClient.chat(settings, messages)
            } catch (e: LlmException) {
                throw BrainException(e.message ?: "模型调用失败")
            }
            try {
                val decision = BrainJson.parseAction(raw)
                val invalid = BrainJson.validateAction(decision, elements)
                if (invalid == null) return decision
                lastError = invalid
                Log.w(TAG, "decide output invalid (attempt ${attempt + 1}): $invalid")
                feedback = if (attempt == 0) {
                    "上次输出无效：$invalid。请只使用元素列表中真实存在的 element_id，并重新输出 JSON。"
                } else {
                    null
                }
            } catch (e: Exception) {
                lastError = e.message ?: "解析失败"
                Log.w(TAG, "decide output not json (attempt ${attempt + 1}): $lastError")
                feedback = if (attempt == 0) {
                    "上次输出无法解析为合法 JSON（$lastError）。请只输出一个 JSON 对象，不要 markdown 代码块或多余文字。"
                } else {
                    null
                }
            }
        }
        throw BrainException("动作决策输出无效：$lastError")
    }
}
