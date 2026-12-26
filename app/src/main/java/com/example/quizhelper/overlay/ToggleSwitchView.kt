package com.example.quizhelper.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo

/** 悬浮窗里的迷你开关：颜色随当前界面风格（Apple 绿色 / Miuix 蓝色 / MD3 动态主色）切换。 */
class ToggleSwitchView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var checked: Boolean = false
        private set

    private var listener: ((Boolean) -> Unit)? = null
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var trackOn: Int = Color.parseColor("#2F80ED")
    private var trackOff: Int = Color.parseColor("#5B6472")
    private var thumbColor: Int = Color.WHITE
    private val density = resources.displayMetrics.density

    init {
        isClickable = true
        isFocusable = true
        thumbPaint.color = thumbColor
        contentDescription = "自动答题开关"
        setOnClickListener {
            checked = !checked
            invalidate()
            listener?.invoke(checked)
        }
    }

    fun setOnCheckedChangeListener(l: ((Boolean) -> Unit)?) {
        listener = l
    }

    /** 切换界面风格时更新开关配色。 */
    fun setStyleColors(onColor: Int, offColor: Int, thumb: Int) {
        trackOn = onColor
        trackOff = offColor
        thumbColor = thumb
        thumbPaint.color = thumb
        invalidate()
    }

    /** 只更新显示，不触发回调（用于跟随引擎状态刷新）。 */
    fun setCheckedSilently(value: Boolean) {
        if (checked != value) {
            checked = value
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val radius = h / 2f
        trackPaint.color = if (checked) trackOn else trackOff
        canvas.drawRoundRect(0f, 0f, w, h, radius, radius, trackPaint)
        val thumbRadius = radius - 2f * density
        val cx = if (checked) w - radius else radius
        canvas.drawCircle(cx, h / 2f, thumbRadius, thumbPaint)
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = "android.widget.Switch"
        info.isCheckable = true
        info.isChecked = checked
        info.contentDescription = if (checked) "自动答题开关：开" else "自动答题开关：关"
    }
}
