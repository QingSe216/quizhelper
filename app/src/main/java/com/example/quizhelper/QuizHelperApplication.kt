package com.example.quizhelper

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import com.example.quizhelper.overlay.OverlayController

/** 进程启动时恢复上次开启的悬浮窗（无障碍服务常驻时进程会被系统保活）。 */
class QuizHelperApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        OverlayController.restoreIfNeeded(this)
        cleanupLegacyIsland()
    }

    /** 灵动岛功能已移除：清理旧版本遗留的焦点通知与开关记录。 */
    private fun cleanupLegacyIsland() {
        runCatching {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.cancel(LEGACY_ISLAND_NOTIFICATION_ID)
        }
        runCatching {
            getSharedPreferences("quiz_helper_island", Context.MODE_PRIVATE).edit().clear().apply()
        }
    }

    private companion object {
        const val LEGACY_ISLAND_NOTIFICATION_ID = 20261227
    }
}
