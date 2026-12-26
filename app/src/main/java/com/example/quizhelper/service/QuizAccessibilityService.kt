package com.example.quizhelper.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Bitmap
import android.hardware.HardwareBuffer
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * 答题助手的无障碍服务。
 *
 * M1：持有服务实例供 NodeTreeExtractor 读取当前窗口节点树；屏幕快照入口见 ScreenSnapshotter。
 */
class QuizAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        AccessibilityStatus.onServiceConnected()
        Log.i(TAG, "QuizAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // M1: 节点树按需抓取；M2 再接入 UI 稳定检测。
    }

    override fun onInterrupt() {
        Log.w(TAG, "QuizAccessibilityService interrupted")
    }

    /**
     * 通过无障碍截屏能力（Android 11+，需 canTakeScreenshot）抓取当前整屏，
     * 供 OCR 兜底使用。失败返回 null，不抛出异常。
     */
    suspend fun captureScreenshotBitmap(): Bitmap? = withContext(Dispatchers.Main.immediate) {
        suspendCancellableCoroutine { cont ->
            try {
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    mainExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(result: ScreenshotResult) {
                            var hardwareBuffer: HardwareBuffer? = null
                            var bitmap: Bitmap? = null
                            try {
                                hardwareBuffer = result.hardwareBuffer
                                val wrapped = Bitmap.wrapHardwareBuffer(hardwareBuffer, result.colorSpace)
                                bitmap = wrapped?.copy(Bitmap.Config.ARGB_8888, false)
                            } catch (e: Exception) {
                                Log.w(TAG, "screenshot convert failed: ${e.message}")
                            } finally {
                                runCatching { hardwareBuffer?.close() }
                            }
                            if (cont.isActive) cont.resume(bitmap)
                        }

                        override fun onFailure(errorCode: Int) {
                            Log.w(TAG, "takeScreenshot failed code=$errorCode")
                            if (cont.isActive) cont.resume(null)
                        }
                    },
                )
            } catch (e: Exception) {
                Log.w(TAG, "takeScreenshot error: ${e.message}")
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        clearInstance()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        clearInstance()
        super.onDestroy()
    }

    private fun clearInstance() {
        if (instance === this) instance = null
        AccessibilityStatus.onServiceDisconnected()
    }

    companion object {
        private const val TAG = "QuizA11yService"

        @Volatile
        var instance: QuizAccessibilityService? = null
            private set
    }
}
