package com.example.quizhelper.engine

import android.os.SystemClock
import android.util.Log
import com.example.quizhelper.brain.ActionDecision
import com.example.quizhelper.brain.ActionRecord
import com.example.quizhelper.brain.ActionType
import com.example.quizhelper.brain.AnswerAgent
import com.example.quizhelper.brain.BrainException
import com.example.quizhelper.brain.SolveResult
import com.example.quizhelper.data.AppSettings
import com.example.quizhelper.perception.OcrFallback
import com.example.quizhelper.perception.ScreenElement
import com.example.quizhelper.perception.ScreenSnapshot
import com.example.quizhelper.perception.ScreenSnapshotter
import com.example.quizhelper.service.QuizAccessibilityService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

enum class EngineStatus { IDLE, RUNNING, PAUSED, COMPLETED, FAILED, STOPPED }

enum class EnginePhase(val label: String) {
    IDLE("待机"),
    CAPTURE("读取屏幕"),
    SOLVE("解题"),
    DECIDE("决策"),
    ACT("执行动作"),
    WAIT("等待界面"),
    PAUSED("已暂停"),
}

data class EngineLogEntry(val time: Long, val step: Int, val kind: String, val message: String)

data class EngineState(
    val status: EngineStatus = EngineStatus.IDLE,
    val phase: EnginePhase = EnginePhase.IDLE,
    val step: Int = 0,
    val message: String = "",
    val pauseReason: String? = null,
    val question: String? = null,
    val answer: String? = null,
    val confidence: Float? = null,
    val lastAction: String? = null,
    val logs: List<EngineLogEntry> = emptyList(),
)

/**
 * 答题循环状态机：读取快照 -> 解题（第一步）-> 选动作（第二步）-> 校验 -> 执行 -> 等待界面稳定 -> 下一步。
 * 支持手动暂停/继续/停止、低置信度暂停、动作无变化卡住暂停；不设最大步数上限。
 */
object QuizEngine {
    private const val TAG = "QuizEngine"
    const val APP_PACKAGE = "com.example.quizhelper"
    const val CONTROL_TAG = "qh_ctrl_"
    const val DEMO_TAG = "qh_demo_"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(EngineState())
    val state: StateFlow<EngineState> = _state.asStateFlow()

    private var job: Job? = null

    @Volatile
    private var paused = false

    @Volatile
    private var skipConfidenceFor: String? = null

    fun start(settings: AppSettings) {
        if (job?.isActive == true) return
        val configError = when {
            !settings.apiKeyConfigured -> "未配置 API Key，请先到“设置”页填写并保存"
            QuizAccessibilityService.instance == null -> "无障碍服务未连接，请先到“权限引导”开启答题助手的无障碍服务"
            else -> null
        }
        if (configError != null) {
            _state.value = EngineState(
                status = EngineStatus.FAILED,
                message = configError,
                logs = listOf(EngineLogEntry(System.currentTimeMillis(), 0, "ERROR", configError)),
            )
            return
        }
        paused = false
        skipConfidenceFor = null
        _state.value = EngineState(
            status = EngineStatus.RUNNING,
            phase = EnginePhase.CAPTURE,
            message = "开始答题，正在读取屏幕…",
        )
        job = scope.launch {
            try {
                delay(120)
                runLoop(settings)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message ?: "未知错误（${e.javaClass.simpleName}）"
                appendLog(_state.value.step, "ERROR", msg)
                _state.update { it.copy(status = EngineStatus.FAILED, phase = EnginePhase.IDLE, message = msg, pauseReason = null) }
            }
        }
    }

    fun pause(reason: String = "用户手动暂停") {
        if (_state.value.status != EngineStatus.RUNNING) return
        paused = true
        _state.update { it.copy(status = EngineStatus.PAUSED, phase = EnginePhase.PAUSED, pauseReason = reason, message = reason) }
        appendLog(_state.value.step, "PAUSE", reason)
    }

    fun resume() {
        if (_state.value.status != EngineStatus.PAUSED) return
        paused = false
    }

    fun stop() {
        paused = false
        job?.cancel()
        job = null
        val current = _state.value.status
        if (current == EngineStatus.RUNNING || current == EngineStatus.PAUSED) {
            _state.update { it.copy(status = EngineStatus.STOPPED, phase = EnginePhase.IDLE, message = "已手动停止", pauseReason = null) }
            appendLog(_state.value.step, "STOP", "已手动停止")
        }
    }

    fun reset() {
        stop()
        paused = false
        skipConfidenceFor = null
        _state.value = EngineState()
    }

    private suspend fun checkpoint() {
        if (paused) {
            while (paused) delay(100)
        }
        if (_state.value.status == EngineStatus.PAUSED) {
            _state.update {
                it.copy(status = EngineStatus.RUNNING, phase = EnginePhase.CAPTURE, pauseReason = null, message = "继续运行…")
            }
        }
    }

    private suspend fun pauseAndWait(reason: String) {
        if (!paused) {
            paused = true
            _state.update {
                it.copy(status = EngineStatus.PAUSED, phase = EnginePhase.PAUSED, pauseReason = reason, message = reason)
            }
            appendLog(_state.value.step, "PAUSE", reason)
        }
        checkpoint()
    }

    private fun complete(message: String) {
        appendLog(_state.value.step, "DONE", message)
        _state.update {
            it.copy(status = EngineStatus.COMPLETED, phase = EnginePhase.IDLE, message = message, pauseReason = null)
        }
    }

    private fun appendLog(step: Int, kind: String, message: String) {
        Log.i(TAG, "step=$step [$kind] $message")
        _state.update { current ->
            current.copy(logs = (current.logs + EngineLogEntry(System.currentTimeMillis(), step, kind, message)).takeLast(120))
        }
    }

    private suspend fun runLoop(settings: AppSettings) {
        val agent = AnswerAgent(settings)
        val history = ArrayDeque<ActionRecord>()
        val tappedOptions = ArrayList<String>()
        val tappedLetters = LinkedHashSet<String>()
        var currentSolve: SolveResult? = null
        var lastSnapshotSignature: Int? = null
        var unchangedStreak = 0
        var autoFinishScrolls = 0
        var lastActionProgressed = false
        var step = 0

        // 不设最大步数上限：持续运行直到完成、出错或被手动停止
        while (true) {
            checkpoint()
            if (!currentCoroutineContext().isActive) return
            step++
            _state.update { it.copy(step = step, phase = EnginePhase.CAPTURE, message = "第 $step 步：读取屏幕…") }

            // ---------- 1. 读取屏幕 ----------
            val raw = captureSnapshot()
            val service = QuizAccessibilityService.instance
            if (service == null || raw.error != null || raw.elements.isEmpty()) {
                val reason = when {
                    service == null -> "无障碍服务已断开，请重新开启无障碍服务后点“继续”"
                    raw.error != null -> "读取屏幕失败：${raw.error}"
                    else -> "当前屏幕没有可识别的元素，已暂停"
                }
                step--
                pauseAndWait(reason)
                continue
            }
            val baseElements = filterEngineElements(raw.elements)
            val baseSnapshot = raw.copy(elements = baseElements)

            // 仅针对本应用内置演示页的安全保护：控制条元素已过滤，若连演示元素都没有说明离开了演示页
            if (baseSnapshot.packageName == APP_PACKAGE && baseElements.none { it.viewId.contains(DEMO_TAG) }) {
                step--
                pauseAndWait("当前屏幕不是答题演示页（可能返回了其他页面），请回到答题演示页后点“继续”")
                continue
            }
            if (baseElements.isEmpty()) {
                step--
                pauseAndWait("过滤控制元素后当前屏幕没有可识别元素，已暂停")
                continue
            }
            // 独立“答题演示”App 与内置演示页共用 qh_demo_done 标记，任意包名都识别完成页
            if (baseElements.any { it.viewId.contains("${DEMO_TAG}done") }) {
                appendLog(step, "INFO", "演示页显示全部完成")
                complete("答题演示页显示全部完成")
                return
            }

            // ---------- 1.5 截图 OCR 兜底：学习通等网页题的选项正文不在无障碍节点树里 ----------
            val letterOnlyRows = OcrFallback.hasLetterOnlyOptionRows(baseElements)
            val needOcr = OcrFallback.needsFallback(baseElements)
            if (letterOnlyRows && !settings.screenshotFallback) {
                step--
                pauseAndWait("当前页面选项文字不在无障碍节点树中（网页自绘）。请在设置中开启“截图 OCR 兜底”后点“继续”")
                continue
            }
            var elements = baseElements
            var snapshot = baseSnapshot
            if (needOcr && settings.screenshotFallback) {
                _state.update { it.copy(phase = EnginePhase.CAPTURE, message = "第 $step 步：节点树缺少文字，截图 OCR 识别中…") }
                val ocr = OcrFallback.enrich(service, baseSnapshot, settings.debugLogging)
                if (ocr.addedCount > 0) {
                    elements = ocr.snapshot.elements
                    snapshot = ocr.snapshot
                    appendLog(step, "INFO", "节点树文字不足，截图 OCR 补全了 ${ocr.addedCount} 段文字")
                } else if (letterOnlyRows) {
                    step--
                    appendLog(step, "WARN", "截图 OCR 未补全选项文字：${ocr.error ?: "未识别到文字"}")
                    pauseAndWait("当前页面选项文字不在无障碍节点树中，截图 OCR 未能补全（${ocr.error ?: "未识别到选项文字"}）；请保持屏幕点亮后点“继续”重试")
                    continue
                }
            }

            val signature = pageSignature(baseElements)
            val previousSignature = lastSnapshotSignature
            if (previousSignature != null) {
                // 上一步若刚新选中一个选项（网页自绘选项不会改变无障碍节点树），视为有效进展，不累计卡住。
                if (signature == previousSignature && !lastActionProgressed) unchangedStreak++ else unchangedStreak = 0
            } else {
                unchangedStreak = 0
            }
            lastActionProgressed = false
            lastSnapshotSignature = signature
            if (unchangedStreak >= 2) {
                unchangedStreak = 0
                pauseAndWait("连续 2 步页面没有变化（动作可能未生效或重复点击），已暂停")
            }
            if (!currentCoroutineContext().isActive) return

            if (settings.debugLogging) {
                Log.d(TAG, "step=$step snapshot pkg=${snapshot.packageName} elements=${elements.size}")
                Log.d(TAG, "step=$step elements:\n${elements.joinToString("\n") { "#${it.id} ${it.text} | ${it.description}" }}")
            }

            // ---------- 2. 第一步：解题（题干仍在屏幕上时复用同题结果，避免同一道题重复调用模型） ----------
            val pageText = normalizeText(elements.joinToString("\n") { "${it.text} ${it.description}" })
            val cached = currentSolve?.takeIf {
                it.pageType == "question" && it.question.isNotBlank() && it.answer.isNotBlank() &&
                    questionStillOnScreen(pageText, it.question)
            }
            val solve: SolveResult
            val reused: Boolean
            if (cached != null) {
                solve = cached
                reused = true
            } else {
                _state.update { it.copy(phase = EnginePhase.SOLVE, message = "第 $step 步：模型解题中…") }
                solve = agent.solve(snapshot, elements)
                reused = false
                val previousQuestion = currentSolve?.question.orEmpty()
                if (solve.pageType != "question" || (previousQuestion.isNotBlank() && previousQuestion != solve.question)) {
                    tappedOptions.clear()
                    tappedLetters.clear()
                }
                currentSolve = solve
            }
            val confText = String.format(Locale.US, "%.2f", solve.confidence)
            appendLog(step, "SOLVE", buildString {
                append("解题[${solve.pageType}/${solve.questionType}]")
                if (solve.question.isNotBlank()) append(" 题干=${solve.question.take(40)}")
                if (solve.answer.isNotBlank()) append(" 答案=${solve.answer}")
                append(" 置信度=$confText")
                if (reused) append("（复用同题结果）")
            })
            _state.update {
                it.copy(
                    phase = EnginePhase.SOLVE,
                    question = solve.question.ifBlank { null },
                    answer = solve.answer.ifBlank { null },
                    confidence = solve.confidence,
                )
            }
            if (solve.pageType == "done") {
                complete("模型判断页面已完成：${solve.explanation.ifBlank { "答题结束" }}")
                return
            }

            // 置信度阈值：低于阈值时暂停，用户点“继续”后对当前题放行一次
            val questionKey = normalizeText(solve.question)
            if (solve.pageType == "question" && solve.answer.isNotBlank() &&
                solve.confidence < settings.confidenceThreshold && skipConfidenceFor != questionKey
            ) {
                pauseAndWait(
                    "置信度 $confText 低于阈值 ${String.format(Locale.US, "%.2f", settings.confidenceThreshold)}（答案 ${solve.answer}），请人工确认后点“继续”",
                )
                skipConfidenceFor = questionKey
                if (!currentCoroutineContext().isActive) return
            }

            checkpoint()

            // ---------- 3. 第二步：选动作（常见选择题走本地直选，省去一次模型决策调用） ----------
            val finishScrollsBefore = autoFinishScrolls
            val fast: FastDecision? = if (solve.pageType == "question") {
                fastDecide(elements, solve, tappedLetters, tappedOptions, finishScrollsBefore)
            } else {
                null
            }
            val decision: ActionDecision
            var fastTappedLetter: String? = null
            var fastCountScroll = false
            if (fast != null) {
                decision = fast.decision
                fastTappedLetter = fast.tappedLetter
                fastCountScroll = fast.countFinishScroll
                appendLog(step, "DECIDE", "决策（本地直选，跳过模型）：${decision.summary()}${if (decision.reason.isNotBlank()) "（${decision.reason.take(50)}）" else ""}")
                _state.update { it.copy(lastAction = decision.summary()) }
            } else {
                _state.update { it.copy(phase = EnginePhase.DECIDE, message = "第 $step 步：模型决策动作中…") }
                decision = try {
                    agent.decide(snapshot, elements, solve, history.toList(), tappedOptions.toList())
                } catch (e: BrainException) {
                    throw e
                }
                appendLog(step, "DECIDE", "决策：${decision.summary()}${if (decision.reason.isNotBlank()) "（${decision.reason.take(50)}）" else ""}")
                _state.update { it.copy(lastAction = decision.summary()) }
            }

            // ---------- 4. 执行动作 ----------
            checkpoint()
            if (decision.action == ActionType.DONE) {
                complete("模型判断任务完成：${decision.reason.ifBlank { "done" }}")
                return
            }
            if (decision.action == ActionType.ASK_USER) {
                // 兜底：模型以为作答完成/找不到下一题而请求人工，但屏幕上看不到提交按钮时，
                // 不直接暂停：先自动点可见的“下一题/继续”，否则向下滑动寻找（长材料题按钮在首屏下方）。
                if (finishAskPattern.containsMatchIn(decision.reason)) {
                    val nextButton = findButton(elements, nextButtonPattern)
                    val submitButton = findButton(elements, submitButtonPattern)
                    if (nextButton != null && submitButton == null) {
                        val label = elementRowLabel(nextButton, elements).ifBlank { "下一题" }
                        val autoNext = ActionDecision(
                            action = ActionType.TAP_ELEMENT,
                            elementId = nextButton.id,
                            x = null,
                            y = null,
                            text = "",
                            target = "next",
                            direction = "up",
                            durationMs = null,
                            confidence = decision.confidence,
                            reason = "auto: 点击下一题继续",
                        )
                        _state.update { it.copy(phase = EnginePhase.ACT, message = "第 $step 步：点击「$label」继续…") }
                        val outcome = ActionExecutor.execute(service, snapshot, autoNext)
                        appendLog(step, if (outcome.success) "INFO" else "WARN", "作答完成后未点击「$label」，已自动点击 → ${outcome.summary}")
                        history.addLast(ActionRecord(step, "点击「$label」 → ${outcome.summary}"))
                        trimHistory(history)
                        autoFinishScrolls = 0
                        _state.update { it.copy(lastAction = "点击「$label」 → ${outcome.summary}") }
                        _state.update { it.copy(phase = EnginePhase.WAIT, message = "第 $step 步：等待界面稳定…") }
                        waitForUiSettled(settings.stepDelayMs, signature, expectChange = true)
                        continue
                    }
                    if (nextButton == null && submitButton == null) {
                        if (autoFinishScrolls < MAX_AUTO_FINISH_SCROLLS) {
                            autoFinishScrolls++
                            appendLog(step, "INFO", "作答后屏幕未显示“下一题/提交”按钮，自动向下滑动查找（第 $autoFinishScrolls 次）")
                            val autoScroll = ActionDecision(
                                action = ActionType.SCROLL,
                                elementId = null,
                                x = null,
                                y = null,
                                text = "",
                                target = "other",
                                direction = "up",
                                durationMs = null,
                                confidence = decision.confidence,
                                reason = "auto: 下滑查找下一题/提交",
                            )
                            _state.update { it.copy(phase = EnginePhase.ACT, message = "第 $step 步：下滑查找下一题…") }
                            val outcome = ActionExecutor.execute(service, snapshot, autoScroll)
                            appendLog(step, if (outcome.success) "ACT" else "WARN", "执行：自动 scroll(up) → ${outcome.summary}")
                            history.addLast(ActionRecord(step, "scroll(up) → ${outcome.summary}"))
                            trimHistory(history)
                            _state.update { it.copy(lastAction = "scroll(up) → ${outcome.summary}") }
                            _state.update { it.copy(phase = EnginePhase.WAIT, message = "第 $step 步：等待界面稳定…") }
                            waitForUiSettled(settings.stepDelayMs)
                            continue
                        } else {
                            autoFinishScrolls = 0
                            appendLog(step, "PAUSE", "已自动下滑 $MAX_AUTO_FINISH_SCROLLS 次仍未找到“下一题/提交”按钮，暂停等待人工")
                            pauseAndWait("已自动下滑查找但仍未找到“下一题/提交”按钮，请人工检查页面后点“继续”")
                            if (!currentCoroutineContext().isActive) return
                            continue
                        }
                    }
                }
                history.addLast(ActionRecord(step, "ask_user：${decision.reason.take(60).ifBlank { "请求人工接管" }}"))
                trimHistory(history)
                pauseAndWait("需要人工接管：${decision.reason.ifBlank { "模型建议暂停" }}")
                if (!currentCoroutineContext().isActive) return
                continue
            }
            autoFinishScrolls = if (fastCountScroll) finishScrollsBefore + 1 else 0
            // 设置为“不自动提交答案”时，硬性拦截提交/交卷/完成类点击
            if (!settings.submitAnswers) {
                val submitLabel = submitIntentLabel(decision, elements)
                if (submitLabel != null) {
                    appendLog(step, "PAUSE", "不自动提交：已拦截点击「$submitLabel」，等待手动提交")
                    pauseAndWait("当前设置为“不自动提交答案”，已拦截点击「$submitLabel」；请检查后手动提交，再点“继续”")
                    if (!currentCoroutineContext().isActive) return
                    continue
                }
            }
            _state.update { it.copy(phase = EnginePhase.ACT, message = "第 $step 步：执行 ${decision.summary()}…") }
            val outcome = if (decision.action == ActionType.WAIT) {
                val waitMs = (decision.durationMs ?: 800).coerceIn(200, 3000)
                delay(waitMs.toLong())
                ExecutionOutcome(true, "等待 ${waitMs}ms")
            } else {
                ActionExecutor.execute(service, snapshot, decision)
            }
            appendLog(step, if (outcome.success) "ACT" else "WARN", "执行：${decision.summary()} → ${outcome.summary}")
            history.addLast(ActionRecord(step, "${decision.summary()} → ${outcome.summary}"))
            trimHistory(history)
            if (fastTappedLetter != null && outcome.success) {
                tappedLetters.add(fastTappedLetter)
            }
            if (decision.action == ActionType.TAP_ELEMENT && decision.target == "option" && outcome.success) {
                elements.firstOrNull { it.id == decision.elementId }?.let { element ->
                    val label = element.displayText.ifBlank {
                        elements.firstOrNull { child -> child.clickableAncestorId == element.id && child.displayText.isNotBlank() }
                            ?.displayText.orEmpty()
                    }.take(40)
                    if (label.isNotBlank() && tappedOptions.none { it == label }) {
                        tappedOptions.add(label)
                        // 学习通等网页自绘选项点选后无障碍节点树不会变化（选中态不在节点树里），
                        // 把“新选中一个选项”视为有效进展，避免多选时被误判为页面没有变化而暂停。
                        lastActionProgressed = true
                    }
                }
            }
            _state.update { it.copy(lastAction = "${decision.summary()} → ${outcome.summary}") }

            // ---------- 5. 等待界面稳定 ----------
            _state.update { it.copy(phase = EnginePhase.WAIT, message = "第 $step 步：等待界面稳定…") }
            // 导航类动作（下一题 / 提交 / 关闭弹窗 / 滑动 / 返回 / 输入）以页面真正变化为准，避免切页慢时重复点击
            val expectUiChange = decision.action == ActionType.SCROLL ||
                decision.action == ActionType.BACK ||
                decision.action == ActionType.INPUT_TEXT ||
                decision.target == "next" || decision.target == "submit" || decision.target == "popup_close"
            waitForUiSettled(settings.stepDelayMs, signature, expectChange = expectUiChange)
        }

    }

    private data class FastDecision(
        val decision: ActionDecision,
        val tappedLetter: String? = null,
        val countFinishScroll: Boolean = false,
    )

    private data class OptionTarget(val targetId: Int, val selected: Boolean, val label: String)

    private val optionLabelRegex = Regex("""^(已选\s*)?([A-H])\s*[\.．、:：]\s*(\S.*)$""")
    private val ocrOptionLabelRegex = Regex("""^([A-H])\s+(\S.*)$""")
    private val singleLetterRegex = Regex("^[A-H]$")
    private val answerLetterTokenRegex = Regex("""^[（(]?([A-H])[）)]?$""")
    private val answerLetterCompactRegex = Regex("""^[（(]?([A-H]{1,4})[）)]?$""")
    private val tappedLetterRegex = Regex("""^\s*(?:已选\s*)?([A-H])(?:$|[\s\.．、:：])""")

    /**
     * 常见选择题本地直选：解题答案已是字母（如 B 或 A,C）时，直接把字母映射到屏幕选项，依次点选后再点“下一题”；
     * 只有条件全部确定时才返回决策，否则返回 null 交回模型决策（填空题、判断题、弹窗、提交页等仍走模型）。
     */
    private fun fastDecide(
        elements: List<ScreenElement>,
        solve: SolveResult,
        tappedLetters: Set<String>,
        tappedOptions: List<String>,
        finishScrolls: Int,
    ): FastDecision? {
        if (solve.pageType != "question" || solve.answer.isBlank()) return null
        if (solve.questionType != "single" && solve.questionType != "multi") return null
        val wanted = parseAnswerLetters(solve.answer) ?: return null
        if (wanted.isEmpty()) return null
        if (solve.questionType == "single" && wanted.size != 1) return null
        val options = buildOptionMap(elements)
        if (options.size < 2) return null
        if (wanted.any { it !in options }) return null

        val handled = LinkedHashSet<String>()
        handled.addAll(tappedLetters)
        handled.addAll(options.filterValues { it.selected }.keys)
        for (label in tappedOptions) {
            optionLetterOf(label)?.let { handled.add(it) }
        }
        val pending = wanted.filter { it !in handled }
        if (pending.isNotEmpty()) {
            val letter = pending.first()
            val option = options.getValue(letter)
            return FastDecision(
                decision = ActionDecision(
                    action = ActionType.TAP_ELEMENT,
                    elementId = option.targetId,
                    x = null,
                    y = null,
                    text = "",
                    target = "option",
                    direction = "up",
                    durationMs = null,
                    confidence = solve.confidence,
                    reason = "auto: 选择选项 $letter",
                ),
                tappedLetter = letter,
            )
        }

        val nextButton = findButton(elements, nextButtonPattern)
        val submitButton = findButton(elements, submitButtonPattern)
        if (nextButton != null && submitButton == null) {
            val label = elementRowLabel(nextButton, elements).ifBlank { "下一题" }
            return FastDecision(
                decision = ActionDecision(
                    action = ActionType.TAP_ELEMENT,
                    elementId = nextButton.id,
                    x = null,
                    y = null,
                    text = "",
                    target = "next",
                    direction = "up",
                    durationMs = null,
                    confidence = solve.confidence,
                    reason = "auto: 完成本题点击 $label",
                ),
            )
        }
        if (nextButton == null && submitButton == null && finishScrolls < MAX_AUTO_FINISH_SCROLLS) {
            return FastDecision(
                decision = ActionDecision(
                    action = ActionType.SCROLL,
                    elementId = null,
                    x = null,
                    y = null,
                    text = "",
                    target = "other",
                    direction = "up",
                    durationMs = null,
                    confidence = solve.confidence,
                    reason = "auto: 下滑查找下一题",
                ),
                countFinishScroll = true,
            )
        }
        return null
    }

    /** 解析“A”“A,C”“ABC”等字母答案；无法可靠解析时返回 null（交回模型决策）。 */
    private fun parseAnswerLetters(answer: String): List<String>? {
        val normalized = answer.trim().uppercase(Locale.ROOT)
            .replace(Regex("""[\s　]"""), "")
            .replace(Regex("""^(?:正确答案|答案|答)[:：]?"""), "")
            .replace("，", ",").replace("、", ",").replace("；", ",").replace(";", ",")
            .replace(Regex("""[.。]+$"""), "")
        if (normalized.isEmpty()) return null
        val letters = ArrayList<String>()
        for (part in normalized.split(",")) {
            if (part.isEmpty()) continue
            val chunk = answerLetterTokenRegex.matchEntire(part)?.groupValues?.get(1)
                ?: answerLetterCompactRegex.matchEntire(part)?.groupValues?.get(1)
                ?: return null
            for (ch in chunk) {
                val letter = ch.toString()
                if (letter !in letters) letters.add(letter)
            }
        }
        return if (letters.isEmpty()) null else letters
    }

    private fun optionLetterOf(label: String): String? =
        tappedLetterRegex.find(label)?.groupValues?.get(1)

    /** 把屏幕上的选项元素按字母 A~H 建索引；识别不到至少两个选项时返回空表。 */
    private fun buildOptionMap(elements: List<ScreenElement>): Map<String, OptionTarget> {
        val result = LinkedHashMap<String, OptionTarget>()
        fun put(letter: String, targetId: Int, selected: Boolean, label: String) {
            val existing = result[letter]
            if (existing == null) {
                result[letter] = OptionTarget(targetId, selected, label)
                return
            }
            val newClickable = elements.firstOrNull { it.id == targetId }?.clickable == true
            val oldClickable = elements.firstOrNull { it.id == existing.targetId }?.clickable == true
            val preferNew = (newClickable && !oldClickable) || (newClickable == oldClickable && label.length > existing.label.length)
            if (preferNew) {
                result[letter] = OptionTarget(targetId, existing.selected || selected, label)
            } else if (selected && !existing.selected) {
                result[letter] = existing.copy(selected = true)
            }
        }

        // 1) 网页自绘选项行：可点击行自身 + 非 OCR 子节点文字正好是单个字母 A~H
        for (el in elements) {
            if (!el.clickable) continue
            val children = elements.filter { it.clickableAncestorId == el.id && it.id != el.id && !it.synthetic }
            val combined = (listOf(el.displayText.trim()) + children.map { it.displayText.trim() })
                .filter { it.isNotEmpty() }.joinToString(" ")
            if (!singleLetterRegex.matches(combined)) continue
            val selected = el.selected || el.checked || children.any { it.selected || it.checked }
            val body = elements.filter { it.clickableAncestorId == el.id && it.synthetic }
                .map { it.displayText.trim() }.firstOrNull { it.length > combined.length }.orEmpty()
            put(combined, el.id, selected, body.ifBlank { combined })
        }

        // 2) “已选 B. 北京”“B. 北京”“A 认真读书”等带字母前缀的选项文字
        for (el in elements) {
            val text = el.displayText.trim()
            if (text.isEmpty()) continue
            val parsed: Pair<String, String>? = if (el.synthetic) {
                ocrOptionLabelRegex.find(text)?.let { it.groupValues[1] to it.groupValues[2] }
            } else {
                optionLabelRegex.find(text)?.let { it.groupValues[2] to it.groupValues[3] }
                    ?: (if (el.effectivelyClickable) ocrOptionLabelRegex.find(text)?.let { it.groupValues[1] to it.groupValues[2] } else null)
            }
            if (parsed == null) continue
            val target = if (el.clickable) el else elements.firstOrNull { it.id == el.clickableAncestorId }
            if (target == null || !target.clickable) continue
            val selected = text.startsWith("已选") || el.selected || el.checked || target.selected || target.checked
            put(parsed.first, target.id, selected, text)
        }

        // 3) 可点击行内含单个字母子节点（文字被拆成多个子节点的情况）
        for (el in elements) {
            if (!el.clickable) continue
            val children = elements.filter { it.clickableAncestorId == el.id && it.id != el.id && !it.synthetic }
            val letter = children.map { it.displayText.trim() }.firstOrNull { singleLetterRegex.matches(it) } ?: continue
            val body = (listOf(el.displayText.trim()) + children.map { it.displayText.trim() })
                .filter { it.isNotEmpty() && !singleLetterRegex.matches(it) }.joinToString(" ")
            val selected = el.selected || el.checked || children.any { it.selected || it.checked }
            put(letter, el.id, selected, ("$letter $body").trim())
        }
        return if (result.size >= 2) result else emptyMap()
    }

    private const val MAX_AUTO_FINISH_SCROLLS = 5

    /** 真正“提交试卷/交卷”类按钮的完整文字（用于判断当前屏幕是否真的有提交按钮）。 */
    private val submitButtonPattern =
        Regex("^(提交|提交答案|提交试卷|提交答卷|交卷|确认提交|完成并提交|提交并完成|完成|提交作业|立即提交)([（(].*)?$")

    /** “下一题/继续”类按钮完整文字（不属于提交，不自动提交模式下也允许点击）。 */
    private val nextButtonPattern =
        Regex("^(下一题|下一页|继续)( *[>›»])?([（(].*)?$")

    /** 模型以“已完成作答/请手动提交/找不到下一题”等理由请求人工接管时的兜底判定。 */
    private val finishAskPattern =
        Regex("已完成作答|请手动提交|手动提交|作答完成|完成作答|未找到.*(下一题|提交)|没有找到.*(下一题|提交)|找不到.*(下一题|提交)")

    private val submitTextPattern = Regex("提交|交卷|完成并提交|确认提交|提交答案|^完成$")

    /** 选项文字里可能含“提交”等字样（如“依法提交材料”），仅匹配整个按钮文字，避免误拦截选项点击。 */
    private val strictSubmitPattern =
        Regex("^(提交|提交答案|提交试卷|提交答卷|交卷|确认提交|完成并提交|提交并完成|完成)([（(].*)?$")

    /** 判断决策是否在点击“提交/交卷/完成”类按钮；返回按钮文字，非提交类返回 null。 */
    private fun submitIntentLabel(decision: ActionDecision, elements: List<ScreenElement>): String? {
        if (decision.action != ActionType.TAP_ELEMENT && decision.action != ActionType.TAP_POINT) return null
        if (decision.action == ActionType.TAP_POINT) {
            return if (decision.target == "submit") "提交按钮(坐标)" else null
        }
        val element = elements.firstOrNull { it.id == decision.elementId } ?: return null
        val label = element.displayText.ifBlank {
            elements.firstOrNull { child -> child.clickableAncestorId == element.id && child.displayText.isNotBlank() }
                ?.displayText.orEmpty()
        }.trim().take(30)
        val submitLike = when (decision.target) {
            "submit" -> true
            "option" -> strictSubmitPattern.matches(label)
            else -> submitTextPattern.containsMatchIn(label)
        }
        return if (submitLike) label.ifBlank { "提交" } else null
    }

    private fun findButton(elements: List<ScreenElement>, pattern: Regex): ScreenElement? {
        elements.firstOrNull { it.clickable && !it.synthetic && pattern.matches(it.displayText.trim()) }?.let { return it }
        val child = elements.firstOrNull {
            it.effectivelyClickable && !it.synthetic && it.clickableAncestorId != null && pattern.matches(it.displayText.trim())
        } ?: return null
        return elements.firstOrNull { it.id == child.clickableAncestorId } ?: child
    }

    private fun elementRowLabel(element: ScreenElement, elements: List<ScreenElement>): String =
        element.displayText.ifBlank {
            elements.firstOrNull { child -> child.clickableAncestorId == element.id && child.displayText.isNotBlank() }?.displayText.orEmpty()
        }.trim()

    private fun trimHistory(history: ArrayDeque<ActionRecord>) {
        while (history.size > 10) history.removeFirst()
    }

    private suspend fun captureSnapshot(): ScreenSnapshot {
        var last: ScreenSnapshot? = null
        repeat(3) { attempt ->
            val snapshot = withContext(Dispatchers.Main.immediate) { ScreenSnapshotter.captureNow() }
            last = snapshot
            if (snapshot.error == null && snapshot.elements.isNotEmpty()) return snapshot
            if (attempt < 2) delay(350)
        }
        return last ?: ScreenSnapshot(System.currentTimeMillis(), "", null, 0, 0, emptyList(), false, "无法抓取屏幕")
    }

    /**
     * 等待界面稳定（轮询间隔 70ms，取代固定 200ms 粗轮询，单步可省约 0.3~0.4s）：
     * - expectChange=true（点下一题/提交/关闭弹窗/滑动/返回）：轮询到页面内容发生变化且稳定后立即继续，
     *   页面迟迟没变化时最多等 1.5s 再继续，避免页面切换较慢时重复点击同一按钮；
     * - expectChange=false（点选项/输入等可能不改变节点树）：先走完步间延时，再连续两次快照一致即继续。
     */
    private suspend fun waitForUiSettled(
        baseDelayMs: Int,
        previousSignature: Int? = null,
        expectChange: Boolean = false,
    ) {
        val minWait = baseDelayMs.coerceIn(60, 3000).toLong()
        val start = SystemClock.elapsedRealtime()
        if (expectChange && previousSignature != null) {
            val deadline = start + 1500L
            var last: Int? = null
            while (true) {
                val snapshot = withContext(Dispatchers.Main.immediate) { ScreenSnapshotter.captureNow() }
                val now = SystemClock.elapsedRealtime()
                if (snapshot.error == null) {
                    val sig = pageSignature(filterEngineElements(snapshot.elements))
                    if (sig != previousSignature && sig == last) return
                    last = sig
                }
                if (now >= deadline) {
                    val remain = minWait - (now - start)
                    if (remain > 0) delay(remain)
                    return
                }
                delay(70)
            }
        }
        // 不期待页面变化：先走完步间延时（留出 80ms 给最后两次快照采样），再采样确认稳定
        val preDelay = minWait - 80L
        if (preDelay > 0) delay(preDelay)
        var last: Int? = null
        while (true) {
            val snapshot = withContext(Dispatchers.Main.immediate) { ScreenSnapshotter.captureNow() }
            if (snapshot.error == null) {
                val sig = pageSignature(filterEngineElements(snapshot.elements))
                if (sig == last) return
                last = sig
            }
            if (SystemClock.elapsedRealtime() - start >= minWait + 1500L) return
            delay(70)
        }
    }

    /**
     * 过滤掉演示页控制区元素：带 qh_ctrl_ 标记的节点，以及可点击祖先属于控制区的子节点（按钮内的文字节点没有自己的 viewId）。
     */
    private fun filterEngineElements(elements: List<ScreenElement>): List<ScreenElement> {
        val controlIds = elements.filter { it.viewId.contains(CONTROL_TAG) }.map { it.id }.toSet()
        if (controlIds.isEmpty()) return elements
        return elements.filterNot { element ->
            element.id in controlIds || (element.clickableAncestorId != null && element.clickableAncestorId in controlIds)
        }
    }

    private fun pageSignature(elements: List<ScreenElement>): Int {
        val text = elements.joinToString("|") {
            "${it.id}:${it.displayText}:${it.description}:${it.checked}:${it.selected}:${it.enabled}"
        }
        return text.hashCode() * 31 + elements.size
    }

    private fun normalizeText(raw: String): String =
        raw.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

    private fun questionStillOnScreen(normalizedPageText: String, question: String): Boolean {
        val normalizedQuestion = normalizeText(question)
        if (normalizedQuestion.length < 4) return false
        return normalizedPageText.contains(normalizedQuestion)
    }
}
