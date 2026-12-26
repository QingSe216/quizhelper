package com.example.quizhelper.perception

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import java.util.ArrayDeque

/**
 * 把当前活动窗口的无障碍节点树转换为扁平的 ScreenSnapshot。
 * 只保留“有意义”的节点：可见且有文本/描述/提示，或可点击、可输入、可勾选、可滚动。
 */
object NodeTreeExtractor {
    private const val MAX_ELEMENTS = 500
    private const val MAX_DEPTH = 50

    private data class Frame(
        val node: AccessibilityNodeInfo,
        val depth: Int,
        val clickableAncestorId: Int?,
    )

    fun extract(service: AccessibilityService): ScreenSnapshot {
        val timestamp = System.currentTimeMillis()
        val (screenWidth, screenHeight) = screenSize(service)
        val activeWindow = runCatching { service.windows.firstOrNull { it.isActive } }.getOrNull()
        val root = service.rootInActiveWindow
            ?: activeWindow?.root
            ?: runCatching {
                service.windows.asSequence()
                    .mapNotNull { window -> window.root }
                    .firstOrNull { node -> node.packageName?.toString() != "com.android.systemui" }
            }.getOrNull()

        if (root == null) {
            return ScreenSnapshot(
                timestamp = timestamp,
                packageName = runCatching { activeWindow?.root?.packageName?.toString() }.getOrNull().orEmpty(),
                windowTitle = runCatching { activeWindow?.title?.toString() }.getOrNull(),
                screenWidth = screenWidth,
                screenHeight = screenHeight,
                elements = emptyList(),
                truncated = false,
                error = "无法获取当前窗口根节点（无障碍服务可能未连接，或当前界面不提供节点树）",
            )
        }

        val packageName = root.packageName?.toString().orEmpty()
        val windowTitle = runCatching { activeWindow?.title?.toString() }.getOrNull()

        val elements = ArrayList<ScreenElement>()
        var truncated = false
        val stack = ArrayDeque<Frame>()
        stack.addLast(Frame(root, 0, null))
        val rect = Rect()

        while (stack.isNotEmpty()) {
            val frame = stack.removeLast()
            val node = frame.node
            val depth = frame.depth
            if (depth > MAX_DEPTH) {
                truncated = true
                continue
            }

            val visible = runCatching { node.isVisibleToUser }.getOrDefault(true)
            var bounds: ElementBounds? = null
            if (visible) {
                rect.setEmpty()
                runCatching { node.getBoundsInScreen(rect) }
                if (!rect.isEmpty) {
                    bounds = ElementBounds(rect.left, rect.top, rect.right, rect.bottom)
                }
            }

            val text = runCatching { node.text?.toString()?.trim().orEmpty() }.getOrDefault("")
            val description = runCatching { node.contentDescription?.toString()?.trim().orEmpty() }.getOrDefault("")
            val hint = runCatching { node.hintText?.toString()?.trim().orEmpty() }.getOrDefault("")
            val className = runCatching { node.className?.toString().orEmpty() }.getOrDefault("")
            val viewId = runCatching { node.viewIdResourceName.orEmpty() }.getOrDefault("")
            val clickable = runCatching { node.isClickable }.getOrDefault(false)
            val editable = runCatching { node.isEditable }.getOrDefault(false)
            val checkable = runCatching { node.isCheckable }.getOrDefault(false)
            val checked = runCatching { node.isChecked }.getOrDefault(false)
            val selected = runCatching { node.isSelected }.getOrDefault(false)
            val focusable = runCatching { node.isFocusable }.getOrDefault(false)
            val focused = runCatching { node.isFocused }.getOrDefault(false)
            val scrollable = runCatching { node.isScrollable }.getOrDefault(false)
            val enabled = runCatching { node.isEnabled }.getOrDefault(true)

            val meaningful = visible && bounds != null && (
                text.isNotBlank() || description.isNotBlank() || hint.isNotBlank() ||
                    clickable || editable || checkable || scrollable
                )

            var clickableAncestorForChildren = frame.clickableAncestorId
            if (meaningful) {
                if (elements.size >= MAX_ELEMENTS) {
                    truncated = true
                    break
                }
                val id = elements.size
                elements.add(
                    ScreenElement(
                        id = id,
                        text = text,
                        description = description,
                        hintText = hint,
                        className = className,
                        packageName = runCatching { node.packageName?.toString().orEmpty() }.getOrDefault(""),
                        viewId = viewId,
                        bounds = bounds!!,
                        clickable = clickable,
                        editable = editable,
                        checkable = checkable,
                        checked = checked,
                        selected = selected,
                        focusable = focusable,
                        focused = focused,
                        scrollable = scrollable,
                        enabled = enabled,
                        visibleToUser = visible,
                        depth = depth,
                        clickableAncestorId = if (clickable) null else frame.clickableAncestorId,
                    ),
                )
                if (clickable) clickableAncestorForChildren = id
            }

            val childCount = runCatching { node.childCount }.getOrDefault(0)
            for (index in childCount - 1 downTo 0) {
                val child = runCatching { node.getChild(index) }.getOrNull() ?: continue
                stack.addLast(Frame(child, depth + 1, clickableAncestorForChildren))
            }
        }
        if (stack.isNotEmpty()) truncated = true

        return ScreenSnapshot(
            timestamp = timestamp,
            packageName = packageName,
            windowTitle = windowTitle,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            elements = elements,
            truncated = truncated,
        )
    }

    private fun screenSize(service: AccessibilityService): Pair<Int, Int> {
        return runCatching {
            val windowManager = service.getSystemService(WindowManager::class.java)
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        }.getOrElse {
            val metrics = service.resources.displayMetrics
            metrics.widthPixels to metrics.heightPixels
        }
    }
}
