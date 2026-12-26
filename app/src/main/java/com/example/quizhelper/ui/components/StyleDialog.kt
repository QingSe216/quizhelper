package com.example.quizhelper.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.quizhelper.data.UiStyle
import com.example.quizhelper.ui.theme.LocalQuizStyle

/**
 * 三风格统一弹窗：
 * - Apple：iOS 提醒框（居中标题、细分割线、底部左右文字按钮）
 * - Miuix：澎湃大圆角卡片 + 并排圆角按钮
 * - MD3：Material 3 原生 AlertDialog（动态取色、右下文字按钮）
 */
@Composable
fun QuizStyleDialog(
    title: String,
    onDismissRequest: () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    dismissText: String? = null,
    onDismiss: (() -> Unit)? = null,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val style = LocalQuizStyle.current
    val handleDismiss: () -> Unit = { onDismiss?.invoke() ?: onDismissRequest() }

    if (style.style == UiStyle.MD3) {
        AlertDialog(
            modifier = modifier.testTag("qh_dialog"),
            onDismissRequest = onDismissRequest,
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 340.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = style.secondaryText,
                            )
                        }
                        content?.invoke(this)
                    }
                    if (actionText != null && onAction != null) {
                        AppTextButton(
                            text = actionText,
                            onClick = onAction,
                            modifier = Modifier.testTag("qh_dialog_action"),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirm,
                    modifier = Modifier.testTag("qh_dialog_confirm"),
                ) { Text(confirmText) }
            },
            dismissButton = if (dismissText != null) {
                {
                    TextButton(
                        onClick = handleDismiss,
                        modifier = Modifier.testTag("qh_dialog_dismiss"),
                    ) { Text(dismissText) }
                }
            } else null,
        )
        return
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = modifier.fillMaxWidth(0.86f).testTag("qh_dialog"),
            shape = RoundedCornerShape(if (style.style == UiStyle.APPLE) 14.dp else style.cardRadius),
            color = style.cardBg,
            contentColor = style.onCard,
            shadowElevation = 16.dp,
        ) {
            if (style.style == UiStyle.APPLE) {
                // ---------- Apple：iOS 提醒框 ----------
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = style.onCard,
                            textAlign = TextAlign.Center,
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = style.secondaryText,
                                textAlign = TextAlign.Center,
                            )
                        }
                        if (content != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 340.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) { content.invoke(this) }
                        }
                        if (actionText != null && onAction != null) {
                            AppTextButton(
                                text = actionText,
                                onClick = onAction,
                                modifier = Modifier.testTag("qh_dialog_action"),
                            )
                        }
                    }
                    AppDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (dismissText != null) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(onClick = handleDismiss)
                                    .testTag("qh_dialog_dismiss"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = dismissText,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = style.accentText,
                                    maxLines = 1,
                                )
                            }
                            Box(Modifier.width(0.5.dp).height(44.dp).background(style.separator))
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clickable(onClick = onConfirm)
                                .testTag("qh_dialog_confirm"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = confirmText,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = style.accentText,
                                maxLines = 1,
                            )
                        }
                    }
                }
            } else {
                // ---------- Miuix：澎湃风格大圆角卡片 ----------
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = style.onCard,
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = style.secondaryText,
                            )
                        }
                    }
                    if (content != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 340.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) { content.invoke(this) }
                    }
                    if (actionText != null && onAction != null) {
                        AppTextButton(
                            text = actionText,
                            onClick = onAction,
                            modifier = Modifier.testTag("qh_dialog_action"),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (dismissText != null) {
                            AppSecondaryButton(
                                text = dismissText,
                                onClick = handleDismiss,
                                modifier = Modifier.weight(1f).testTag("qh_dialog_dismiss"),
                            )
                        }
                        AppPrimaryButton(
                            text = confirmText,
                            onClick = onConfirm,
                            modifier = Modifier.weight(1f).testTag("qh_dialog_confirm"),
                        )
                    }
                }
            }
        }
    }
}
