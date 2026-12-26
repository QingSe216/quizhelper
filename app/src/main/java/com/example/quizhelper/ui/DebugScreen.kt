package com.example.quizhelper.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.quizhelper.perception.ScreenElement
import com.example.quizhelper.perception.ScreenSnapshotter
import com.example.quizhelper.ui.components.AppCard
import com.example.quizhelper.ui.components.AppPrimaryButton
import com.example.quizhelper.ui.components.AppSecondaryButton
import com.example.quizhelper.ui.components.AppTextButton
import com.example.quizhelper.ui.theme.LocalQuizStyle
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun DebugScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val style = LocalQuizStyle.current
    val permissionState = rememberRuntimePermissionState()
    val snapshot by ScreenSnapshotter.snapshot.collectAsStateWithLifecycle()
    val pending by ScreenSnapshotter.capturePending.collectAsStateWithLifecycle()
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    var message by remember { mutableStateOf<String?>(null) }

    BackHandler(onBack = onBack)
    LaunchedEffect(message) {
        if (message != null) {
            delay(2500)
            message = null
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = style.pagePadding, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "屏幕快照调试",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = style.onCard,
                )
                AppTextButton(text = "返回", onClick = onBack)
            }
        }

        item {
            AppCard(spacing = 10.dp) {
                Text(
                    text = "抓取控制",
                    style = MaterialTheme.typography.titleMedium,
                    color = style.onCard,
                )
                Text(
                    text = when {
                        !permissionState.accessibilityEnabled -> "无障碍服务：未开启，请先到“权限引导”开启"
                        permissionState.accessibilityConnected -> "无障碍服务：已开启 · 已连接"
                        else -> "无障碍服务：已开启 · 等待系统连接"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (permissionState.accessibilityEnabled) style.success else style.danger,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AppPrimaryButton(
                        text = "立即抓取",
                        onClick = { ScreenSnapshotter.captureNow() },
                        enabled = permissionState.accessibilityEnabled && !pending,
                        modifier = Modifier.weight(1f).testTag("qh_debug_capture"),
                    )
                    AppSecondaryButton(
                        text = "5 秒后抓取",
                        onClick = {
                            ScreenSnapshotter.captureAfter(5_000L)
                            (context as? Activity)?.moveTaskToBack(true)
                        },
                        enabled = permissionState.accessibilityEnabled && !pending,
                        modifier = Modifier.weight(1f).testTag("qh_debug_capture_delayed"),
                    )
                }

                Text(
                    text = "说明：“立即抓取”读取当前页面（即本应用界面）；“5 秒后抓取”会把本应用退到后台，请在 5 秒内打开目标答题页面，抓取完成后回到本应用即可查看那一屏的元素。",
                    style = MaterialTheme.typography.bodySmall,
                    color = style.secondaryText,
                )
                if (pending) {
                    Text(
                        text = "等待抓取中…（请在 5 秒内切换到目标页面）",
                        style = MaterialTheme.typography.bodySmall,
                        color = style.accentText,
                    )
                }
                message?.let { text ->
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall,
                        color = style.success,
                    )
                }
            }
        }

        val current = snapshot
        if (current == null) {
            item {
                AppCard {
                    Text(
                        text = "尚未抓取快照。点击上方“立即抓取”查看当前页面；或点击“5 秒后抓取”并在 5 秒内切到目标应用页面。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = style.secondaryText,
                    )
                }
            }
        } else {
            item {
                AppCard(spacing = 6.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "快照信息",
                            style = MaterialTheme.typography.titleMedium,
                            color = style.onCard,
                        )
                        AppTextButton(
                            text = "复制 JSON",
                            onClick = {
                                val json = runCatching { current.toDebugJson() }.getOrElse { error ->
                                    Log.e(TAG, "toDebugJson failed", error)
                                    ""
                                }
                                Log.i(TAG, "copyJson clicked, jsonLength=${json.length}")
                                val copied = runCatching {
                                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                                    checkNotNull(clipboard) { "ClipboardManager unavailable" }
                                    clipboard.setPrimaryClip(
                                        ClipData.newPlainText("screen-snapshot", json),
                                    )
                                }.onFailure { error ->
                                    Log.e(TAG, "copyJson failed", error)
                                }.isSuccess
                                val feedback = if (copied) {
                                    "已复制快照 JSON 到剪贴板（${json.length} 字符）"
                                } else {
                                    "复制失败：无法写入剪贴板"
                                }
                                message = feedback
                                Toast.makeText(context, feedback, Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.testTag("qh_debug_copy_json"),
                        )
                    }
                    InfoLine("抓取时间", timeFormatter.format(Date(current.timestamp)))
                    InfoLine("来源包名", current.packageName.ifBlank { "(未知)" })
                    InfoLine("窗口标题", current.windowTitle?.takeIf { it.isNotBlank() } ?: "(无)")
                    InfoLine("屏幕尺寸", "${current.screenWidth} × ${current.screenHeight}")
                    InfoLine(
                        "元素数量",
                        "${current.elements.size}" + if (current.truncated) "（达到上限，已截断）" else "",
                    )
                    current.error?.let { error ->
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = style.danger,
                        )
                    }
                }
            }

            if (current.elements.isEmpty()) {
                item {
                    Text(
                        text = "当前快照没有可展示的元素。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = style.secondaryText,
                    )
                }
            } else {
                items(current.elements, key = { element -> element.id }) { element ->
                    ElementCard(
                        element = element,
                        screenWidth = current.screenWidth,
                        screenHeight = current.screenHeight,
                    )
                }
            }
        }
    }
}

@Composable
private fun ElementCard(element: ScreenElement, screenWidth: Int, screenHeight: Int) {
    val style = LocalQuizStyle.current
    AppCard(contentPadding = 12.dp, spacing = 4.dp) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "#${element.id}",
                style = MaterialTheme.typography.labelLarge,
                color = style.accentText,
            )
            Text(
                text = element.displayText.ifBlank { "(无文字)" },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = style.onCard,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            text = element.className.substringAfterLast('.').ifBlank { "(未知控件)" },
            style = MaterialTheme.typography.labelMedium,
            color = style.secondaryText,
        )
        if (element.viewId.isNotBlank()) {
            Text(
                text = "id: ${element.viewId}",
                style = MaterialTheme.typography.bodySmall,
                color = style.secondaryText,
                fontFamily = FontFamily.Monospace,
            )
        }
        val centerX = element.bounds.centerXPct(screenWidth).roundToInt()
        val centerY = element.bounds.centerYPct(screenHeight).roundToInt()
        Text(
            text = "bounds [${element.bounds.left},${element.bounds.top}][${element.bounds.right},${element.bounds.bottom}] · 中心 $centerX%, $centerY%",
            style = MaterialTheme.typography.bodySmall,
            color = style.secondaryText,
        )
        val flags = buildList {
            if (element.clickable) {
                add("可点击")
            } else {
                element.clickableAncestorId?.let { ancestor -> add("可点(父级 #$ancestor)") }
            }
            if (element.editable) add("可输入")
            if (element.checkable) add(if (element.checked) "checked" else "checkable")
            if (element.selected) add("selected")
            if (element.focused) add("有焦点")
            if (element.scrollable) add("可滚动")
            if (!element.enabled) add("disabled")
        }
        if (flags.isNotEmpty()) {
            Text(
                text = flags.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = style.accentText,
            )
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    val style = LocalQuizStyle.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = style.secondaryText,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = style.onCard,
        )
    }
}

private const val TAG = "DebugScreen"
