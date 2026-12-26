package com.example.quizhelper.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.quizhelper.data.AppSettings
import com.example.quizhelper.ui.components.AppCard
import com.example.quizhelper.ui.components.AppHeader
import com.example.quizhelper.ui.components.AppPrimaryButton
import com.example.quizhelper.ui.components.AppSecondaryButton
import com.example.quizhelper.ui.theme.LocalQuizStyle
import com.example.quizhelper.util.PermissionUtils

@Composable
fun OnboardingScreen(
    settings: AppSettings,
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val style = LocalQuizStyle.current
    val permissionState = rememberRuntimePermissionState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = style.pagePadding, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(style.sectionSpacing),
    ) {
        AppHeader(
            title = "权限引导",
            subtitle = "按顺序完成下面几步，答题助手才能读取屏幕并执行点击",
        )

        SetupStepCard(
            index = 1,
            title = "开启无障碍服务（必需）",
            description = "路径：系统设置 → 更多设置 → 无障碍 → 已下载的应用 → 答题助手，打开开关。",
            granted = permissionState.accessibilityEnabled,
            actionText = if (permissionState.accessibilityEnabled) "重新打开设置" else "去开启",
            onAction = { PermissionUtils.openAccessibilitySettings(context) },
        )
        SetupStepCard(
            index = 2,
            title = "授予悬浮窗权限",
            description = "悬浮球用于在其它 App 上方显示答题状态，并可随时开启 / 暂停自动答题。",
            granted = permissionState.overlayGranted,
            actionText = if (permissionState.overlayGranted) "重新打开设置" else "去授权",
            onAction = { PermissionUtils.openOverlaySettings(context) },
        )
        SetupStepCard(
            index = 3,
            title = "配置模型 API Key",
            description = "在设置中填写兼容 OpenAI 协议的服务地址（Base URL）、API Key 与模型名。",
            granted = settings.apiKeyConfigured,
            actionText = if (settings.apiKeyConfigured) "修改设置" else "去配置",
            onAction = onOpenSettings,
        )

        AppSecondaryButton(
            text = "刷新状态",
            onClick = permissionState.refresh,
            modifier = Modifier.fillMaxWidth(),
        )

        AppCard(spacing = 6.dp) {
            Text("使用说明", style = MaterialTheme.typography.titleSmall, color = style.onCard)
            Text(
                text = "答题助手仅用于学习辅助与自动化演示。请遵守所在学校、考试与目标应用的规定，不要用于考试作弊或其他违规用途；遇到验证码、登录、支付页面会自动暂停交由你处理。",
                style = MaterialTheme.typography.bodySmall,
                color = style.secondaryText,
            )
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SetupStepCard(
    index: Int,
    title: String,
    description: String,
    granted: Boolean,
    actionText: String,
    onAction: () -> Unit,
) {
    val style = LocalQuizStyle.current
    AppCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "步骤 $index",
                style = MaterialTheme.typography.labelLarge,
                color = style.accentText,
            )
            Text(
                text = if (granted) "已完成" else "待完成",
                style = MaterialTheme.typography.labelLarge,
                color = if (granted) style.success else style.warning,
            )
        }
        Text(title, style = MaterialTheme.typography.titleMedium, color = style.onCard)
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = style.secondaryText,
        )
        AppPrimaryButton(
            text = actionText,
            onClick = onAction,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
