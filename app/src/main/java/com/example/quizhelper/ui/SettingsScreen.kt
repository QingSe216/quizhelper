package com.example.quizhelper.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import com.example.quizhelper.ui.components.QuizStyleDialog
import com.example.quizhelper.ui.theme.LocalQuizStyle
import com.example.quizhelper.update.DownloadProgress
import com.example.quizhelper.update.ReleaseInfo
import com.example.quizhelper.update.UpdateChecker
import com.example.quizhelper.update.UpdateDownloader
import com.example.quizhelper.update.UpdateInstaller
import com.example.quizhelper.update.UpdateResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import java.io.File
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
    onOpenAnnouncement: () -> Unit = {},
    announcementLoading: Boolean = false,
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appVersion = remember { UpdateChecker.currentVersion(context) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf<UpdateResult?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf(DownloadProgress()) }
    var downloadError by remember { mutableStateOf<String?>(null) }
    var downloadDoneFile by remember { mutableStateOf<File?>(null) }
    var downloadRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var installPermissionNeeded by remember { mutableStateOf(false) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    fun resetDownloadState() {
        val job = downloadJob
        downloadJob = null
        job?.cancel()
        downloading = false
        downloadError = null
        downloadDoneFile = null
        downloadRelease = null
        installPermissionNeeded = false
        downloadProgress = DownloadProgress()
    }

    fun tryInstall(file: File) {
        if (!UpdateInstaller.canInstall(context)) {
            installPermissionNeeded = true
            UpdateInstaller.openInstallPermissionSettings(context)
            return
        }
        if (UpdateInstaller.install(context, file)) {
            resetDownloadState()
        } else {
            downloadError = "无法调起系统安装器，请手动安装：${file.absolutePath}"
        }
    }

    fun startDownload(release: ReleaseInfo) {
        val url = release.apkUrl ?: release.releaseUrl
        val oldJob = downloadJob
        downloadJob = null
        oldJob?.cancel()
        updateResult = null
        downloadRelease = release
        downloadError = null
        downloadDoneFile = null
        installPermissionNeeded = false
        downloading = true
        downloadProgress = DownloadProgress(
            downloaded = 0L,
            total = release.apkSize,
            bytesPerSecond = 0L,
            source = "正在测速选择最快镜像…",
            threads = UpdateDownloader.THREAD_COUNT,
        )
        downloadJob = scope.launch {
            val self = currentCoroutineContext()[Job]
            try {
                val result = UpdateDownloader.download(
                    context = context,
                    apkUrl = url,
                    destFile = UpdateInstaller.apkFile(context, release.version),
                    onProgress = { p -> if (downloadJob === self) downloadProgress = p },
                )
                if (downloadJob === self) {
                    downloading = false
                    downloadDoneFile = result.file
                    installPermissionNeeded = !UpdateInstaller.canInstall(context)
                }
            } catch (e: CancellationException) {
                if (downloadJob === self) downloading = false
                throw e
            } catch (e: Exception) {
                if (downloadJob === self) {
                    downloading = false
                    downloadError = e.message ?: e.javaClass.simpleName
                }
            }
        }
    }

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
                range = 100f..2000f,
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

        // ---------- 关于与检查更新 ----------
        AppCard(spacing = 10.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "关于",
                        style = MaterialTheme.typography.titleMedium,
                        color = style.onCard,
                    )
                    Text(
                        text = "答题助手（QuizHelper）",
                        style = MaterialTheme.typography.bodyLarge,
                        color = style.onCard,
                    )
                    Text(
                        text = "版本 v$appVersion",
                        style = MaterialTheme.typography.bodySmall,
                        color = style.secondaryText,
                        modifier = Modifier.testTag("qh_about_version"),
                    )
                }
                AppSecondaryButton(
                    text = if (checkingUpdate) "检查中…" else "检查更新",
                    onClick = {
                        if (!checkingUpdate) {
                            checkingUpdate = true
                            scope.launch {
                                val result = UpdateChecker.check(context)
                                checkingUpdate = false
                                updateResult = result
                            }
                        }
                    },
                    enabled = !checkingUpdate,
                    modifier = Modifier.testTag("qh_check_update"),
                )
            }
            Text(
                text = "基于 Android 无障碍服务 + 大模型（OpenAI 兼容接口）的答题辅助演示项目。仅供学习与技术研究，请勿用于考试作弊或任何违规场景。",
                style = MaterialTheme.typography.bodySmall,
                color = style.secondaryText,
            )
            AppDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "开源仓库",
                        style = MaterialTheme.typography.bodyLarge,
                        color = style.onCard,
                    )
                    Text(
                        text = "github.com/QingSe216/quizhelper",
                        style = MaterialTheme.typography.bodySmall,
                        color = style.secondaryText,
                    )
                }
                AppTextButton(
                    text = "在浏览器打开",
                    onClick = { UpdateChecker.openUrl(context, UpdateChecker.REPO_URL) },
                    modifier = Modifier.testTag("qh_open_repo"),
                )
            }
            AppDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "公告",
                        style = MaterialTheme.typography.bodyLarge,
                        color = style.onCard,
                    )
                    Text(
                        text = "查看最新的版本动态与使用提示",
                        style = MaterialTheme.typography.bodySmall,
                        color = style.secondaryText,
                    )
                }
                AppTextButton(
                    text = if (announcementLoading) "获取中…" else "查看公告",
                    onClick = onOpenAnnouncement,
                    enabled = !announcementLoading,
                    modifier = Modifier.testTag("qh_open_announcement"),
                )
            }
        }

        // ---------- 检查更新结果弹窗（三风格统一组件） ----------
        updateResult?.let { result ->
            when (result) {
                is UpdateResult.Available -> QuizStyleDialog(
                    title = "发现新版本 v${result.release.version}",
                    subtitle = "当前版本 v${result.current}",
                    confirmText = "去下载",
                    onConfirm = { startDownload(result.release) },
                    dismissText = "稍后",
                    onDismiss = { updateResult = null },
                    onDismissRequest = { updateResult = null },
                ) {
                    Text(
                        text = readableNotes(result.release.notes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = style.secondaryText,
                    )
                }
                is UpdateResult.UpToDate -> QuizStyleDialog(
                    title = "已是最新版本",
                    subtitle = "当前版本 v${result.current}",
                    confirmText = "知道了",
                    onConfirm = { updateResult = null },
                    onDismissRequest = { updateResult = null },
                ) {
                    Text(
                        text = "你正在使用最新版本，无需更新。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = style.secondaryText,
                    )
                }
                is UpdateResult.Failed -> QuizStyleDialog(
                    title = "检查更新失败",
                    confirmText = "知道了",
                    onConfirm = { updateResult = null },
                    onDismissRequest = { updateResult = null },
                ) {
                    Text(
                        text = result.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = style.secondaryText,
                    )
                }
            }
        }

        // ---------- 应用内下载 / 安装弹窗 ----------
        if (downloading && downloadRelease != null) {
            val release = downloadRelease!!
            val p = downloadProgress
            val releasedTotal = if (p.total > 0L) p.total else release.apkSize
            QuizStyleDialog(
                title = "正在下载 v${release.version}",
                subtitle = p.source.ifBlank { "正在测速选择最快镜像…" },
                confirmText = "取消下载",
                onConfirm = { resetDownloadState() },
                onDismissRequest = { resetDownloadState() },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(style.separator),
                    ) {
                        if (p.fraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(p.fraction)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(style.accent),
                            )
                        }
                    }
                    Text(
                        text = if (releasedTotal > 0L) {
                            "${p.percent}%  ${formatBytes(p.downloaded)} / ${formatBytes(releasedTotal)}  ${p.speedText}"
                        } else {
                            "正在连接下载源…  ${p.speedText}"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = style.onCard,
                        modifier = Modifier.testTag("qh_download_progress"),
                    )
                    Text(
                        text = "自动测速选择最快镜像 · ${p.threads} 线程分段下载，失败自动换源续传",
                        style = MaterialTheme.typography.bodySmall,
                        color = style.secondaryText,
                    )
                }
            }
        }

        if (!downloading && downloadError != null && downloadRelease != null) {
            val release = downloadRelease!!
            QuizStyleDialog(
                title = "下载失败",
                subtitle = "v${release.version}",
                confirmText = "重试",
                onConfirm = { startDownload(release) },
                dismissText = "取消",
                onDismiss = { resetDownloadState() },
                onDismissRequest = { resetDownloadState() },
            ) {
                Text(
                    text = downloadError ?: "未知错误",
                    style = MaterialTheme.typography.bodyMedium,
                    color = style.secondaryText,
                )
            }
        }

        if (!downloading && downloadDoneFile != null && downloadRelease != null) {
            val file = downloadDoneFile!!
            val release = downloadRelease!!
            QuizStyleDialog(
                title = if (installPermissionNeeded) "需要安装权限" else "下载完成",
                subtitle = "v${release.version} · ${formatBytes(file.length())}",
                confirmText = if (installPermissionNeeded) "去授权并安装" else "立即安装",
                onConfirm = { tryInstall(file) },
                dismissText = "稍后",
                onDismiss = { resetDownloadState() },
                onDismissRequest = { resetDownloadState() },
            ) {
                Text(
                    text = if (installPermissionNeeded) {
                        "安装包已下载到本机，但系统尚未允许 QuizHelper 安装应用。请在打开的设置页中允许“安装未知应用”，返回后点击“去授权并安装”。"
                    } else {
                        "安装包已下载并通过大小校验，点击“立即安装”将调起系统安装器覆盖安装，原有设置和数据会保留。"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = style.secondaryText,
                )
            }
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

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    return when {
        bytes >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f GB", bytes / 1073741824f)
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / 1048576f)
        bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024f)
        else -> "$bytes B"
    }
}

private fun readableNotes(notes: String): String {
    val sb = StringBuilder()
    for (raw in notes.lines()) {
        var line = raw.trim()
        if (line.isEmpty()) {
            if (sb.isNotEmpty() && !sb.endsWith("\n")) sb.append('\n')
            continue
        }
        line = line.replace("**", "")
        line = line.trimStart('#').trimStart()
        if (line.startsWith(">")) line = line.trimStart('>').trim()
        if (line.startsWith("- ") || line.startsWith("* ")) line = "• " + line.substring(2)
        if (line.isBlank()) continue
        if (sb.isNotEmpty()) sb.append('\n')
        sb.append(line)
    }
    return sb.toString().trim().ifBlank { "暂无更新说明" }
}
