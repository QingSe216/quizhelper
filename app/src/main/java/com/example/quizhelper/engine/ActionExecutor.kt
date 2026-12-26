package com.example.quizhelper.engine

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import com.example.quizhelper.brain.ActionDecision
import com.example.quizhelper.brain.ActionType
import com.example.quizhelper.perception.ScreenElement
import com.example.quizhelper.perception.ScreenSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

data class ExecutionOutcome(val success: Boolean, val summary: String)

/**
 * 动作执行层：优先无障碍节点点击，失败或无节点时用 dispatchGesture 坐标点击兜底。
 * 所有服务调用都在主线程执行；坐标点击前必须在当前节点树里重新匹配到目标元素，避免页面变化后误点。
 */
object ActionExecutor {
    private const val TAG = "ActionExecutor"

    suspend fun execute(
        service: AccessibilityService,
        snapshot: ScreenSnapshot,
        decision: ActionDecision,
    ): ExecutionOutcome = withContext(Dispatchers.Main.immediate) {
        try {
            when (decision.action) {
                ActionType.TAP_ELEMENT -> tapElement(service, snapshot, decision)
                ActionType.TAP_POINT -> tapPoint(service, snapshot, decision)
                ActionType.INPUT_TEXT -> inputText(service, snapshot, decision)
                ActionType.SCROLL -> scroll(service, snapshot, decision)
                ActionType.BACK -> {
                    val ok = runCatching { service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) }.getOrDefault(false)
                    if (ok) ExecutionOutcome(true, "已执行系统返回") else ExecutionOutcome(false, "系统返回执行失败")
                }
                ActionType.WAIT, ActionType.DONE, ActionType.ASK_USER -> ExecutionOutcome(true, "无需执行")
            }
        } catch (e: Exception) {
            ExecutionOutcome(false, "执行异常：${e.message ?: e.javaClass.simpleName}")
        }
    }

    private suspend fun tapElement(
        service: AccessibilityService,
        snapshot: ScreenSnapshot,
        decision: ActionDecision,
    ): ExecutionOutcome {
        val id = decision.elementId ?: return ExecutionOutcome(false, "缺少 element_id")
        val requested = snapshot.elements.firstOrNull { it.id == id }
            ?: return ExecutionOutcome(false, "元素 #$id 已不在当前快照中")
        // OCR 合成元素没有真实无障碍节点：改点它所在的可点击父元素（选项行）。
        val element = if (requested.synthetic && requested.clickableAncestorId != null) {
            snapshot.elements.firstOrNull { it.id == requested.clickableAncestorId } ?: requested
        } else {
            requested
        }
        val centerX = element.bounds.centerX
        val centerY = element.bounds.centerY
        if (centerX <= 0 || centerY <= 0 || centerX >= snapshot.screenWidth || centerY >= snapshot.screenHeight) {
            return ExecutionOutcome(false, "目标元素 #$id 不在屏幕可见范围内，请先使用 scroll 滑动页面")
        }
        val root = currentRoot(service) ?: return ExecutionOutcome(false, "无法获取当前窗口根节点")
        val node = findNode(root, element)
        if (node == null) {
            Log.w(TAG, "findNode failed id=$id element=${element.viewId.ifBlank { "<no-id>" }} text=\"${element.text}\" bounds=${element.bounds} | ${describeMismatch(root, element)}")
            return ExecutionOutcome(false, "目标元素 #$id 已不在当前屏幕（页面可能已变化），已放弃点击")
        }
        val label = requested.displayText.ifBlank { element.displayText }.ifBlank {
            snapshot.elements.firstOrNull { it.clickableAncestorId == element.id && it.displayText.isNotBlank() }?.displayText.orEmpty()
        }.take(30).ifBlank { "(无文字)" }
        // 已在当前节点树中严格匹配到元素（bounds 一致），优先用手势点击元素中心：
        // 实测在 Compose 页面上直接对容器节点 performAction(ACTION_CLICK) 可能返回 true 但点击不生效/滞后；
        // 手势点击与真实触摸一致，稳定生效；手势不可用时再退回节点 ACTION_CLICK。
        val cx = element.bounds.centerX.toFloat()
        val cy = element.bounds.centerY.toFloat()
        if (tapGesture(service, cx, cy, 50L)) {
            return ExecutionOutcome(true, "点击「$label」成功")
        }
        if (clickNodeOrAncestor(node)) {
            return ExecutionOutcome(true, "手势点击未生效，已用节点点击「$label」成功")
        }
        return ExecutionOutcome(false, "点击「$label」失败（坐标点击与节点点击均未成功）")
    }

    private suspend fun tapPoint(
        service: AccessibilityService,
        snapshot: ScreenSnapshot,
        decision: ActionDecision,
    ): ExecutionOutcome {
        val x = decision.x
        val y = decision.y
        if (x == null || y == null) return ExecutionOutcome(false, "缺少 x/y 坐标")
        if (snapshot.screenWidth <= 0 || snapshot.screenHeight <= 0) return ExecutionOutcome(false, "屏幕尺寸未知")
        val px = x / 100f * snapshot.screenWidth
        val py = y / 100f * snapshot.screenHeight
        val holder = snapshot.elements.firstOrNull { element ->
            element.enabled &&
                px >= element.bounds.left && px <= element.bounds.right &&
                py >= element.bounds.top && py <= element.bounds.bottom &&
                element.effectivelyClickable
        } ?: snapshot.elements.firstOrNull { element ->
            px >= element.bounds.left && px <= element.bounds.right &&
                py >= element.bounds.top && py <= element.bounds.bottom
        } ?: return ExecutionOutcome(false, "坐标 (${fmt(x)}%, ${fmt(y)}%) 不在任何元素范围内，已拒绝点击")
        val ok = tapGesture(service, px, py, 50L)
        val holderLabel = holder.displayText.take(20).ifBlank { "元素 #${holder.id}" }
        return if (ok) {
            ExecutionOutcome(true, "坐标点击 (${fmt(x)}%, ${fmt(y)}%) 成功（落在「$holderLabel」内）")
        } else {
            ExecutionOutcome(false, "坐标点击 (${fmt(x)}%, ${fmt(y)}%) 失败")
        }
    }

    private suspend fun inputText(
        service: AccessibilityService,
        snapshot: ScreenSnapshot,
        decision: ActionDecision,
    ): ExecutionOutcome {
        val id = decision.elementId ?: return ExecutionOutcome(false, "缺少 element_id")
        val element = snapshot.elements.firstOrNull { it.id == id }
            ?: return ExecutionOutcome(false, "元素 #$id 已不在当前快照中")
        val text = decision.text
        if (text.isBlank()) return ExecutionOutcome(false, "缺少要输入的文字")
        var root = currentRoot(service)
        var node: AccessibilityNodeInfo? = root?.let { findNode(it, element) }
        if (node == null) return ExecutionOutcome(false, "目标输入框 #$id 已不在当前屏幕")
        if (setTextOnNode(node, text)) {
            return ExecutionOutcome(true, "已向输入框 #$id 填入文字「${text.take(20)}」")
        }
        // 兜底：先点击聚焦，稍后重新查找节点再写入
        tapGesture(service, element.bounds.centerX.toFloat(), element.bounds.centerY.toFloat(), 50L)
        delay(250)
        root = currentRoot(service)
        node = root?.let { findNode(it, element) }
        if (node != null && setTextOnNode(node, text)) {
            return ExecutionOutcome(true, "已点击输入框并填入文字「${text.take(20)}」")
        }
        return ExecutionOutcome(false, "向输入框 #$id 写入文字失败")
    }

    private suspend fun scroll(
        service: AccessibilityService,
        snapshot: ScreenSnapshot,
        decision: ActionDecision,
    ): ExecutionOutcome {
        val scrollable = decision.elementId?.let { id -> snapshot.elements.firstOrNull { it.id == id } }?.takeIf { it.scrollable }
            ?: snapshot.elements.firstOrNull { it.scrollable }
        val bounds = scrollable?.bounds
        val centerX = bounds?.centerX?.toFloat() ?: (snapshot.screenWidth / 2f)
        val top = (bounds?.top ?: (snapshot.screenHeight * 0.25f).toInt()).toFloat()
        val bottom = (bounds?.bottom ?: (snapshot.screenHeight * 0.75f).toInt()).toFloat()
        val height = (bottom - top).coerceAtLeast(100f)
        val yStart: Float
        val yEnd: Float
        if (decision.direction == "down") {
            yStart = top + height * 0.3f
            yEnd = top + height * 0.7f
        } else {
            yStart = top + height * 0.7f
            yEnd = top + height * 0.3f
        }
        val path = Path().apply {
            moveTo(centerX, yStart)
            lineTo(centerX, yEnd)
        }
        val ok = gesture(service, path, 300L)
        return if (ok) ExecutionOutcome(true, "滑动（${decision.direction}）成功") else ExecutionOutcome(false, "滑动失败")
    }

    private suspend fun tapGesture(service: AccessibilityService, x: Float, y: Float, durationMs: Long): Boolean {
        val path = Path().apply { moveTo(x, y) }
        return gesture(service, path, durationMs)
    }

    private suspend fun gesture(
        service: AccessibilityService,
        path: Path,
        durationMs: Long,
        timeoutMs: Long = 1500L,
    ): Boolean {
        val description = try {
            GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs.coerceAtLeast(1L)))
                .build()
        } catch (_: Exception) {
            return false
        }
        val handler = Handler(Looper.getMainLooper())
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<Boolean> { cont ->
                val callback = object : AccessibilityService.GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                }
                val dispatched = runCatching { service.dispatchGesture(description, callback, handler) }.getOrDefault(false)
                if (!dispatched && cont.isActive) cont.resume(false)
            }
        } ?: false
    }

    private fun setTextOnNode(node: AccessibilityNodeInfo, text: String): Boolean {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 4) {
            val current0 = current
            if (runCatching { current0.isEditable }.getOrDefault(false)) {
                val args = Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
                }
                if (runCatching { current0.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) }.getOrDefault(false)) {
                    return true
                }
                runCatching { current0.performAction(AccessibilityNodeInfo.ACTION_FOCUS) }
                if (runCatching { current0.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) }.getOrDefault(false)) {
                    return true
                }
                return false
            }
            current = runCatching { current0.parent }.getOrNull()
            depth++
        }
        return false
    }

    private fun clickNodeOrAncestor(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 6) {
            val current0 = current
            val clickable = runCatching { current0.isClickable }.getOrDefault(false)
            val enabled = runCatching { current0.isEnabled }.getOrDefault(true)
            if (clickable && enabled) {
                if (runCatching { current0.performAction(AccessibilityNodeInfo.ACTION_CLICK) }.getOrDefault(false)) {
                    return true
                }
            }
            current = runCatching { current0.parent }.getOrNull()
            depth++
        }
        return false
    }

    private fun currentRoot(service: AccessibilityService): AccessibilityNodeInfo? {
        return runCatching { service.rootInActiveWindow }.getOrNull()
            ?: runCatching { service.windows.firstOrNull { it.isActive }?.root }.getOrNull()
            ?: runCatching {
                service.windows.asSequence()
                    .mapNotNull { window -> window.root }
                    .firstOrNull { node -> node.packageName?.toString() != "com.android.systemui" }
            }.getOrNull()
    }

    /**
     * 在当前节点树里按元素 bounds 精确匹配节点。
     * 匹配规则：bounds 完全一致，并且 viewId 一致或文字/描述一致；无文字无 viewId 的图标元素允许仅按 bounds 匹配。
     * 页面变化导致匹配失败时返回 null（宁可放弃动作也不要点错位置）。
     */
    private fun findNode(root: AccessibilityNodeInfo, element: ScreenElement): AccessibilityNodeInfo? {
        val target = element.bounds
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        val rect = Rect()
        while (queue.isNotEmpty() && visited < 2500) {
            val node = queue.removeFirst()
            visited++
            rect.setEmpty()
            runCatching { node.getBoundsInScreen(rect) }
            if (!rect.isEmpty && rect.left == target.left && rect.top == target.top && rect.right == target.right && rect.bottom == target.bottom) {
                val viewId = runCatching { node.viewIdResourceName.orEmpty() }.getOrDefault("")
                val text = runCatching { node.text?.toString()?.trim().orEmpty() }.getOrDefault("")
                val desc = runCatching { node.contentDescription?.toString()?.trim().orEmpty() }.getOrDefault("")
                val viewIdMatches = element.viewId.isNotBlank() && viewId == element.viewId
                val viewIdCompatible = element.viewId.isBlank() || viewId == element.viewId
                val textMatches = (element.text.isNotBlank() && text == element.text) ||
                    (element.description.isNotBlank() && desc == element.description)
                val unlabeled = element.viewId.isBlank() && element.displayText.isBlank()
                if ((viewIdCompatible && textMatches) || viewIdMatches || (viewIdCompatible && unlabeled)) {
                    return node
                }
            }
            val childCount = runCatching { node.childCount }.getOrDefault(0)
            for (index in 0 until childCount) {
                runCatching { node.getChild(index) }.getOrNull()?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun describeMismatch(root: AccessibilityNodeInfo, element: ScreenElement): String {
        val rect = Rect()
        val sameText = ArrayList<String>()
        val sameId = ArrayList<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var total = 0
        while (queue.isNotEmpty() && total < 2500) {
            val node = queue.removeFirst()
            total++
            rect.setEmpty()
            runCatching { node.getBoundsInScreen(rect) }
            val text = runCatching { node.text?.toString()?.trim().orEmpty() }.getOrDefault("")
            val viewId = runCatching { node.viewIdResourceName.orEmpty() }.getOrDefault("")
            if (element.text.isNotBlank() && text == element.text && sameText.size < 3) {
                sameText.add("[" + rect.left + "," + rect.top + "][" + rect.right + "," + rect.bottom + "]")
            }
            if (element.viewId.isNotBlank() && viewId == element.viewId && sameId.size < 3) {
                sameId.add("[" + rect.left + "," + rect.top + "][" + rect.right + "," + rect.bottom + "]")
            }
            val childCount = runCatching { node.childCount }.getOrDefault(0)
            for (index in 0 until childCount) {
                runCatching { node.getChild(index) }.getOrNull()?.let { queue.add(it) }
            }
        }
        return "rootPkg=${root.packageName} nodes=$total sameText=$sameText sameId=$sameId"
    }

    private fun fmt(value: Float): String = String.format(Locale.US, "%.1f", value)
}
