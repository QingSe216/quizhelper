package com.example.quizhelper.overlay

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import com.example.quizhelper.R
import com.example.quizhelper.data.SettingsRepository
import com.example.quizhelper.data.UiStyle
import com.example.quizhelper.engine.EngineState
import com.example.quizhelper.engine.EngineStatus
import com.example.quizhelper.engine.QuizEngine
import com.example.quizhelper.ui.theme.QuizStyleTokens
import com.example.quizhelper.ui.theme.overlayTokens
import com.example.quizhelper.util.PermissionUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

/**
 * 跨应用悬浮窗（TYPE_APPLICATION_OVERLAY）：
 * - 顶部半透明小胶囊：状态圆点 + 简短状态 + “自动答题”开关（开=开始/继续，关=停止）；
 * - 轻点胶囊展开详情卡片（步骤 / 答案与置信度 / 最近动作 / 暂停或出错原因），8 秒后自动收起；
 * - 按住胶囊可拖动并记住位置，默认停靠在状态栏下方的顶部居中位置（标题栏区域），尽量避免遮挡题目与提交按钮；
 * - 窗口 FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL，不抢焦点、窗口外触摸穿透，不会干扰答题助手的读屏与点击。
 * 只展示 EngineState 中的状态文字，不展示任何 API Key / Base URL。
 */
object OverlayController {
    private const val PREFS = "quiz_helper_overlay"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_X = "x"
    private const val KEY_Y = "y"
    private const val CARD_AUTO_COLLAPSE_MS = 8000L

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val mainHandler = Handler(Looper.getMainLooper())
    private var scope: CoroutineScope? = null
    private var stateJob: Job? = null
    private var styleJob: Job? = null
    private var collapseRunnable: Runnable? = null

    private var appContext: Context? = null
    private var windowManager: WindowManager? = null
    private var rootView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var screenWidth = 0
    private var screenHeight = 0
    private var minY = 0

    private var pill: View? = null
    private var pillText: TextView? = null
    private var dot: View? = null
    private var toggle: ToggleSwitchView? = null
    private var card: View? = null
    private var cardStatus: TextView? = null
    private var cardAnswer: TextView? = null
    private var cardAction: TextView? = null
    private var cardMessage: TextView? = null
    private var cardHint: TextView? = null
    private var tokens: QuizStyleTokens? = null
    private var styleAnimator: ValueAnimator? = null
    private var currentPalette: OverlayPalette? = null

    private var cardRestoreX: Int? = null
    private var cardRestoreY: Int? = null

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** 由首页开关调用；返回是否成功切换（未授权时为 false）。 */
    fun setEnabled(context: Context, on: Boolean): Boolean {
        val ctx = context.applicationContext
        if (on && !PermissionUtils.canDrawOverlays(ctx)) return false
        prefs(ctx).edit().putBoolean(KEY_ENABLED, on).apply()
        _enabled.value = on
        if (on) show(ctx) else hide()
        return true
    }

    /** 进程启动时恢复上次开启状态（需要悬浮窗权限）。 */
    fun restoreIfNeeded(context: Context) {
        val ctx = context.applicationContext
        val wanted = prefs(ctx).getBoolean(KEY_ENABLED, false)
        if (wanted && PermissionUtils.canDrawOverlays(ctx)) {
            _enabled.value = true
            show(ctx)
        } else if (wanted) {
            _enabled.value = false
        }
    }

    private fun show(context: Context) {
        if (rootView != null) return
        val wm = context.getSystemService(WindowManager::class.java) ?: return
        val view = LayoutInflater.from(context).inflate(R.layout.overlay_window, null)
        val pillView = view.findViewById<View>(R.id.overlay_pill)
        val pillTextView = view.findViewById<TextView>(R.id.overlay_pill_text)
        val dotView = view.findViewById<View>(R.id.overlay_dot)
        val toggleView = view.findViewById<ToggleSwitchView>(R.id.overlay_switch)
        val cardView = view.findViewById<View>(R.id.overlay_card)
        val cardStatusView = view.findViewById<TextView>(R.id.overlay_card_status)
        val cardAnswerView = view.findViewById<TextView>(R.id.overlay_card_answer)
        val cardActionView = view.findViewById<TextView>(R.id.overlay_card_action)
        val cardMessageView = view.findViewById<TextView>(R.id.overlay_card_message)
        val cardHintView = view.findViewById<TextView>(R.id.overlay_card_hint)

        view.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val bounds = wm.currentWindowMetrics.bounds
        screenWidth = bounds.width()
        screenHeight = bounds.height()
        val density = context.resources.displayMetrics.density
        minY = statusBarHeight(context)
        val defaultX = ((screenWidth - view.measuredWidth) / 2).coerceAtLeast(0)
        val defaultY = minY + (2 * density).toInt()
        val saved = prefs(context)
        val startX = if (saved.contains(KEY_X)) saved.getInt(KEY_X, defaultX) else defaultX
        val startY = if (saved.contains(KEY_Y)) saved.getInt(KEY_Y, defaultY) else defaultY

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = startX.coerceIn(0, (screenWidth - view.measuredWidth).coerceAtLeast(0))
            y = startY.coerceIn(minY, (screenHeight - view.measuredHeight).coerceAtLeast(minY))
        }

        val added = runCatching { wm.addView(view, lp) }.isSuccess
        if (!added) {
            _enabled.value = false
            prefs(context).edit().putBoolean(KEY_ENABLED, false).apply()
            return
        }

        appContext = context
        windowManager = wm
        rootView = view
        layoutParams = lp
        pill = pillView
        pillText = pillTextView
        dot = dotView
        toggle = toggleView
        card = cardView
        cardStatus = cardStatusView
        cardAnswer = cardAnswerView
        cardAction = cardActionView
        cardMessage = cardMessageView
        cardHint = cardHintView
        cardRestoreX = null
        cardRestoreY = null

        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        var downRawX = 0f
        var downRawY = 0f
        var startX0 = 0
        var startY0 = 0
        var moved = false
        pillView.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX0 = lp.x
                    startY0 = lp.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (!moved && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        moved = true
                        collapseCard()
                    }
                    if (moved) {
                        lp.x = (startX0 + dx).coerceIn(0, (screenWidth - view.measuredWidth).coerceAtLeast(0))
                        lp.y = (startY0 + dy).coerceIn(minY, (screenHeight - view.measuredHeight).coerceAtLeast(minY))
                        runCatching { wm.updateViewLayout(view, lp) }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (moved) {
                        saved.edit().putInt(KEY_X, lp.x).putInt(KEY_Y, lp.y).apply()
                    } else if (event.actionMasked == MotionEvent.ACTION_UP) {
                        toggleCard(view, wm, lp)
                    }
                    true
                }
                else -> false
            }
        }
        cardView.setOnClickListener { collapseCard() }

        toggleView.setOnCheckedChangeListener { checked ->
            val status = QuizEngine.state.value.status
            if (checked) {
                when (status) {
                    EngineStatus.PAUSED -> QuizEngine.resume()
                    EngineStatus.RUNNING -> Unit
                    else -> {
                        val ctx = appContext ?: return@setOnCheckedChangeListener
                        scope?.launch {
                            val settings = SettingsRepository(ctx).settings.first()
                            QuizEngine.start(settings)
                        }
                    }
                }
            } else {
                QuizEngine.stop()
            }
        }

        val overlayScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = overlayScope
        // 跟随 App 当前界面风格，实时给悬浮窗换肤（Apple / Miuix / MD3）。
        styleJob = overlayScope.launch {
            SettingsRepository(context).settings
                .map { it.uiStyle }
                .distinctUntilChanged()
                .collect { style -> applyOverlayStyle(style) }
        }
        stateJob = overlayScope.launch {
            QuizEngine.state.collect { state -> render(state) }
        }
    }

    private fun hide() {
        collapseRunnable?.let { mainHandler.removeCallbacks(it) }
        collapseRunnable = null
        stateJob?.cancel()
        stateJob = null
        styleJob?.cancel()
        styleJob = null
        scope?.cancel()
        scope = null
        val view = rootView
        val wm = windowManager
        if (view != null && wm != null) {
            runCatching { wm.removeView(view) }
        }
        rootView = null
        layoutParams = null
        windowManager = null
        appContext = null
        pill = null
        pillText = null
        dot = null
        toggle = null
        card = null
        cardStatus = null
        cardAnswer = null
        cardAction = null
        cardMessage = null
        cardHint = null
        tokens = null
        styleAnimator?.cancel()
        styleAnimator = null
        currentPalette = null
        cardRestoreX = null
        cardRestoreY = null
    }

    private fun toggleCard(view: View, wm: WindowManager, lp: WindowManager.LayoutParams) {
        val cardView = card ?: return
        if (cardView.visibility == View.VISIBLE) {
            collapseCard()
            return
        }
        cardView.visibility = View.VISIBLE
        view.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        cardRestoreX = lp.x
        cardRestoreY = lp.y
        val w = view.measuredWidth
        val h = view.measuredHeight
        if (lp.x + w > screenWidth) lp.x = (screenWidth - w).coerceAtLeast(0)
        if (lp.y + h > screenHeight) lp.y = (screenHeight - h).coerceAtLeast(minY)
        runCatching { wm.updateViewLayout(view, lp) }
        collapseRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable { collapseCard() }
        collapseRunnable = runnable
        mainHandler.postDelayed(runnable, CARD_AUTO_COLLAPSE_MS)
    }

    private fun collapseCard() {
        collapseRunnable?.let { mainHandler.removeCallbacks(it) }
        collapseRunnable = null
        val cardView = card ?: return
        if (cardView.visibility != View.VISIBLE) return
        cardView.visibility = View.GONE
        val view = rootView ?: return
        val wm = windowManager ?: return
        val lp = layoutParams ?: return
        cardRestoreX?.let { lp.x = it }
        cardRestoreY?.let { lp.y = it }
        cardRestoreX = null
        cardRestoreY = null
        runCatching { wm.updateViewLayout(view, lp) }
    }

    /** 悬浮窗当前视觉配色（风格切换时在新旧配色间渐变，避免深↔浅硬切造成“闪一下”）。 */
    private data class OverlayPalette(
        val pillBg: Int,
        val pillStroke: Int,
        val pillText: Int,
        val pillRadiusDp: Float,
        val pillElevationDp: Float,
        val cardBg: Int,
        val cardStroke: Int,
        val cardRadiusDp: Float,
        val cardElevationDp: Float,
        val accentText: Int,
        val secondaryText: Int,
        val tertiaryText: Int,
        val toggleOn: Int,
        val toggleOff: Int,
    )

    /** 按当前界面风格（Apple / Miuix / MD3）给悬浮窗胶囊、卡片与开关换肤。 */
    private fun applyOverlayStyle(style: UiStyle) {
        val ctx = appContext ?: return
        val t = overlayTokens(ctx, style)
        tokens = t
        val density = ctx.resources.displayMetrics.density
        val target = paletteFor(style, t)
        val from = currentPalette
        styleAnimator?.cancel()
        styleAnimator = null
        // 首次应用直接生效；之后风格切换用 220ms 颜色渐变，避免深色胶囊↔浅色胶囊硬切时的闪烁感。
        if (from == null) {
            currentPalette = target
            applyOverlayPalette(target, density)
            render(QuizEngine.state.value)
            return
        }
        val evaluator = ArgbEvaluator()
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 220L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                val p = OverlayPalette(
                    pillBg = blendColor(evaluator, from.pillBg, target.pillBg, f),
                    pillStroke = blendColor(evaluator, from.pillStroke, target.pillStroke, f),
                    pillText = blendColor(evaluator, from.pillText, target.pillText, f),
                    pillRadiusDp = blendFloat(from.pillRadiusDp, target.pillRadiusDp, f),
                    pillElevationDp = blendFloat(from.pillElevationDp, target.pillElevationDp, f),
                    cardBg = blendColor(evaluator, from.cardBg, target.cardBg, f),
                    cardStroke = blendColor(evaluator, from.cardStroke, target.cardStroke, f),
                    cardRadiusDp = blendFloat(from.cardRadiusDp, target.cardRadiusDp, f),
                    cardElevationDp = blendFloat(from.cardElevationDp, target.cardElevationDp, f),
                    accentText = blendColor(evaluator, from.accentText, target.accentText, f),
                    secondaryText = blendColor(evaluator, from.secondaryText, target.secondaryText, f),
                    tertiaryText = blendColor(evaluator, from.tertiaryText, target.tertiaryText, f),
                    toggleOn = blendColor(evaluator, from.toggleOn, target.toggleOn, f),
                    toggleOff = blendColor(evaluator, from.toggleOff, target.toggleOff, f),
                )
                currentPalette = p
                applyOverlayPalette(p, density)
            }
        }
        styleAnimator = animator
        animator.start()
        render(QuizEngine.state.value)
    }

    private fun paletteFor(style: UiStyle, t: QuizStyleTokens): OverlayPalette = when (style) {
        UiStyle.APPLE -> OverlayPalette(
            // iOS 灵动岛式深色半透明胶囊 + 白色文字 + iOS 系统绿开关
            pillBg = Color.argb(0xE6, 0x1C, 0x1C, 0x1E),
            pillStroke = Color.argb(0x26, 0xFF, 0xFF, 0xFF),
            pillText = Color.WHITE,
            pillRadiusDp = 22f,
            pillElevationDp = 0f,
            cardBg = argb(t.cardBg),
            cardStroke = argb(t.separator),
            cardRadiusDp = t.cardRadius.value,
            cardElevationDp = 8f,
            accentText = argb(t.accentText),
            secondaryText = argb(t.secondaryText),
            tertiaryText = argb(t.tertiaryText),
            toggleOn = argb(t.switchOn),
            toggleOff = Color.parseColor("#5B6472"),
        )
        UiStyle.MIUIX -> OverlayPalette(
            // 澎湃风格：白色大圆角胶囊 + 黑色文字 + 主色蓝开关
            pillBg = argb(t.cardBg),
            pillStroke = argb(t.separator),
            pillText = argb(t.onCard),
            pillRadiusDp = 24f,
            pillElevationDp = 4f,
            cardBg = argb(t.cardBg),
            cardStroke = argb(t.separator),
            cardRadiusDp = t.cardRadius.value,
            cardElevationDp = 8f,
            accentText = argb(t.accentText),
            secondaryText = argb(t.secondaryText),
            tertiaryText = argb(t.tertiaryText),
            toggleOn = argb(t.switchOn),
            toggleOff = argb(t.switchOff),
        )
        else -> OverlayPalette(
            // MD3：动态取色容器胶囊 + 动态主色开关（胶囊无描边）
            pillBg = argb(t.accentSoft),
            pillStroke = Color.TRANSPARENT,
            pillText = argb(t.onCard),
            pillRadiusDp = 24f,
            pillElevationDp = 4f,
            cardBg = argb(t.cardBg),
            cardStroke = argb(t.separator),
            cardRadiusDp = 16f,
            cardElevationDp = 6f,
            accentText = argb(t.accentText),
            secondaryText = argb(t.secondaryText),
            tertiaryText = argb(t.tertiaryText),
            toggleOn = argb(t.switchOn),
            toggleOff = argb(t.switchOff),
        )
    }

    private fun applyOverlayPalette(p: OverlayPalette, density: Float) {
        pill?.background = roundedDrawable(p.pillBg, p.pillStroke, p.pillRadiusDp * density, 1f * density)
        pill?.elevation = p.pillElevationDp * density
        card?.background = roundedDrawable(p.cardBg, p.cardStroke, p.cardRadiusDp * density, 1f * density)
        card?.elevation = p.cardElevationDp * density
        pillText?.setTextColor(p.pillText)
        toggle?.setStyleColors(p.toggleOn, p.toggleOff, Color.WHITE)
        cardAnswer?.setTextColor(p.accentText)
        cardAction?.setTextColor(p.secondaryText)
        cardHint?.setTextColor(p.tertiaryText)
    }

    private fun blendColor(evaluator: ArgbEvaluator, from: Int, to: Int, fraction: Float): Int =
        evaluator.evaluate(fraction, from, to) as Int

    private fun blendFloat(from: Float, to: Float, fraction: Float): Float = from + (to - from) * fraction

    private fun roundedDrawable(fill: Int, stroke: Int, radiusPx: Float, strokePx: Float): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fill)
            if (strokePx > 0f) setStroke(strokePx.toInt().coerceAtLeast(1), stroke)
        }

    private fun argb(color: androidx.compose.ui.graphics.Color): Int = color.toArgb()

    private fun render(state: EngineState) {
        val t = tokens
        dot?.backgroundTintList = ColorStateList.valueOf(statusColor(state.status))
        pillText?.text = pillSummary(state)
        toggle?.setCheckedSilently(state.status == EngineStatus.RUNNING || state.status == EngineStatus.PAUSED)
        cardStatus?.text = cardStatusText(state)
        cardStatus?.setTextColor(
            if (state.status == EngineStatus.IDLE || state.status == EngineStatus.STOPPED) {
                t?.let { argb(it.secondaryText) } ?: Color.parseColor("#6B7280")
            } else {
                statusColor(state.status)
            },
        )
        val confidence = state.confidence?.let { String.format(Locale.US, "%.2f", it) }
        cardAnswer?.text = if (!state.answer.isNullOrBlank()) {
            "答案：${state.answer}" + (confidence?.let { "（置信度 $it）" } ?: "")
        } else {
            "答案：尚无"
        }
        cardAction?.text = "最近动作：${state.lastAction?.take(80)?.ifBlank { "—" } ?: "—"}"
        val message = when (state.status) {
            EngineStatus.PAUSED -> state.pauseReason ?: state.message
            EngineStatus.FAILED, EngineStatus.COMPLETED -> state.message
            else -> ""
        }
        if (message.isNotBlank()) {
            cardMessage?.visibility = View.VISIBLE
            cardMessage?.text = message
            cardMessage?.setTextColor(
                when (state.status) {
                    EngineStatus.FAILED -> t?.let { argb(it.danger) } ?: Color.parseColor("#DC2626")
                    EngineStatus.COMPLETED -> t?.let { argb(it.success) } ?: Color.parseColor("#16A34A")
                    else -> t?.let { argb(it.warning) } ?: Color.parseColor("#B45309")
                },
            )
        } else {
            cardMessage?.visibility = View.GONE
        }
    }

    private fun statusColor(status: EngineStatus): Int {
        val t = tokens
        return when (status) {
            EngineStatus.IDLE, EngineStatus.STOPPED -> when (t?.style) {
                UiStyle.APPLE -> Color.parseColor("#8E8E93")
                UiStyle.MIUIX -> Color.parseColor("#9CA3AF")
                UiStyle.MD3 -> t?.secondaryText?.toArgb() ?: Color.parseColor("#9CA3AF")
                null -> Color.parseColor("#9CA3AF")
            }
            EngineStatus.RUNNING -> t?.let { argb(it.accent) } ?: Color.parseColor("#2F80ED")
            EngineStatus.PAUSED -> t?.let { argb(it.warning) } ?: Color.parseColor("#F59E0B")
            EngineStatus.COMPLETED -> t?.let { argb(it.success) } ?: Color.parseColor("#16A34A")
            EngineStatus.FAILED -> t?.let { argb(it.danger) } ?: Color.parseColor("#EF4444")
        }
    }

    private fun pillSummary(state: EngineState): String = when (state.status) {
        EngineStatus.IDLE -> "答题助手 · 待机"
        EngineStatus.RUNNING -> if (state.step > 0) "运行中 · 第${state.step}步" else "运行中"
        EngineStatus.PAUSED -> "已暂停 · 第${state.step}步"
        EngineStatus.COMPLETED -> "已完成"
        EngineStatus.FAILED -> "出错"
        EngineStatus.STOPPED -> "已停止"
    }

    private fun cardStatusText(state: EngineState): String = when (state.status) {
        EngineStatus.IDLE -> "待机 · 打开右侧开关开始自动答题"
        EngineStatus.RUNNING -> "运行中 · 第 ${state.step} 步 · ${state.phase.label}"
        EngineStatus.PAUSED -> "已暂停 · 第 ${state.step} 步"
        EngineStatus.COMPLETED -> "已完成"
        EngineStatus.FAILED -> "出错"
        EngineStatus.STOPPED -> "已停止"
    }

    private fun statusBarHeight(context: Context): Int {
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) {
            context.resources.getDimensionPixelSize(id)
        } else {
            (24 * context.resources.displayMetrics.density).toInt()
        }
    }
}
