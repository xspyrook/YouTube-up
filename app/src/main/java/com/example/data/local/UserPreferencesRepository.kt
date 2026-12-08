package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AudioSourcePreference
import com.example.domain.model.DataUsageStats
import com.example.domain.model.OverlayDockMode
import com.example.domain.model.OverlaySettings
import com.example.domain.model.SupportedLanguage
import com.example.domain.model.TranslationMode
import com.example.domain.model.TranslationQuality
import com.example.domain.model.TranslationSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.halaDataStore: DataStore<Preferences> by preferencesDataStore(name = "hala_preferences")

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val OVERLAY_X = intPreferencesKey("overlay_x")
        val OVERLAY_Y = intPreferencesKey("overlay_y")
        val OVERLAY_WIDTH_DP = intPreferencesKey("overlay_width_dp")
        val OVERLAY_HEIGHT_DP = intPreferencesKey("overlay_height_dp")
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        val OVERLAY_FONT_SIZE = floatPreferencesKey("overlay_font_size")
        val SHOW_ORIGINAL_TEXT = booleanPreferencesKey("show_original_text")
        val OVERLAY_DOCK_MODE = stringPreferencesKey("overlay_dock_mode")
        val OVERLAY_MINIMIZED = booleanPreferencesKey("overlay_minimized")
        val OVERLAY_HIDDEN = booleanPreferencesKey("overlay_hidden")

        val SOURCE_LANG = stringPreferencesKey("source_lang")
        val TARGET_LANG = stringPreferencesKey("target_lang")
        val TRANSLATION_MODE = stringPreferencesKey("translation_mode")
        val TRANSLATION_QUALITY = stringPreferencesKey("translation_quality")
        val AUDIO_SOURCE = stringPreferencesKey("audio_source")
        val DATA_SAVER = booleanPreferencesKey("data_saver")
        val PRESERVE_CONTEXT = booleanPreferencesKey("preserve_context")
        val CORRECT_SPEECH_ERRORS = booleanPreferencesKey("correct_speech_errors")
        val OCR_INTERVAL_MS = longPreferencesKey("ocr_interval_ms")
        val MAX_CONTEXT_LINES = intPreferencesKey("max_context_lines")
        val AI_VISION_FALLBACK = booleanPreferencesKey("ai_vision_fallback")

        val BYTES_SENT = longPreferencesKey("bytes_sent")
        val TOTAL_TRANSLATIONS = intPreferencesKey("total_translations")
        val CACHE_HITS = intPreferencesKey("cache_hits")
    }

    val overlaySettings: Flow<OverlaySettings> = context.halaDataStore.data.map { prefs ->
        OverlaySettings(
            x = prefs[Keys.OVERLAY_X] ?: 24,
            y = prefs[Keys.OVERLAY_Y] ?: 180,
            widthDp = prefs[Keys.OVERLAY_WIDTH_DP] ?: 340,
            heightDp = prefs[Keys.OVERLAY_HEIGHT_DP] ?: 138,
            opacity = prefs[Keys.OVERLAY_OPACITY] ?: 0.88f,
            fontSizeSp = prefs[Keys.OVERLAY_FONT_SIZE] ?: 18f,
            showOriginalText = prefs[Keys.SHOW_ORIGINAL_TEXT] ?: true,
            dockMode = prefs[Keys.OVERLAY_DOCK_MODE]?.let { runCatching { OverlayDockMode.valueOf(it) }.getOrNull() }
                ?: OverlayDockMode.BOTTOM,
            isMinimized = prefs[Keys.OVERLAY_MINIMIZED] ?: false,
            isHidden = prefs[Keys.OVERLAY_HIDDEN] ?: false
        )
    }

    val translationSettings: Flow<TranslationSettings> = context.halaDataStore.data.map { prefs ->
        TranslationSettings(
            sourceLanguage = prefs[Keys.SOURCE_LANG]?.let { SupportedLanguage.fromCode(it) }
                ?: SupportedLanguage.AUTO,
            targetLanguage = prefs[Keys.TARGET_LANG]?.let {
                val lang = SupportedLanguage.fromCode(it)
                if (lang == SupportedLanguage.AUTO) SupportedLanguage.ARABIC else lang
            } ?: SupportedLanguage.ARABIC,
            mode = prefs[Keys.TRANSLATION_MODE]?.let { runCatching { TranslationMode.valueOf(it) }.getOrNull() }
                ?: TranslationMode.AUTO_SMART,
            quality = prefs[Keys.TRANSLATION_QUALITY]?.let { runCatching { TranslationQuality.valueOf(it) }.getOrNull() }
                ?: TranslationQuality.BALANCED,
            audioSource = prefs[Keys.AUDIO_SOURCE]?.let { runCatching { AudioSourcePreference.valueOf(it) }.getOrNull() }
                ?: AudioSourcePreference.AUTO,
            dataSaverEnabled = prefs[Keys.DATA_SAVER] ?: false,
            preserveContext = prefs[Keys.PRESERVE_CONTEXT] ?: true,
            correctSpeechErrors = prefs[Keys.CORRECT_SPEECH_ERRORS] ?: true,
            ocrIntervalMs = prefs[Keys.OCR_INTERVAL_MS] ?: 1300L,
            maxContextLines = prefs[Keys.MAX_CONTEXT_LINES] ?: 4,
            aiVisionFallbackEnabled = prefs[Keys.AI_VISION_FALLBACK] ?: false
        )
    }

    val dataUsageStats: Flow<DataUsageStats> = context.halaDataStore.data.map { prefs ->
        DataUsageStats(
            estimatedBytesSent = prefs[Keys.BYTES_SENT] ?: 0L,
            totalTranslations = prefs[Keys.TOTAL_TRANSLATIONS] ?: 0,
            cacheHits = prefs[Keys.CACHE_HITS] ?: 0
        )
    }

    suspend fun updateOverlayPosition(x: Int, y: Int, dockMode: OverlayDockMode? = null) {
        context.halaDataStore.edit { prefs ->
            prefs[Keys.OVERLAY_X] = x
            prefs[Keys.OVERLAY_Y] = y
            if (dockMode != null) {
                prefs[Keys.OVERLAY_DOCK_MODE] = dockMode.name
            }
        }
    }

    suspend fun updateOverlaySize(widthDp: Int, heightDp: Int) {
        context.halaDataStore.edit { prefs ->
            prefs[Keys.OVERLAY_WIDTH_DP] = widthDp.coerceIn(220, 560)
            prefs[Keys.OVERLAY_HEIGHT_DP] = heightDp.coerceIn(96, 360)
        }
    }

    suspend fun updateOverlayOpacity(opacity: Float) {
        context.halaDataStore.edit { prefs ->
            prefs[Keys.OVERLAY_OPACITY] = opacity.coerceIn(0.35f, 0.98f)
        }
    }

    suspend fun updateOverlayFontSize(fontSizeSp: Float) {
        context.halaDataStore.edit { prefs ->
            prefs[Keys.OVERLAY_FONT_SIZE] = fontSizeSp.coerceIn(13f, 30f)
        }
    }

    suspend fun setShowOriginalText(show: Boolean) {
        context.halaDataStore.edit { prefs -> prefs[Keys.SHOW_ORIGINAL_TEXT] = show }
    }

    suspend fun setDockMode(dockMode: OverlayDockMode) {
        context.halaDataStore.edit { prefs -> prefs[Keys.OVERLAY_DOCK_MODE] = dockMode.name }
    }

    suspend fun setMinimized(minimized: Boolean) {
        context.halaDataStore.edit { prefs -> prefs[Keys.OVERLAY_MINIMIZED] = minimized }
    }

    suspend fun setHidden(hidden: Boolean) {
        context.halaDataStore.edit { prefs -> prefs[Keys.OVERLAY_HIDDEN] = hidden }
    }

    suspend fun setSourceLanguage(language: SupportedLanguage) {
        context.halaDataStore.edit { prefs -> prefs[Keys.SOURCE_LANG] = language.code }
    }

    suspend fun setTargetLanguage(language: SupportedLanguage) {
        context.halaDataStore.edit { prefs -> prefs[Keys.TARGET_LANG] = language.code }
    }

    suspend fun setMode(mode: TranslationMode) {
        context.halaDataStore.edit { prefs -> prefs[Keys.TRANSLATION_MODE] = mode.name }
    }

    suspend fun setQuality(quality: TranslationQuality) {
        context.halaDataStore.edit { prefs -> prefs[Keys.TRANSLATION_QUALITY] = quality.name }
    }

    suspend fun setAudioSource(source: AudioSourcePreference) {
        context.halaDataStore.edit { prefs -> prefs[Keys.AUDIO_SOURCE] = source.name }
    }

    suspend fun setDataSaverEnabled(enabled: Boolean) {
        context.halaDataStore.edit { prefs ->
            prefs[Keys.DATA_SAVER] = enabled
            if (enabled) {
                prefs[Keys.OCR_INTERVAL_MS] = 2200L
            } else {
                prefs[Keys.OCR_INTERVAL_MS] = 1300L
            }
        }
    }

    suspend fun setPreserveContext(enabled: Boolean) {
        context.halaDataStore.edit { prefs -> prefs[Keys.PRESERVE_CONTEXT] = enabled }
    }

    suspend fun setCorrectSpeechErrors(enabled: Boolean) {
        context.halaDataStore.edit { prefs -> prefs[Keys.CORRECT_SPEECH_ERRORS] = enabled }
    }

    suspend fun setOcrIntervalMs(intervalMs: Long) {
        context.halaDataStore.edit { prefs -> prefs[Keys.OCR_INTERVAL_MS] = intervalMs.coerceIn(700L, 4000L) }
    }

    suspend fun setAiVisionFallback(enabled: Boolean) {
        context.halaDataStore.edit { prefs -> prefs[Keys.AI_VISION_FALLBACK] = enabled }
    }

    suspend fun recordNetworkTranslation(bytesEstimated: Int) {
        context.halaDataStore.edit { prefs ->
            prefs[Keys.BYTES_SENT] = (prefs[Keys.BYTES_SENT] ?: 0L) + bytesEstimated
            prefs[Keys.TOTAL_TRANSLATIONS] = (prefs[Keys.TOTAL_TRANSLATIONS] ?: 0) + 1
        }
    }

    suspend fun recordCacheHit() {
        context.halaDataStore.edit { prefs ->
            prefs[Keys.CACHE_HITS] = (prefs[Keys.CACHE_HITS] ?: 0) + 1
            prefs[Keys.TOTAL_TRANSLATIONS] = (prefs[Keys.TOTAL_TRANSLATIONS] ?: 0) + 1
        }
    }

    suspend fun resetDataStats() {
        context.halaDataStore.edit { prefs ->
            prefs[Keys.BYTES_SENT] = 0L
            prefs[Keys.TOTAL_TRANSLATIONS] = 0
            prefs[Keys.CACHE_HITS] = 0
        }
    }
}
