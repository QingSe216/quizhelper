package com.example.quizhelper

import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.quizhelper.data.AppSettings
import com.example.quizhelper.data.SettingsRepository
import com.example.quizhelper.data.UiStyle
import com.example.quizhelper.ui.DebugScreen
import com.example.quizhelper.ui.HomeScreen
import com.example.quizhelper.ui.OnboardingScreen
import com.example.quizhelper.ui.SettingsScreen
import com.example.quizhelper.ui.components.AppBottomBar
import com.example.quizhelper.ui.components.BottomNavItem
import com.example.quizhelper.ui.components.NavGlyphType
import com.example.quizhelper.ui.components.QuizStyleDialog
import com.example.quizhelper.ui.theme.LocalQuizStyle
import com.example.quizhelper.ui.theme.QuizHelperTheme
import com.example.quizhelper.ui.theme.overlayTokens
import com.example.quizhelper.update.Announcement
import com.example.quizhelper.update.AnnouncementFetcher
import com.example.quizhelper.update.UpdateChecker
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private enum class AppTab(val label: String, val glyph: NavGlyphType) {
    HOME("首页", NavGlyphType.HOME),
    SETUP("权限引导", NavGlyphType.SHIELD),
    SETTINGS("设置", NavGlyphType.SETTINGS),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val repository = remember { SettingsRepository(applicationContext) }
            // 等 DataStore 首次发射后再渲染，避免冷启动先用默认 MD3 主题闪一下。
            val settingsState = repository.settings.collectAsStateWithLifecycle(initialValue = null as AppSettings?)
            val settings = settingsState.value
            if (settings == null) {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (androidx.compose.foundation.isSystemInDarkTheme()) androidx.compose.ui.graphics.Color.Black else androidx.compose.ui.graphics.Color.White),
                )
            } else {
                // 风格切换时先用本地状态立即换肤（不等 DataStore 异步写入），再由 flow 校准。
                var effectiveStyle by remember { mutableStateOf(settings.uiStyle) }
                LaunchedEffect(settings.uiStyle) { effectiveStyle = settings.uiStyle }
                // tab / showDebug 提升到交叉淡入淡出之外，换肤重建页面时不丢当前页。
                var tab by rememberSaveable { mutableStateOf(AppTab.HOME) }
                var showDebug by rememberSaveable { mutableStateOf(false) }
                // 新旧风格整页交叉淡入淡出：不做颜色插值（避免白↔蓝穿过发灰中间态），
                // 旧页面淡出的同时新页面淡入，消除单帧硬切的“闪一下”。
                val backdrop = overlayTokens(applicationContext, effectiveStyle).pageBg
                // ---------- 应用内公告（提升到风格切换之外，避免换肤时重复拉取） ----------
                val announcementPrefs = remember {
                    applicationContext.getSharedPreferences("quiz_helper_announcement", Context.MODE_PRIVATE)
                }
                var announcement by remember { mutableStateOf<Announcement?>(null) }
                var announcementError by remember { mutableStateOf<String?>(null) }
                var announcementLoading by remember { mutableStateOf(false) }
                val announcementScope = rememberCoroutineScope()
                // 启动时拉取公告：只有出现尚未看过的公告 id 才自动弹出。
                LaunchedEffect(Unit) {
                    val fetched = AnnouncementFetcher.fetch() ?: return@LaunchedEffect
                    if (announcementPrefs.getString("seen_id", null) != fetched.id) {
                        announcement = fetched
                    }
                }
                val dismissAnnouncement: () -> Unit = {
                    announcement?.let { a ->
                        announcementPrefs.edit().putString("seen_id", a.id).apply()
                    }
                    announcement = null
                }
                val openAnnouncement: () -> Unit = {
                    if (!announcementLoading) {
                        announcementLoading = true
                        announcementScope.launch {
                            val fetched = AnnouncementFetcher.fetch()
                            announcementLoading = false
                            if (fetched == null) {
                                announcementError = "暂时无法获取公告，请检查网络后重试。"
                            } else {
                                announcement = fetched
                            }
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxSize().background(backdrop)) {
                    AnimatedContent(
                        targetState = effectiveStyle,
                        transitionSpec = {
                            fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing)) togetherWith
                                fadeOut(tween(durationMillis = 220, easing = FastOutSlowInEasing))
                        },
                        label = "styleCrossfade",
                    ) { styleForPage ->
                        QuizHelperTheme(style = styleForPage) {
                            QuizHelperApp(
                                repository = repository,
                                settings = settings,
                                selectedTab = tab,
                                onSelectTab = { tab = it },
                                showDebug = showDebug,
                                onShowDebugChange = { showDebug = it },
                                onStyleSelected = { effectiveStyle = it },
                                announcement = announcement,
                                announcementError = announcementError,
                                announcementLoading = announcementLoading,
                                onDismissAnnouncement = dismissAnnouncement,
                                onClearAnnouncementError = { announcementError = null },
                                onOpenAnnouncement = openAnnouncement,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun QuizHelperApp(
    repository: SettingsRepository,
    settings: AppSettings,
    selectedTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
    showDebug: Boolean,
    onShowDebugChange: (Boolean) -> Unit,
    onStyleSelected: (UiStyle) -> Unit,
    announcement: Announcement?,
    announcementError: String?,
    announcementLoading: Boolean,
    onDismissAnnouncement: () -> Unit,
    onClearAnnouncementError: () -> Unit,
    onOpenAnnouncement: () -> Unit,
) {
    val context = LocalContext.current
    val style = LocalQuizStyle.current
    val scope = rememberCoroutineScope()
    val tab = selectedTab

    val saveSettings: (AppSettings) -> Unit = { updated ->
        scope.launch {
            repository.save(updated)
            Toast.makeText(context, "设置已保存", Toast.LENGTH_SHORT).show()
        }
    }
    val resetSettings: () -> Unit = {
        scope.launch {
            repository.resetToDefault()
            Toast.makeText(context, "已恢复默认设置", Toast.LENGTH_SHORT).show()
        }
    }
    val saveSpeed: (Int) -> Unit = { delayMs ->
        scope.launch {
            val current = repository.settings.first()
            repository.save(current.copy(stepDelayMs = delayMs))
        }
    }
    val saveDisableThinking: (Boolean) -> Unit = { enabled ->
        scope.launch {
            val current = repository.settings.first()
            repository.save(current.copy(disableThinking = enabled))
        }
    }
    val changeStyle: (UiStyle) -> Unit = { styleChoice ->
        onStyleSelected(styleChoice)
        scope.launch {
            val current = repository.settings.first()
            repository.save(current.copy(uiStyle = styleChoice))
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (showDebug) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = style.pageBg,
            ) { innerPadding ->
                DebugScreen(
                    modifier = Modifier.padding(innerPadding),
                    onBack = { onShowDebugChange(false) },
                )
            }
        } else {
            Scaffold(
                modifier = Modifier.fillMaxSize().semantics { testTagsAsResourceId = true },
                containerColor = style.pageBg,
                bottomBar = {
                    AppBottomBar(
                        items = AppTab.entries.map { BottomNavItem(value = it, label = it.label, glyph = it.glyph) },
                        selected = tab,
                        onSelect = onSelectTab,
                    )
                },
            ) { innerPadding ->
                when (tab) {
                    AppTab.HOME -> HomeScreen(
                        settings = settings,
                        modifier = Modifier.padding(innerPadding),
                        onSpeedChange = saveSpeed,
                        onDisableThinkingChange = saveDisableThinking,
                    )
                    AppTab.SETUP -> OnboardingScreen(
                        settings = settings,
                        modifier = Modifier.padding(innerPadding),
                        onOpenSettings = { onSelectTab(AppTab.SETTINGS) },
                    )
                    AppTab.SETTINGS -> SettingsScreen(
                        settings = settings,
                        modifier = Modifier.padding(innerPadding),
                        onSave = saveSettings,
                        onReset = resetSettings,
                        onOpenDebug = { onShowDebugChange(true) },
                        onStyleChange = changeStyle,
                        onOpenAnnouncement = onOpenAnnouncement,
                        announcementLoading = announcementLoading,
                    )
                }
            }
        }

        // ---------- 公告弹窗 ----------
        announcement?.let { a ->
            QuizStyleDialog(
                title = a.title,
                subtitle = a.date.takeIf { it.isNotBlank() },
                confirmText = "知道了",
                onConfirm = onDismissAnnouncement,
                onDismissRequest = onDismissAnnouncement,
                actionText = a.linkUrl?.let { a.linkText ?: "查看详情" },
                onAction = a.linkUrl?.let { url ->
                    {
                        UpdateChecker.openUrl(context, url)
                        onDismissAnnouncement()
                    }
                },
            ) {
                Text(
                    text = AnnouncementFetcher.readableBody(a.body).ifBlank { "暂无公告内容" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = style.secondaryText,
                )
            }
        }

        // ---------- 获取公告失败提示 ----------
        announcementError?.let { message ->
            QuizStyleDialog(
                title = "公告",
                confirmText = "知道了",
                onConfirm = onClearAnnouncementError,
                onDismissRequest = onClearAnnouncementError,
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = style.secondaryText,
                )
            }
        }
    }
}
