package com.example.quizhelper.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.quizhelper.data.UiStyle

/**
 * 三套风格的设计 token：
 * - APPLE：参考 Apple Human Interface Guidelines / apple-design skill tokens
 *   （分组背景 #F2F2F7、白色卡片、系统蓝 #007AFF、圆角 10/14/22、iOS 字号体系）
 * - MIUIX：参考 GitHub compose-miuix-ui/miuix 的 Colors.kt 与 TextStyles.kt
 *   （主色 #3482FF、背景 #F7F7F7、纯白卡片、分隔线 #E0E0E0、大圆角）
 * - MD3：Google Material 3 / Material You（系统动态取色 + 默认 M3 组件）
 */
@Immutable
data class QuizStyleTokens(
    val style: UiStyle,
    val dark: Boolean,
    val pageBg: Color,
    val cardBg: Color,
    val onCard: Color,
    val secondaryText: Color,
    val tertiaryText: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val accentText: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val separator: Color,
    val fieldBg: Color,
    val switchOn: Color,
    val switchOff: Color,
    val switchThumb: Color,
    val switchWidth: Dp,
    val switchHeight: Dp,
    val switchPadding: Dp,
    val secondaryButtonBg: Color,
    val secondaryButtonText: Color,
    val segmentTrack: Color,
    val segmentSelectedBg: Color,
    val segmentSelectedText: Color,
    val segmentText: Color,
    val segmentRadius: Dp,
    val barBg: Color,
    val cardRadius: Dp,
    val buttonRadius: Dp,
    val fieldRadius: Dp,
    val pagePadding: Dp,
    val cardPadding: Dp,
    val sectionSpacing: Dp,
    val cardElevation: Dp,
    val buttonHeight: Dp,
)

val LocalQuizStyle = staticCompositionLocalOf<QuizStyleTokens> {
    error("QuizStyleTokens not provided; wrap content in QuizHelperTheme")
}

// ---------- MD3 固定备用方案（无动态取色时） ----------
private val Md3Light = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF0F766E),
    surfaceVariant = Color(0xFFF1F5F9),
)
private val Md3Dark = darkColorScheme(
    primary = Color(0xFF93C5FD),
    onPrimary = Color(0xFF1E3A8A),
    primaryContainer = Color(0xFF1D4ED8),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF5EEAD4),
)

// ---------- Apple 风格配色（HIG 语义色） ----------
private val AppleLight = lightColorScheme(
    primary = Color(0xFF007AFF),
    onPrimary = Color.White,
    primaryContainer = Color(0x1F007AFF),
    onPrimaryContainer = Color(0xFF0062CE),
    secondary = Color(0xFF5856D6),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE5F0FF),
    onSecondaryContainer = Color(0xFF0062CE),
    tertiary = Color(0xFF34C759),
    background = Color(0xFFF2F2F7),
    onBackground = Color(0xFF000000),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFF2F2F7),
    onSurfaceVariant = Color(0xBA3C3C43),
    outline = Color(0xFFC7C7CC),
    outlineVariant = Color(0xFFE5E5EA),
    error = Color(0xFFFF3B30),
    onError = Color.White,
    errorContainer = Color(0xFFFFE5E3),
    onErrorContainer = Color(0xFF8B0000),
)
private val AppleDark = darkColorScheme(
    primary = Color(0xFF0A84FF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0A2B4F),
    onPrimaryContainer = Color(0xFFA7D3FF),
    secondary = Color(0xFF5E5CE6),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF1F2A44),
    onSecondaryContainer = Color(0xFFA7D3FF),
    tertiary = Color(0xFF30D158),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF1C1C1E),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF1C1C1E),
    onSurfaceVariant = Color(0x99EBEBF5),
    outline = Color(0xFF48484A),
    outlineVariant = Color(0xFF38383A),
    error = Color(0xFFFF453A),
    onError = Color.White,
    errorContainer = Color(0xFF4A1210),
    onErrorContainer = Color(0xFFFFDAD6),
)

// ---------- Miuix 风格配色（compose-miuix-ui/miuix Colors.kt） ----------
private val MiuixLight = lightColorScheme(
    primary = Color(0xFF3482FF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEAF2FF),
    onPrimaryContainer = Color(0xFF3482FF),
    secondary = Color(0xFFE6E6E6),
    onSecondary = Color(0xFF303030),
    secondaryContainer = Color(0xFFF0F0F0),
    onSecondaryContainer = Color(0xFF303030),
    tertiary = Color(0xFF3482FF),
    background = Color(0xFFF7F7F7),
    onBackground = Color(0xFF000000),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFF0F0F0),
    onSurfaceVariant = Color(0x99000000),
    outline = Color(0xFFD9D9D9),
    outlineVariant = Color(0xFFE0E0E0),
    error = Color(0xFFE94634),
    onError = Color.White,
    errorContainer = Color(0xFFFDF6F4),
    onErrorContainer = Color(0xFF410002),
)
private val MiuixDark = darkColorScheme(
    primary = Color(0xFF277AF7),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1B3A66),
    onPrimaryContainer = Color(0xFFAECDFF),
    secondary = Color(0xFF505050),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF262626),
    onSecondaryContainer = Color(0xFFD9D9D9),
    tertiary = Color(0xFF277AF7),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF1C1C1C),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF1C1C1C),
    onSurfaceVariant = Color(0x99FFFFFF),
    outline = Color(0xFF3A3A3A),
    outlineVariant = Color(0xFF2E2E2E),
    error = Color(0xFFF12522),
    onError = Color.White,
    errorContainer = Color(0xFF2E0603),
    onErrorContainer = Color(0xFFFFDAD6),
)

@Composable
fun QuizHelperTheme(
    style: UiStyle = UiStyle.MD3,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme: ColorScheme = when (style) {
        UiStyle.MD3 -> when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            darkTheme -> Md3Dark
            else -> Md3Light
        }
        UiStyle.APPLE -> if (darkTheme) AppleDark else AppleLight
        UiStyle.MIUIX -> if (darkTheme) MiuixDark else MiuixLight
    }
    // 不做跨风格的颜色插值：白底黑字→蓝底白字这类互补配色插值会穿过发灰中间态，看起来像“闪一下”。
    // 切换风格时所有 token 在同一帧内整体替换，视觉上是干净利落的一次性切换。
    val tokens = remember(style, darkTheme, colorScheme) { buildTokens(style, darkTheme, colorScheme) }
    val typography = remember(style) { typographyFor(style) }
    MaterialTheme(colorScheme = colorScheme, typography = typography) {
        CompositionLocalProvider(LocalQuizStyle provides tokens, content = content)
    }
}

/** 悬浮窗（View 体系）按当前界面风格取色，与 Compose 侧共用同一套 token。 */
fun overlayTokens(context: Context, style: UiStyle): QuizStyleTokens {
    val dark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    val colorScheme: ColorScheme = when (style) {
        UiStyle.MD3 -> when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            dark -> Md3Dark
            else -> Md3Light
        }
        UiStyle.APPLE -> if (dark) AppleDark else AppleLight
        UiStyle.MIUIX -> if (dark) MiuixDark else MiuixLight
    }
    return buildTokens(style, dark, colorScheme)
}

private fun buildTokens(style: UiStyle, dark: Boolean, scheme: ColorScheme): QuizStyleTokens = when (style) {
    UiStyle.APPLE -> QuizStyleTokens(
        style = style,
        dark = dark,
        pageBg = if (dark) Color(0xFF000000) else Color(0xFFF2F2F7),
        cardBg = if (dark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF),
        onCard = if (dark) Color(0xFFFFFFFF) else Color(0xFF000000),
        secondaryText = if (dark) Color(0x99EBEBF5) else Color(0xBA3C3C43),
        tertiaryText = if (dark) Color(0x4DEBEBF5) else Color(0x4D3C3C43),
        accent = if (dark) Color(0xFF0A84FF) else Color(0xFF007AFF),
        onAccent = Color.White,
        accentSoft = if (dark) Color(0x260A84FF) else Color(0x1F007AFF),
        accentText = if (dark) Color(0xFF3F9EFF) else Color(0xFF0062CE),
        success = if (dark) Color(0xFF30D158) else Color(0xFF34C759),
        warning = if (dark) Color(0xFFFF9F0A) else Color(0xFFFF9500),
        danger = if (dark) Color(0xFFFF453A) else Color(0xFFFF3B30),
        separator = if (dark) Color(0x99545458) else Color(0x493C3C43),
        fieldBg = if (dark) Color(0x3D787880) else Color(0x1F787880),
        switchOn = if (dark) Color(0xFF30D158) else Color(0xFF34C759),
        switchOff = if (dark) Color(0xFF39393D) else Color(0xFFE9E9EB),
        switchThumb = Color.White,
        switchWidth = 51.dp,
        switchHeight = 31.dp,
        switchPadding = 2.dp,
        secondaryButtonBg = if (dark) Color(0x260A84FF) else Color(0x1F007AFF),
        secondaryButtonText = if (dark) Color(0xFF3F9EFF) else Color(0xFF0062CE),
        segmentTrack = if (dark) Color(0x3D767680) else Color(0x1F767680),
        segmentSelectedBg = if (dark) Color(0xFF636366) else Color(0xFFFFFFFF),
        segmentSelectedText = if (dark) Color(0xFFFFFFFF) else Color(0xFF000000),
        segmentText = if (dark) Color(0xFFFFFFFF) else Color(0xFF000000),
        segmentRadius = 9.dp,
        barBg = if (dark) Color(0xFF1C1C1E) else Color(0xFFF9F9F9),
        cardRadius = 14.dp,
        buttonRadius = 12.dp,
        fieldRadius = 10.dp,
        pagePadding = 16.dp,
        cardPadding = 16.dp,
        sectionSpacing = 20.dp,
        cardElevation = 0.dp,
        buttonHeight = 50.dp,
    )
    UiStyle.MIUIX -> QuizStyleTokens(
        style = style,
        dark = dark,
        pageBg = if (dark) Color(0xFF000000) else Color(0xFFF7F7F7),
        cardBg = if (dark) Color(0xFF1C1C1C) else Color(0xFFFFFFFF),
        onCard = if (dark) Color(0xFFFFFFFF) else Color(0xFF000000),
        secondaryText = if (dark) Color(0x99FFFFFF) else Color(0x99000000),
        tertiaryText = if (dark) Color(0x66FFFFFF) else Color(0x66000000),
        accent = if (dark) Color(0xFF277AF7) else Color(0xFF3482FF),
        onAccent = Color.White,
        accentSoft = if (dark) Color(0xFF1B3A66) else Color(0xFFEAF2FF),
        accentText = if (dark) Color(0xFF7FB4FF) else Color(0xFF3482FF),
        success = if (dark) Color(0xFF2ED47A) else Color(0xFF16A34A),
        warning = if (dark) Color(0xFFFFB020) else Color(0xFFF59E0B),
        danger = if (dark) Color(0xFFF12522) else Color(0xFFE94634),
        separator = if (dark) Color(0xFF2E2E2E) else Color(0xFFE0E0E0),
        fieldBg = if (dark) Color(0xFF262626) else Color(0xFFF0F0F0),
        switchOn = if (dark) Color(0xFF277AF7) else Color(0xFF3482FF),
        switchOff = if (dark) Color(0xFF3F3F3F) else Color(0xFFE0E0E0),
        switchThumb = Color.White,
        switchWidth = 46.dp,
        switchHeight = 26.dp,
        switchPadding = 3.dp,
        secondaryButtonBg = if (dark) Color(0xFF262626) else Color(0xFFF0F0F0),
        secondaryButtonText = if (dark) Color(0xFFFFFFFF) else Color(0xCC000000),
        segmentTrack = if (dark) Color(0xFF262626) else Color(0xFFF0F0F0),
        segmentSelectedBg = if (dark) Color(0xFF277AF7) else Color(0xFF3482FF),
        segmentSelectedText = Color.White,
        segmentText = if (dark) Color(0x99FFFFFF) else Color(0x99000000),
        segmentRadius = 14.dp,
        barBg = if (dark) Color(0xFF1C1C1C) else Color(0xFFFFFFFF),
        cardRadius = 20.dp,
        buttonRadius = 16.dp,
        fieldRadius = 16.dp,
        pagePadding = 16.dp,
        cardPadding = 16.dp,
        sectionSpacing = 14.dp,
        cardElevation = 1.dp,
        buttonHeight = 50.dp,
    )
    UiStyle.MD3 -> QuizStyleTokens(
        style = style,
        dark = dark,
        pageBg = scheme.background,
        cardBg = scheme.surfaceContainerLow,
        onCard = scheme.onSurface,
        secondaryText = scheme.onSurfaceVariant,
        tertiaryText = scheme.onSurfaceVariant.copy(alpha = 0.7f),
        accent = scheme.primary,
        onAccent = scheme.onPrimary,
        accentSoft = scheme.secondaryContainer,
        accentText = scheme.primary,
        success = if (dark) Color(0xFF4ADE80) else Color(0xFF16A34A),
        warning = if (dark) Color(0xFFFBBF24) else Color(0xFFD97706),
        danger = scheme.error,
        separator = scheme.outlineVariant,
        fieldBg = scheme.surfaceVariant,
        switchOn = scheme.primary,
        switchOff = scheme.surfaceVariant,
        switchThumb = scheme.outline,
        switchWidth = 52.dp,
        switchHeight = 32.dp,
        switchPadding = 2.dp,
        secondaryButtonBg = scheme.surfaceVariant,
        secondaryButtonText = scheme.onSurfaceVariant,
        segmentTrack = scheme.surfaceVariant,
        segmentSelectedBg = scheme.primary,
        segmentSelectedText = scheme.onPrimary,
        segmentText = scheme.onSurfaceVariant,
        segmentRadius = 22.dp,
        barBg = scheme.surface,
        cardRadius = 12.dp,
        buttonRadius = 20.dp,
        fieldRadius = 4.dp,
        pagePadding = 20.dp,
        cardPadding = 16.dp,
        sectionSpacing = 16.dp,
        cardElevation = 0.dp,
        buttonHeight = 40.dp,
    )
}

private fun typographyFor(style: UiStyle): Typography = when (style) {
    UiStyle.APPLE -> Typography(
        headlineMedium = TextStyle(fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
        headlineSmall = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
        titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
        titleSmall = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 22.sp),
        bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
        labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
        labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
        labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium),
    )
    UiStyle.MIUIX -> Typography(
        headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold),
        headlineSmall = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
        titleSmall = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium),
        bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
        bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
        labelLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
        labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
        labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium),
    )
    UiStyle.MD3 -> Typography()
}
