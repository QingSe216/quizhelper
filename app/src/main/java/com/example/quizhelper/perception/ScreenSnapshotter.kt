package com.example.quizhelper.perception

import android.os.Handler
import android.os.Looper
import com.example.quizhelper.service.QuizAccessibilityService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 屏幕快照的入口与最近一次结果缓存。
 * M1：同步抓取当前活动窗口；也支持延时抓取（先退到后台，切到目标 App 后再抓）。
 */
object ScreenSnapshotter {
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _snapshot = MutableStateFlow<ScreenSnapshot?>(null)
    val snapshot: StateFlow<ScreenSnapshot?> = _snapshot.asStateFlow()

    private val _capturePending = MutableStateFlow(false)
    val capturePending: StateFlow<Boolean> = _capturePending.asStateFlow()

    private var pendingRunnable: Runnable? = null

    fun captureNow(): ScreenSnapshot {
        val service = QuizAccessibilityService.instance
        val result = if (service == null) {
            ScreenSnapshot(
                timestamp = System.currentTimeMillis(),
                packageName = "",
                windowTitle = null,
                screenWidth = 0,
                screenHeight = 0,
                elements = emptyList(),
                truncated = false,
                error = "无障碍服务未连接：请先到“权限引导”开启答题助手的无障碍服务",
            )
        } else {
            NodeTreeExtractor.extract(service)
        }
        _snapshot.value = result
        return result
    }

    fun captureAfter(delayMillis: Long) {
        pendingRunnable?.let { mainHandler.removeCallbacks(it) }
        _capturePending.value = true
        val runnable = Runnable {
            pendingRunnable = null
            _capturePending.value = false
            captureNow()
        }
        pendingRunnable = runnable
        mainHandler.postDelayed(runnable, delayMillis)
    }

    fun clear() {
        pendingRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRunnable = null
        _capturePending.value = false
        _snapshot.value = null
    }
}
