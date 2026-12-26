package com.example.quizhelper.perception

import org.json.JSONArray
import org.json.JSONObject

data class ElementBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2

    fun centerXPct(screenWidth: Int): Float =
        if (screenWidth > 0) centerX * 100f / screenWidth else 0f

    fun centerYPct(screenHeight: Int): Float =
        if (screenHeight > 0) centerY * 100f / screenHeight else 0f
}

/**
 * 无障碍节点树里提取出的单个“有意义”节点。
 * id 从 0 开始，每次抓取独立编号；clickableAncestorId 表示自身不可点但最近的可点父节点 id。
 */
data class ScreenElement(
    val id: Int,
    val text: String,
    val description: String,
    val hintText: String,
    val className: String,
    val packageName: String,
    val viewId: String,
    val bounds: ElementBounds,
    val clickable: Boolean,
    val editable: Boolean,
    val checkable: Boolean,
    val checked: Boolean,
    val selected: Boolean,
    val focusable: Boolean,
    val focused: Boolean,
    val scrollable: Boolean,
    val enabled: Boolean,
    val visibleToUser: Boolean,
    val depth: Int,
    val clickableAncestorId: Int?,
    /** true 表示该元素由截图 OCR 合成，并非无障碍节点树里的真实节点。 */
    val synthetic: Boolean = false,
) {
    val displayText: String
        get() = text.ifBlank { description }.ifBlank { hintText }

    val effectivelyClickable: Boolean
        get() = clickable || clickableAncestorId != null
}

/**
 * 一次屏幕抓取的完整结果（M1：仅无障碍节点树；M3 再并入截图/OCR）。
 */
data class ScreenSnapshot(
    val timestamp: Long,
    val packageName: String,
    val windowTitle: String?,
    val screenWidth: Int,
    val screenHeight: Int,
    val elements: List<ScreenElement>,
    val truncated: Boolean,
    val error: String? = null,
) {
    fun toDebugJson(): String {
        val root = JSONObject()
        root.put("timestamp", timestamp)
        root.put("packageName", packageName)
        root.put("windowTitle", windowTitle ?: "")
        root.put("screenWidth", screenWidth)
        root.put("screenHeight", screenHeight)
        root.put("truncated", truncated)
        if (error != null) root.put("error", error)
        val array = JSONArray()
        elements.forEach { element ->
            val item = JSONObject()
            item.put("id", element.id)
            item.put("text", element.text)
            item.put("desc", element.description)
            item.put("hint", element.hintText)
            item.put("className", element.className)
            item.put("viewId", element.viewId)
            item.put("bounds", JSONArray()
                .put(element.bounds.left)
                .put(element.bounds.top)
                .put(element.bounds.right)
                .put(element.bounds.bottom))
            item.put("centerXPercent", round2(element.bounds.centerXPct(screenWidth)))
            item.put("centerYPercent", round2(element.bounds.centerYPct(screenHeight)))
            item.put("clickable", element.clickable)
            item.put("clickableAncestorId", element.clickableAncestorId ?: JSONObject.NULL)
            item.put("editable", element.editable)
            item.put("checkable", element.checkable)
            item.put("checked", element.checked)
            item.put("selected", element.selected)
            item.put("focused", element.focused)
            item.put("scrollable", element.scrollable)
            item.put("enabled", element.enabled)
            array.put(item)
        }
        root.put("elements", array)
        return root.toString(2)
    }

    private fun round2(value: Float): Double = Math.round(value * 100.0) / 100.0
}
