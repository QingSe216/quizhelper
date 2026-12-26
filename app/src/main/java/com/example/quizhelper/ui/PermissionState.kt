package com.example.quizhelper.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.quizhelper.service.AccessibilityStatus
import com.example.quizhelper.util.PermissionUtils

data class RuntimePermissionState(
    val overlayGranted: Boolean,
    val accessibilityEnabled: Boolean,
    val accessibilityConnected: Boolean,
    val refresh: () -> Unit,
)

/**
 * 读取无障碍/悬浮窗权限状态，并在页面回到前台（ON_RESUME）时自动刷新。
 */
@Composable
fun rememberRuntimePermissionState(): RuntimePermissionState {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var overlayGranted by remember { mutableStateOf(PermissionUtils.canDrawOverlays(context)) }
    var accessibilityEnabled by remember { mutableStateOf(AccessibilityStatus.isEnabledInSettings(context)) }
    val accessibilityConnected by AccessibilityStatus.serviceConnected.collectAsStateWithLifecycle()

    val refresh: () -> Unit = remember(context) {
        {
            overlayGranted = PermissionUtils.canDrawOverlays(context)
            accessibilityEnabled = AccessibilityStatus.isEnabledInSettings(context)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    return RuntimePermissionState(
        overlayGranted = overlayGranted,
        accessibilityEnabled = accessibilityEnabled,
        accessibilityConnected = accessibilityConnected,
        refresh = refresh,
    )
}
