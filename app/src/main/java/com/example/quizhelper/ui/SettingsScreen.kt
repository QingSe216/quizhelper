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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.quizhelper.data.AppSettings
import com.example.quizhelper.data.UiStyle
import com.example.quizhelper.ui.components.AppCard
import com.example.quizhelper.ui.components.AppDivider
import com.example.quizhelper.ui.components.AppHeader
import com.example.quizhelper.ui.components.AppPrimaryButton
import com.example.quizhelper.ui.components.AppSecondaryButton
import com.example.quizhelper.ui.components.AppSegmented
import com.example.quizhelper.ui.components.AppSwitch
import com.example.quizhelper.ui.components.AppTextField
import com.example.quizhelper.ui.components.AppTextButton
import com.example.quizhelper.ui.theme.LocalQuizStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: AppSettings,
    modifier: Modifier = Modifier,
    onSave: (AppSettings) -> Unit,
    onReset: () -> Unit,
    onOpenDebug: () -> Unit,
    onStyleChange: (UiStyle) -> Unit,
) {
    val style = LocalQuizStyle.current
    // 交叉淡入淡出的新页面在 DataStore 回调前就创建，这里直接用当前主题风格作为选中值，避免选中块先回到旧值再跳回。
    var form by remember { mutableStateOf(settings.copy(uiStyle = style.style)) }
    var synced by remember { mutableStateOf(settings) }
    LaunchedEffect(settings) {
        if (settings == synced) return@LaunchedEffect
        val onlyStyleChanged = settings.copy(uiStyle = synced.uiStyle) == synced
        form = if (onlyStyleChanged) form.copy(uiStyle = settings.uiStyle) else settings
        synced = settings
    }
    var showKey by remember { mutableStateOf(false) }
    val errors = form.validate()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = style.pagePadding, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(style.sectionSpacing),
    ) {
        AppHeader(title = "设置", subtitle = "界面风格、模型接口与答题参数")

        // ---------- 界面风格 ----------
        AppCard(spacing = 12.dp) {
            Text(
                text = "界面风格",
                style = MaterialTheme.typography.titleMedium,
                color = style.onCard,
            )
            AppSegmented(
                options = UiStyle.entries.toList(),
                selected = form.uiStyle,
                onSelect = { choice ->
                    if (choice != form.uiStyle) {
                        form = form.copy(uiStyle = choice)
                        onStyleChange(choice)
                    }
                },
                label = { it.label },
                itemModifier = { option ->
                    when (option) {
                        UiStyle.APPLE -> Modifier.testTag("qh_style_apple")
                        UiStyle.MIUIX -> Modifier.testTag("qh_style_miuix")
                        UiStyle.MD3 -> Modifier.testTag("qh_style_md3")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = form.uiStyle.tagline,
                style = MaterialTheme.typography.bodySmall,
                color = style.secondaryText,
            )
        }

        // ---------- 接口配置 ----------
        AppCard(spacing = 12.dp) {
            Text(
                text = "接口配置（OpenAI 兼容）",
                style = MaterialTheme.typography.titleMedium,
                color = style.onCard,
            )
            Text(
                text = "仅支持自定义接口：填写任意兼容 OpenAI Chat Completions 协议的服务地址、模型名与 API Key。",
                style = MaterialTheme.typography.bodySmall,
                color = style.secondaryText,
            )

            AppTextField(
                value = form.baseUrl,
                onValueChange = { form = form.copy(baseUrl = it) },
                label = "Base URL",
                placeholder = "https://api.example.com/v1",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth().testTag("qh_base_url"),
            )

            AppTextField(
                value = form.apiKey,
                onValueChange = { form = form.copy(apiKey = it) },
                label = "API Key",
                placeholder = "填写模型服务商提供的 API Key",
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    AppTextButton(
                        text = if (showKey) "隐藏" else "显示",
                        onClick = { showKey = !showKey },
                    )
                },
                supportingText = "仅保存在本机应用私有存储，不要分享给他人",
                modifier = Modifier.fillMaxWidth().testTag("qh_api_key"),
            )

            AppTextField(
                value = form.textModel,
                onValueChange = { form = form.copy(textModel = it) },
                label = "文本模型（解题 / 决策）",
                supportingText = "填写服务商提供的文本模型名",
                modifier = Modifier.fillMaxWidth().testTag("qh_text_model"),
            )

            AppTextField(
                value = form.visionModel,
                onValueChange = { form = form.copy(visionModel = it) },
                label = "视觉模型（图片题 / 兜底）",
                supportingText = "填写服务商提供的视觉模型名",
                enabled = form.supportsVision,
                modifier = Modifier.fillMaxWidth().testTag("qh_vision_model"),
            )

            SwitchRow(
                title = "启用视觉模型",
                description = "图片题或节点树拿不到文字时，调用视觉模型看图理解",
                checked = form.supportsVision,
                onChange = { form = form.copy(supportsVision = it) },
                switchTag = "qh_vision_switch",
            )
        }

        // ---------- 答题参数 ----------
        AppCard(spacing = 10.dp) {
            Text(
                text = "答题参数",
                style = MaterialTheme.typography.titleMedium,
                color = style.onCard,
            )

            SliderSetting(
                title = "置信度阈值",
                valueText = String.format(Locale.US, "%.2f", form.confidenceThreshold),
                value = form.confidenceThreshold,
                range = 0.3f..1.0f,
                onChange = { form = form.copy(confidenceThreshold = it) },
            )
            SliderSetting(
                title = "步间延时",
                valueText = "${form.stepDelayMs} ms",
                value = form.stepDelayMs.toFloat(),
                range = 200f..2000f,
                onChange = { form = form.copy(stepDelayMs = it.roundToInt()) },
            )

            AppDivider()

            Text(
                text = "答案提交方式",
                style = MaterialTheme.typography.bodyLarge,
                color = style.onCard,
            )
            AppSegmented(
                options = listOf(true, false),
                selected = form.submitAnswers,
                onSelect = { form = form.copy(submitAnswers = it) },
                label = { if (it) "自动提交" else "不自动提交" },
                itemModifier = { auto ->
                    if (auto) Modifier.testTag("qh_submit_auto") else Modifier.testTag("qh_submit_manual")
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = if (form.submitAnswers) {
                    "自动点击“提交 / 交卷”类按钮并完成答题。"
                } else {
                    "只选择或填写答案，不点击“提交 / 交卷 / 完成”按钮；由你检查后手动提交。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = style.secondaryText,
            )

            AppDivider()

            SwitchRow(
                title = "截图 OCR 兜底",
                description = "学习通等网页题的选项文字不在节点树里时，用截图 OCR 补全",
                checked = form.screenshotFallback,
                onChange = { form = form.copy(screenshotFallback = it) },
                switchTag = "qh_screenshot_switch",
            )
            SwitchRow(
                title = "调试日志",
                description = "记录每一步的屏幕快照摘要与模型决策",
                checked = form.debugLogging,
                onChange = { form = form.copy(debugLogging = it) },
                switchTag = "qh_debuglog_switch",
            )

            Text(
                text = "最大步数不设上限：答题会持续到你手动停止或题目结束。",
                style = MaterialTheme.typography.bodySmall,
                color = style.tertiaryText,
            )
        }

        if (errors.isNotEmpty()) {
            AppCard(
                spacing = 4.dp,
                contentPadding = 12.dp,
                containerColor = style.danger.copy(alpha = 0.12f),
                contentColor = style.danger,
            ) {
                errors.forEach { message ->
                    Text(
                        text = "• $message",
                        color = style.danger,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            AppPrimaryButton(
                text = "保存设置",
                onClick = { onSave(form) },
                enabled = errors.isEmpty(),
                modifier = Modifier.weight(1f).testTag("qh_save_settings"),
            )
            AppSecondaryButton(
                text = "恢复默认",
                onClick = onReset,
                modifier = Modifier.weight(1f).testTag("qh_reset_settings"),
            )
        }

        AppCard(spacing = 8.dp) {
            Text(
                text = "调试",
                style = MaterialTheme.typography.titleMedium,
                color = style.onCard,
            )
            Text(
                text = "查看无障碍节点树抓取出的当前屏幕元素。",
                style = MaterialTheme.typography.bodySmall,
                color = style.secondaryText,
            )
            AppSecondaryButton(
                text = "打开屏幕快照调试",
                onClick = onOpenDebug,
                modifier = Modifier.fillMaxWidth().testTag("qh_open_debug"),
            )
        }

        Text(
            text = "当前生效：${settings.baseUrl} · ${settings.textModel} · ${settings.visionModel}",
            style = MaterialTheme.typography.bodySmall,
            color = style.secondaryText,
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SliderSetting(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    val style = LocalQuizStyle.current
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = style.onCard)
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyMedium,
                color = style.accentText,
            )
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = style.accent,
                activeTrackColor = style.accent,
                inactiveTrackColor = style.separator,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
        )
    }
}

@Composable
private fun SwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    switchTag: String? = null,
) {
    val style = LocalQuizStyle.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = style.onCard)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = style.secondaryText,
            )
        }
        AppSwitch(
            checked = checked,
            onCheckedChange = onChange,
            modifier = if (switchTag != null) Modifier.testTag(switchTag) else Modifier,
        )
    }
}
