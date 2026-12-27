package com.example.quizhelper.data

/**
 * 应用设置。不内置模型预设，仅使用自定义的 OpenAI 兼容接口配置；
 * 答题步数不设上限；可按需关闭自动提交答案。
 */
data class AppSettings(
    val baseUrl: String = "",
    val apiKey: String = "",
    val textModel: String = "",
    val visionModel: String = "",
    val supportsVision: Boolean = false,
    val confidenceThreshold: Float = 0.7f,
    val stepDelayMs: Int = 500,
    /** 极速解题：请求携带 enable_thinking=false，关闭模型思考过程以加快响应。 */
    val disableThinking: Boolean = true,
    val submitAnswers: Boolean = true,
    val screenshotFallback: Boolean = true,
    val debugLogging: Boolean = false,
    val uiStyle: UiStyle = UiStyle.MD3,
) {
    val apiKeyConfigured: Boolean get() = apiKey.isNotBlank()

    fun sanitized(): AppSettings = copy(
        baseUrl = baseUrl.trim().trimEnd('/'),
        apiKey = apiKey.trim(),
        textModel = textModel.trim(),
        visionModel = visionModel.trim(),
        confidenceThreshold = confidenceThreshold.coerceIn(0.3f, 1.0f),
        stepDelayMs = stepDelayMs.coerceIn(100, 3000),
    )

    fun validate(): List<String> = buildList {
        if (baseUrl.isBlank() || !(baseUrl.startsWith("http://") || baseUrl.startsWith("https://"))) {
            add("Base URL 需要以 http:// 或 https:// 开头")
        }
        if (textModel.isBlank()) add("文本模型名不能为空")
        if (supportsVision && visionModel.isBlank()) add("已启用视觉模型，视觉模型名不能为空")
    }
}
