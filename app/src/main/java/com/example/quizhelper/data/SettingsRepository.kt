package com.example.quizhelper.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.quizSettingsStore: DataStore<Preferences> by preferencesDataStore(name = "quiz_helper_settings")

class SettingsRepository(context: Context) {
    private val store = context.applicationContext.quizSettingsStore
    private val defaults = AppSettings()

    val settings: Flow<AppSettings> = store.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { prefs ->
            AppSettings(
                baseUrl = prefs[Keys.BASE_URL] ?: defaults.baseUrl,
                apiKey = prefs[Keys.API_KEY] ?: defaults.apiKey,
                textModel = prefs[Keys.TEXT_MODEL] ?: defaults.textModel,
                visionModel = prefs[Keys.VISION_MODEL] ?: defaults.visionModel,
                supportsVision = prefs[Keys.SUPPORTS_VISION] ?: defaults.supportsVision,
                confidenceThreshold = prefs[Keys.CONFIDENCE] ?: defaults.confidenceThreshold,
                // 兼容旧版三档取值（1200 / 800 / 300），升级后映射到新版三档（1000 / 500 / 150）
                stepDelayMs = (prefs[Keys.STEP_DELAY] ?: defaults.stepDelayMs).let { raw ->
                    when (raw) {
                        1200 -> 1000
                        800 -> 500
                        300 -> 150
                        else -> raw
                    }
                },
                disableThinking = prefs[Keys.DISABLE_THINKING] ?: defaults.disableThinking,
                submitAnswers = prefs[Keys.SUBMIT_ANSWERS] ?: defaults.submitAnswers,
                screenshotFallback = prefs[Keys.SCREENSHOT_FALLBACK] ?: defaults.screenshotFallback,
                debugLogging = prefs[Keys.DEBUG_LOGGING] ?: defaults.debugLogging,
                uiStyle = UiStyle.fromKey(prefs[Keys.UI_STYLE]),
            )
        }

    suspend fun save(input: AppSettings) {
        val value = input.sanitized()
        store.edit { prefs ->
            prefs[Keys.BASE_URL] = value.baseUrl
            prefs[Keys.API_KEY] = value.apiKey
            prefs[Keys.TEXT_MODEL] = value.textModel
            prefs[Keys.VISION_MODEL] = value.visionModel
            prefs[Keys.SUPPORTS_VISION] = value.supportsVision
            prefs[Keys.CONFIDENCE] = value.confidenceThreshold
            prefs[Keys.STEP_DELAY] = value.stepDelayMs
            prefs[Keys.DISABLE_THINKING] = value.disableThinking
            prefs[Keys.SUBMIT_ANSWERS] = value.submitAnswers
            prefs[Keys.SCREENSHOT_FALLBACK] = value.screenshotFallback
            prefs[Keys.DEBUG_LOGGING] = value.debugLogging
            prefs[Keys.UI_STYLE] = value.uiStyle.name
        }
    }

    suspend fun resetToDefault() {
        save(AppSettings())
    }

    private object Keys {
        val BASE_URL = stringPreferencesKey("base_url")
        val API_KEY = stringPreferencesKey("api_key")
        val TEXT_MODEL = stringPreferencesKey("text_model")
        val VISION_MODEL = stringPreferencesKey("vision_model")
        val SUPPORTS_VISION = booleanPreferencesKey("supports_vision")
        val CONFIDENCE = floatPreferencesKey("confidence_threshold")
        val STEP_DELAY = intPreferencesKey("step_delay_ms")
        val DISABLE_THINKING = booleanPreferencesKey("disable_thinking")
        val SUBMIT_ANSWERS = booleanPreferencesKey("submit_answers")
        val SCREENSHOT_FALLBACK = booleanPreferencesKey("screenshot_fallback")
        val DEBUG_LOGGING = booleanPreferencesKey("debug_logging")
        val UI_STYLE = stringPreferencesKey("ui_style")
    }
}
