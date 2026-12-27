package com.example.quizhelper.ui

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.quizhelper.data.AppSettings
import com.example.quizhelper.data.UiStyle
import com.example.quizhelper.overlay.OverlayController
import com.example.quizhelper.ui.components.AppCard
import com.example.quizhelper.ui.components.AppDivider
import com.example.quizhelper.ui.components.AppHeader
import com.example.quizhelper.ui.components.AppSecondaryButton
import com.example.quizhelper.ui.components.AppSwitch
import com.example.quizhelper.ui.theme.LocalQuizStyle
import com.example.quizhelper.util.PermissionUtils
import kotlin.math.abs
import kotlin.math.roundToInt

/** 首页“做题速度”滑块的三档：low / high / max，对应步间延时（毫秒）。 */
private val SPEED_LABELS = listOf("low", "high", "max")
private val SPEED_DELAYS_MS = listOf(1000, 500, 150)

private fun speedLevelOf(stepDelayMs: Int): Int =
    SPEED_DELAYS_MS.indices.minByOrNull { abs(SPEED_DELAYS_MS[it] - stepDelayMs) } ?: 1

@Composable
fun HomeScreen(
    settings: AppSettings,
    modifier: Modifier = Modifier,
    onSpeedChange: (Int) -> Unit,
    onDisableThinkingChange: (Boolean) -> Unit = {},
) {
    val style = LocalQuizStyle.current
    val permissionState = rememberRuntimePermissionState()
    val context = LocalContext.current
    val overlayEnabled by OverlayController.enabled.collectAsStateWithLifecycle()
    var speedLevel by remember(settings.stepDelayMs) { mutableStateOf(speedLevelOf(settings.stepDelayMs)) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = style.pagePadding, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(style.sectionSpacing),
    ) {
        AppHeader(title = "答题助手", subtitle = "无障碍读屏 + 大模型决策")

        AppCard(spacing = 10.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "启动悬浮窗",
                        style = MaterialTheme.typography.titleMedium,
                        color = style.onCard,
                    )
                    Text(
                        text = when {
                            !permissionState.overlayGranted -> "未授权 · 请先授予“显示在其他应用上层”权限"
                            overlayEnabled -> "已启动 · 悬浮在其它 App 顶部，可拖动 / 点按展开"
                            else -> "未启动 · 打开后在其它 App 上方显示答题状态与开关"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = style.secondaryText,
                    )
                }
                AppSwitch(
                    checked = overlayEnabled && permissionState.overlayGranted,
                    onCheckedChange = { want ->
                        if (want && !permissionState.overlayGranted) {
                            Toast.makeText(context, "请先授予悬浮窗权限", Toast.LENGTH_SHORT).show()
                            PermissionUtils.openOverlaySettings(context)
                        } else {
                            val ok = OverlayController.setEnabled(context, want && permissionState.overlayGranted)
                            if (!ok) Toast.makeText(context, "悬浮窗开启失败，请检查悬浮窗权限", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.testTag("qh_overlay_switch"),
                )
            }
            if (!permissionState.overlayGranted) {
                AppSecondaryButton(
                    text = "去授予悬浮窗权限",
                    onClick = { PermissionUtils.openOverlaySettings(context) },
                    modifier = Modifier.fillMaxWidth().testTag("qh_overlay_grant"),
                )
            }
        }

        AppCard(spacing = 10.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "做题速度",
                    style = MaterialTheme.typography.titleMedium,
                    color = style.onCard,
                )
                Text(
                    text = "${SPEED_LABELS[speedLevel]} · ${SPEED_DELAYS_MS[speedLevel]} ms",
                    style = MaterialTheme.typography.bodyMedium,
                    color = style.accentText,
                    modifier = Modifier.testTag("qh_speed_value"),
                )
            }
            SpeedSlider(
                level = speedLevel,
                onLevelChange = { speedLevel = it },
                onCommit = { onSpeedChange(SPEED_DELAYS_MS[it]) },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = when (speedLevel) {
                    0 -> "慢速：步间等待更长，适合页面加载较慢的页面，最稳妥"
                    1 -> "快速：默认速度，兼顾速度与稳定"
                    else -> "极速：等待最短，页面出现变化后立即继续（切换很慢时会多等一轮）"
                },
                style = MaterialTheme.typography.bodySmall,
                color = style.secondaryText,
            )
            AppDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "极速解题",
                        style = MaterialTheme.typography.bodyLarge,
                        color = style.onCard,
                    )
                    Text(
                        text = "关闭模型思考过程（enable_thinking=false），解题响应更快；复杂推理题可关闭恢复思考，不支持该参数的接口会自动忽略。",
                        style = MaterialTheme.typography.bodySmall,
                        color = style.secondaryText,
                    )
                }
                AppSwitch(
                    checked = settings.disableThinking,
                    onCheckedChange = onDisableThinkingChange,
                    modifier = Modifier.testTag("qh_disable_thinking"),
                )
            }
        }

        AppCard(spacing = 12.dp) {
            Text(
                text = "运行状态",
                style = MaterialTheme.typography.titleMedium,
                color = style.onCard,
            )
            StatusRow(
                title = "无障碍服务",
                subtitle = when {
                    !permissionState.accessibilityEnabled -> "未开启 · 需要到系统设置中打开"
                    permissionState.accessibilityConnected -> "已开启 · 服务已连接"
                    else -> "已开启 · 等待系统连接"
                },
                ok = permissionState.accessibilityEnabled,
            )
            StatusRow(
                title = "悬浮窗权限",
                subtitle = if (permissionState.overlayGranted) "已授权 · 可显示跨应用悬浮窗" else "未授权 · 授权后可启动悬浮窗",
                ok = permissionState.overlayGranted,
            )
            StatusRow(
                title = "模型配置",
                subtitle = if (settings.apiKeyConfigured) {
                    "${settings.textModel} / ${settings.visionModel}"
                } else {
                    "未填写 API Key · 请在设置中配置"
                },
                ok = settings.apiKeyConfigured,
            )
        }
    }
}

/**
 * 三档速度滑块，按当前界面风格选择对应设计系统的滑块样式：
 * - Apple：iOS UISlider 风格，4dp 细轨 + 主色填充 + 带柔和阴影的白色圆钮，无刻度点；
 * - Miuix：HyperOS / Miuix Slider 风格，细轨 + 主色填充 + 白色圆钮 + 关键点小圆点；
 * - MD3：Material 3 原生 Slider（粗轨、竖向把手与刻度点，跟随动态取色）。
 * 三档标签统一排在滑块下方，选中档主色加粗。
 */
@Composable
private fun SpeedSlider(
    level: Int,
    onLevelChange: (Int) -> Unit,
    onCommit: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = LocalQuizStyle.current
    Column(modifier) {
        if (style.style == UiStyle.MD3) {
            Slider(
                value = level.toFloat(),
                onValueChange = { onLevelChange(it.roundToInt().coerceIn(0, SPEED_LABELS.lastIndex)) },
                onValueChangeFinished = { onCommit(level) },
                valueRange = 0f..SPEED_LABELS.lastIndex.toFloat(),
                steps = SPEED_LABELS.size - 2,
                modifier = Modifier.fillMaxWidth().testTag("qh_speed_slider"),
            )
        } else {
            StyleTrackSlider(
                level = level,
                onLevelChange = onLevelChange,
                onCommit = onCommit,
                uiStyle = style.style,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        SpeedLabels(level)
    }
}

@Composable
private fun SpeedLabels(level: Int) {
    val style = LocalQuizStyle.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SPEED_LABELS.forEachIndexed { index, label ->
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = if (index == level) style.accentText else style.secondaryText,
                fontWeight = if (index == level) FontWeight.SemiBold else FontWeight.Normal,
                textAlign = when (index) {
                    0 -> TextAlign.Start
                    SPEED_LABELS.lastIndex -> TextAlign.End
                    else -> TextAlign.Center
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StyleTrackSlider(
    level: Int,
    onLevelChange: (Int) -> Unit,
    onCommit: (Int) -> Unit,
    uiStyle: UiStyle,
    modifier: Modifier = Modifier,
) {
    val style = LocalQuizStyle.current
    val levels = SPEED_LABELS.size
    val currentLevel by rememberUpdatedState(level)
    val currentOnLevelChange by rememberUpdatedState(onLevelChange)
    val currentOnCommit by rememberUpdatedState(onCommit)
    val density = LocalDensity.current
    val knobRadiusDp = if (uiStyle == UiStyle.APPLE) 14.dp else 12.dp
    val insetPx = with(density) { (knobRadiusDp + 3.dp).toPx() }
    var widthPx by remember { mutableStateOf(0) }

    fun levelForX(x: Float): Int {
        if (widthPx <= 0) return currentLevel
        val usable = (widthPx - insetPx * 2).coerceAtLeast(1f)
        val fraction = ((x - insetPx) / usable).coerceIn(0f, 1f)
        return (fraction * (levels - 1)).roundToInt().coerceIn(0, levels - 1)
    }

    Canvas(
        modifier = modifier
            .height(44.dp)
            .onSizeChanged { widthPx = it.width }
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    val newLevel = levelForX(pos.x)
                    currentOnLevelChange(newLevel)
                    currentOnCommit(newLevel)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { pos ->
                        currentOnLevelChange(levelForX(pos.x))
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        currentOnLevelChange(levelForX(change.position.x))
                    },
                    onDragEnd = { currentOnCommit(currentLevel) },
                    onDragCancel = { currentOnCommit(currentLevel) },
                )
            }
            .testTag("qh_speed_slider"),
    ) {
        val cy = size.height / 2f
        val startX = insetPx
        val endX = size.width - insetPx
        val thumbX = startX + (endX - startX) * (currentLevel.toFloat() / (levels - 1))
        val trackStroke = if (uiStyle == UiStyle.APPLE) 6.dp.toPx() else 8.dp.toPx()
        val trackColor = if (uiStyle == UiStyle.APPLE) style.secondaryText.copy(alpha = 0.22f) else style.switchOff

        // 轨道：Apple 用略深的半透明灰，Miuix 用澎湃开关灰
        drawLine(
            color = trackColor,
            start = Offset(startX, cy),
            end = Offset(endX, cy),
            strokeWidth = trackStroke,
            cap = StrokeCap.Round,
        )
        if (currentLevel > 0) {
            drawLine(
                color = style.accent,
                start = Offset(startX, cy),
                end = Offset(thumbX, cy),
                strokeWidth = trackStroke,
                cap = StrokeCap.Round,
            )
        }

        if (uiStyle == UiStyle.MIUIX) {
            // Miuix：关键点小圆点（未选中）
            for (i in 0 until levels) {
                if (i == currentLevel) continue
                val x = startX + (endX - startX) * (i.toFloat() / (levels - 1))
                drawCircle(
                    color = style.secondaryText.copy(alpha = 0.4f),
                    radius = 3.dp.toPx(),
                    center = Offset(x, cy),
                )
            }
        }

        // 圆钮：白色圆形 + 柔和阴影
        val r = knobRadiusDp.toPx()
        drawCircle(
            color = Color.Black.copy(alpha = 0.16f),
            radius = r + 0.5.dp.toPx(),
            center = Offset(thumbX, cy + 1.5.dp.toPx()),
        )
        drawCircle(
            color = Color.White,
            radius = r,
            center = Offset(thumbX, cy),
        )
        if (uiStyle == UiStyle.MIUIX) {
            // Miuix：圆钮中央主色小点标识当前档位
            drawCircle(
                color = style.accent,
                radius = 3.5.dp.toPx(),
                center = Offset(thumbX, cy),
            )
        }
    }
}

@Composable
private fun StatusRow(title: String, subtitle: String, ok: Boolean) {
    val style = LocalQuizStyle.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (ok) style.success else style.danger),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = style.onCard)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = style.secondaryText,
            )
        }
    }
}
