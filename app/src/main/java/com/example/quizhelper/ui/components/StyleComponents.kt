package com.example.quizhelper.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.quizhelper.data.UiStyle
import com.example.quizhelper.ui.theme.LocalQuizStyle

/**
 * 三套风格（Apple / Miuix / MD3）共用的自绘轻量组件：
 * 读取 LocalQuizStyle 的 token 决定圆角、配色、高度与开关形态。
 * MD3 尽量使用 Material3 原生组件（含动态取色）；
 * Apple / Miuix 使用自绘 token 还原 iOS / 澎湃风格。
 */

@Composable
fun AppHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    val style = LocalQuizStyle.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = if (style.style == UiStyle.MD3) MaterialTheme.colorScheme.onBackground else style.onCard,
            fontWeight = if (style.style == UiStyle.MD3) null else FontWeight.Bold,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = style.secondaryText,
            )
        }
    }
}

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    spacing: Dp = 10.dp,
    contentPadding: Dp? = null,
    containerColor: Color? = null,
    contentColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val style = LocalQuizStyle.current
    val padding = contentPadding ?: style.cardPadding
    val bg = containerColor ?: style.cardBg
    val fg = contentColor ?: style.onCard
    if (style.style == UiStyle.MD3) {
        Card(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(style.cardRadius),
            colors = CardDefaults.cardColors(containerColor = bg, contentColor = fg),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(padding),
                verticalArrangement = Arrangement.spacedBy(spacing),
                content = content,
            )
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(style.cardRadius),
            color = bg,
            contentColor = fg,
            shadowElevation = style.cardElevation,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(padding),
                verticalArrangement = Arrangement.spacedBy(spacing),
                content = content,
            )
        }
    }
}

@Composable
fun AppDivider(
    modifier: Modifier = Modifier,
    color: Color? = null,
) {
    val style = LocalQuizStyle.current
    val thickness = if (style.style == UiStyle.APPLE) 0.5.dp else 1.dp
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(thickness)
            .background(color ?: style.separator),
    )
}

@Composable
fun AppPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val style = LocalQuizStyle.current
    if (style.style == UiStyle.MD3) {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.height(style.buttonHeight),
        ) {
            Text(text)
        }
    } else {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.height(style.buttonHeight),
            shape = RoundedCornerShape(style.buttonRadius),
            colors = ButtonDefaults.buttonColors(
                containerColor = style.accent,
                contentColor = style.onAccent,
                disabledContainerColor = style.accent.copy(alpha = 0.35f),
                disabledContentColor = Color.White.copy(alpha = 0.7f),
            ),
            elevation = null,
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun AppSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val style = LocalQuizStyle.current
    if (style.style == UiStyle.MD3) {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.height(style.buttonHeight),
        ) {
            Text(text)
        }
    } else {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.height(style.buttonHeight),
            shape = RoundedCornerShape(style.buttonRadius),
            colors = ButtonDefaults.buttonColors(
                containerColor = style.secondaryButtonBg,
                contentColor = style.secondaryButtonText,
                disabledContainerColor = style.secondaryButtonBg.copy(alpha = 0.5f),
                disabledContentColor = style.secondaryButtonText.copy(alpha = 0.5f),
            ),
            elevation = null,
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun AppTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val style = LocalQuizStyle.current
    TextButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            color = if (enabled) style.accentText else style.tertiaryText,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/** 风格化开关：Apple 为 51×31 绿色胶囊、Miuix 为 46×26 蓝色胶囊、MD3 使用原生 Switch。 */
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val style = LocalQuizStyle.current
    if (style.style == UiStyle.MD3) {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
            enabled = enabled,
        )
        return
    }
    val trackColor by animateColorAsState(
        targetValue = if (enabled) {
            if (checked) style.switchOn else style.switchOff
        } else {
            (if (checked) style.switchOn else style.switchOff).copy(alpha = 0.45f)
        },
        label = "switchTrack",
    )
    val thumbSize = style.switchHeight - (style.switchPadding + style.switchPadding)
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) style.switchWidth - style.switchHeight else 0.dp,
        label = "switchThumb",
    )
    Box(
        modifier = modifier
            .width(style.switchWidth)
            .height(style.switchHeight)
            .clip(CircleShape)
            .background(trackColor)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(style.switchPadding),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(thumbSize)
                .clip(CircleShape)
                .background(style.switchThumb),
        )
    }
}

/** 分段选择器：Apple 白色滑块、Miuix 主色滑块、MD3 主色胶囊。 */
@Composable
fun <T> AppSegmented(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    itemModifier: (T) -> Modifier = { Modifier },
    enabled: Boolean = true,
) {
    val style = LocalQuizStyle.current
    val itemHeight = when (style.style) {
        UiStyle.APPLE -> 32.dp
        UiStyle.MIUIX -> 38.dp
        UiStyle.MD3 -> 40.dp
    }
    val outerPadding = if (style.style == UiStyle.MD3) 4.dp else 3.dp
    val gap = if (style.style == UiStyle.MD3) 4.dp else 2.dp
    val itemRadius = (style.segmentRadius - outerPadding).coerceAtLeast(4.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(style.segmentRadius))
            .background(style.segmentTrack)
            .padding(outerPadding),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 按风格分 key：切换风格时重置动画初值，避免在旧风格与新风格颜色之间插值（白↔蓝会发灰）。
        key(style.style) {
        options.forEach { option ->
            val isSelected = option == selected
            val bg by animateColorAsState(
                targetValue = if (isSelected) style.segmentSelectedBg else style.segmentSelectedBg.copy(alpha = 0f),
                animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                label = "segmentBg",
            )
            val fg by animateColorAsState(
                targetValue = if (isSelected) style.segmentSelectedText else style.segmentText,
                label = "segmentFg",
            )
            Box(
                modifier = itemModifier(option)
                    .weight(1f)
                    .height(itemHeight)
                    .clip(RoundedCornerShape(itemRadius))
                    .background(bg)
                    .selectable(
                        selected = isSelected,
                        enabled = enabled,
                        role = Role.Tab,
                        onClick = { onSelect(option) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label(option),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (enabled) fg else fg.copy(alpha = 0.5f),
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
        }
    }
}

@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    supportingText: String? = null,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    trailingIcon: (@Composable () -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    val style = LocalQuizStyle.current
    if (style.style == UiStyle.MD3) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            placeholder = placeholder?.let { { Text(it) } },
            supportingText = supportingText?.let { { Text(it) } },
            enabled = enabled,
            singleLine = singleLine,
            trailingIcon = trailingIcon,
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            modifier = modifier,
        )
    } else {
        TextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            placeholder = placeholder?.let { { Text(it) } },
            supportingText = supportingText?.let { { Text(it) } },
            enabled = enabled,
            singleLine = singleLine,
            trailingIcon = trailingIcon,
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            shape = RoundedCornerShape(style.fieldRadius),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = style.fieldBg,
                unfocusedContainerColor = style.fieldBg,
                disabledContainerColor = style.fieldBg,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                cursorColor = style.accent,
                focusedLabelColor = style.accentText,
                unfocusedLabelColor = style.secondaryText,
                focusedTextColor = style.onCard,
                unfocusedTextColor = style.onCard,
                disabledTextColor = style.tertiaryText,
                focusedPlaceholderColor = style.tertiaryText,
                unfocusedPlaceholderColor = style.tertiaryText,
                disabledPlaceholderColor = style.tertiaryText,
                focusedSupportingTextColor = style.secondaryText,
                unfocusedSupportingTextColor = style.secondaryText,
                disabledSupportingTextColor = style.secondaryText,
            ),
            modifier = modifier,
        )
    }
}

enum class NavGlyphType { HOME, SHIELD, SETTINGS }

data class BottomNavItem<T>(
    val value: T,
    val label: String,
    val glyph: NavGlyphType,
)

@Composable
fun NavGlyph(
    glyph: NavGlyphType,
    color: Color,
    filled: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(24.dp)) {
        val w = size.width
        val h = size.height
        val strokeWidth = (if (filled) 2.0f else 1.6f).dp.toPx()
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (glyph) {
            NavGlyphType.HOME -> {
                val filledPath = Path().apply {
                    moveTo(w * 0.5f, h * 0.13f)
                    lineTo(w * 0.9f, h * 0.49f)
                    lineTo(w * 0.79f, h * 0.49f)
                    lineTo(w * 0.79f, h * 0.87f)
                    lineTo(w * 0.21f, h * 0.87f)
                    lineTo(w * 0.21f, h * 0.49f)
                    lineTo(w * 0.1f, h * 0.49f)
                    close()
                }
                if (filled) drawPath(filledPath, color)
                val outline = Path().apply {
                    moveTo(w * 0.11f, h * 0.48f)
                    lineTo(w * 0.5f, h * 0.14f)
                    lineTo(w * 0.89f, h * 0.48f)
                    moveTo(w * 0.21f, h * 0.46f)
                    lineTo(w * 0.21f, h * 0.86f)
                    lineTo(w * 0.79f, h * 0.86f)
                    lineTo(w * 0.79f, h * 0.46f)
                }
                drawPath(outline, color, style = stroke)
            }
            NavGlyphType.SHIELD -> {
                val shield = Path().apply {
                    moveTo(w * 0.5f, h * 0.1f)
                    lineTo(w * 0.84f, h * 0.22f)
                    lineTo(w * 0.84f, h * 0.49f)
                    cubicTo(w * 0.84f, h * 0.71f, w * 0.68f, h * 0.85f, w * 0.5f, h * 0.92f)
                    cubicTo(w * 0.32f, h * 0.85f, w * 0.16f, h * 0.71f, w * 0.16f, h * 0.49f)
                    lineTo(w * 0.16f, h * 0.22f)
                    close()
                }
                if (filled) drawPath(shield, color)
                drawPath(shield, color, style = stroke)
                if (filled) {
                    val check = Path().apply {
                        moveTo(w * 0.33f, h * 0.49f)
                        lineTo(w * 0.45f, h * 0.61f)
                        lineTo(w * 0.68f, h * 0.37f)
                    }
                    drawPath(check, Color.White, style = Stroke(width = 2.0f.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            NavGlyphType.SETTINGS -> {
                val ys = floatArrayOf(0.3f, 0.5f, 0.7f)
                val knobs = floatArrayOf(0.38f, 0.64f, 0.46f)
                for (i in ys.indices) {
                    val y = h * ys[i]
                    drawLine(
                        color = color,
                        start = Offset(w * 0.14f, y),
                        end = Offset(w * 0.86f, y),
                        strokeWidth = strokeWidth,
                        cap = StrokeCap.Round,
                    )
                    drawCircle(
                        color = color,
                        radius = (if (filled) 2.8f else 2.2f).dp.toPx(),
                        center = Offset(w * knobs[i], y),
                    )
                }
            }
        }
    }
}

@Composable
private fun NavItemContent(
    label: String,
    glyph: NavGlyphType,
    selected: Boolean,
    tint: Color,
    selectedBackground: Color,
    height: Dp,
    radius: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 用同色系 alpha 淡入淡出，避免向 Color.Transparent（透明黑）插值时闪灰。
    val itemBg by animateColorAsState(
        targetValue = if (selected) selectedBackground else selectedBackground.copy(alpha = 0f),
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "navItemBg",
    )
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(radius))
            .background(itemBg)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        NavGlyph(glyph = glyph, color = tint, filled = selected)
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

@Composable
fun <T> AppBottomBar(
    items: List<BottomNavItem<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = LocalQuizStyle.current
    when (style.style) {
        UiStyle.MD3 -> {
            NavigationBar(
                modifier = modifier.fillMaxWidth(),
                containerColor = style.barBg,
            ) {
                items.forEach { item ->
                    val isSelected = item.value == selected
                    NavigationBarItem(
                        selected = isSelected,
                        onClick = { onSelect(item.value) },
                        icon = {
                            NavGlyph(
                                glyph = item.glyph,
                                color = if (isSelected) style.accent else style.secondaryText,
                                filled = isSelected,
                            )
                        },
                        label = { Text(item.label) },
                    )
                }
            }
        }
        UiStyle.APPLE -> {
            Surface(
                modifier = modifier.fillMaxWidth(),
                color = style.barBg,
                shadowElevation = 0.dp,
            ) {
                Column(Modifier.fillMaxWidth()) {
                    AppDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .height(52.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        items.forEach { item ->
                            val isSelected = item.value == selected
                            NavItemContent(
                                label = item.label,
                                glyph = item.glyph,
                                selected = isSelected,
                                tint = if (isSelected) style.accent else style.secondaryText,
                                selectedBackground = Color.Transparent,
                                height = 52.dp,
                                radius = 0.dp,
                                onClick = { onSelect(item.value) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
        UiStyle.MIUIX -> {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp),
                    shape = RoundedCornerShape(30.dp),
                    color = style.barBg,
                    shadowElevation = 6.dp,
                ) {
                    // 单个胶囊指示器平滑滑动到选中项，避免双项淡入淡出产生的闪烁。
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                    ) {
                        val itemWidth = maxWidth / items.size
                        val selectedIndex = items.indexOfFirst { it.value == selected }.coerceAtLeast(0)
                        val indicatorOffset by animateDpAsState(
                            targetValue = itemWidth * selectedIndex,
                            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                            label = "navIndicator",
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .offset(x = indicatorOffset)
                                .width(itemWidth)
                                .height(46.dp)
                                .clip(RoundedCornerShape(23.dp))
                                .background(style.accentSoft),
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            items.forEach { item ->
                                val isSelected = item.value == selected
                                NavItemContent(
                                    label = item.label,
                                    glyph = item.glyph,
                                    selected = isSelected,
                                    tint = if (isSelected) style.accent else style.secondaryText,
                                    selectedBackground = Color.Transparent,
                                    height = 46.dp,
                                    radius = 23.dp,
                                    onClick = { onSelect(item.value) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
