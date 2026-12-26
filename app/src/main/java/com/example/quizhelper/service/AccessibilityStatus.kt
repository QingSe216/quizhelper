package com.example.quizhelper.service

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.text.TextUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 无障碍服务连接状态。UI 用 isEnabledInSettings 判断系统开关，用 serviceConnected 判断服务进程是否已连接。
 */
object AccessibilityStatus {
    private val _serviceConnected = MutableStateFlow(false)
    val serviceConnected: StateFlow<Boolean> = _serviceConnected.asStateFlow()

    internal fun onServiceConnected() {
        _serviceConnected.value = true
    }

    internal fun onServiceDisconnected() {
        _serviceConnected.value = false
    }

    fun isEnabledInSettings(context: Context): Boolean {
        val expected = ComponentName(context, QuizAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val component = ComponentName.unflattenFromString(splitter.next())
            if (component == expected) return true
        }
        return false
    }
}
