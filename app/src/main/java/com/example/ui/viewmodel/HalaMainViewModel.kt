package com.example.ui.viewmodel

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.HalaAppContainer
import com.example.capture.accessibility.HalaCaptionAccessibilityService
import com.example.data.local.TranslationRecordEntity
import com.example.domain.model.AiConnectionStatus
import com.example.domain.model.AudioSourcePreference
import com.example.domain.model.DataUsageStats
import com.example.domain.model.OverlayDockMode
import com.example.domain.model.OverlayLiveState
import com.example.domain.model.OverlaySettings
import com.example.domain.model.SupportedLanguage
import com.example.domain.model.TranslationMode
import com.example.domain.model.TranslationQuality
import com.example.domain.model.TranslationSettings
import com.example.domain.model.TranslationStreamUpdate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface SandboxTranslationState {
    data object Idle : SandboxTranslationState
    data object Loading : SandboxTranslationState
    data class Streaming(val partialArabic: String, val detectedLang: String) : SandboxTranslationState
    data class Success(val original: String, val translated: String, val detectedLang: String, val fromCache: Boolean) : SandboxTranslationState
    data class Error(val message: String) : SandboxTranslationState
}

data class PermissionSnapshot(
    val overlayGranted: Boolean = false,
    val micGranted: Boolean = false,
    val notificationGranted: Boolean = true,
    val accessibilityEnabled: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class HalaMainViewModel(application: Application) : AndroidViewModel(application) {

    private val container = HalaAppContainer.get(application)
    private val repository = container.repository
    private val prefs = container.preferences
    private val engine = container.translationEngine

    val liveState: StateFlow<OverlayLiveState> = container.stateHolder.liveState

    val overlaySettings: StateFlow<OverlaySettings> = prefs.overlaySettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), OverlaySettings())

    val translationSettings: StateFlow<TranslationSettings> = prefs.translationSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TranslationSettings())

    val dataUsageStats: StateFlow<DataUsageStats> = prefs.dataUsageStats
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DataUsageStats())

    val cacheCount: StateFlow<Int> = repository.observeCacheCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _historyQuery = MutableStateFlow("")
    val historyQuery: StateFlow<String> = _historyQuery.asStateFlow()

    val historyRecords: StateFlow<List<TranslationRecordEntity>> = _historyQuery
        .flatMapLatest { query -> repository.observeHistory(query) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _permissions = MutableStateFlow(PermissionSnapshot())
    val permissions: StateFlow<PermissionSnapshot> = _permissions.asStateFlow()

    private val _sandboxState = MutableStateFlow<SandboxTranslationState>(SandboxTranslationState.Idle)
    val sandboxState: StateFlow<SandboxTranslationState> = _sandboxState.asStateFlow()

    init {
        refreshPermissions(application)
        checkAiConnection()
    }

    fun refreshPermissions(context: Context = getApplication()) {
        val overlay = Settings.canDrawOverlays(context)
        val mic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val notif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val accessibility = HalaCaptionAccessibilityService.isAccessibilityEnabled(context)

        _permissions.value = PermissionSnapshot(
            overlayGranted = overlay,
            micGranted = mic,
            notificationGranted = notif,
            accessibilityEnabled = accessibility
        )
        container.stateHolder.setPermissions(
            overlay = overlay,
            accessibility = accessibility,
            mic = mic,
            mediaProjection = liveState.value.hasMediaProjection
        )
    }

    fun checkAiConnection() {
        viewModelScope.launch {
            try {
                engine.checkAiConnectivity()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // StateHolder already captures error status
            }
        }
    }

    fun translateSampleText(input: String) {
        val trimmed = input.trim()
        if (trimmed.isBlank()) {
            _sandboxState.value = SandboxTranslationState.Error("أدخل نصاً أولاً لتجربة الترجمة.")
            return
        }
        viewModelScope.launch {
            _sandboxState.value = SandboxTranslationState.Loading
            try {
                engine.translateLiveText(
                    rawText = trimmed,
                    mode = translationSettings.value.mode,
                    sourceApp = "Hala Sandbox",
                    forceRetranslate = false
                ).collect { update ->
                    when (update) {
                        is TranslationStreamUpdate.Streaming -> {
                            _sandboxState.value = SandboxTranslationState.Streaming(
                                partialArabic = update.partialTranslation,
                                detectedLang = update.detectedLanguageCode
                            )
                        }
                        is TranslationStreamUpdate.Completed -> {
                            val r = update.result
                            _sandboxState.value = SandboxTranslationState.Success(
                                original = r.correctedSourceText,
                                translated = r.translatedText,
                                detectedLang = r.detectedLanguageCode,
                                fromCache = r.isFromCache
                            )
                        }
                        is TranslationStreamUpdate.Error -> {
                            _sandboxState.value = SandboxTranslationState.Error(update.message)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _sandboxState.value = SandboxTranslationState.Error(
                    e.localizedMessage ?: "تعذرت الترجمة."
                )
            }
        }
    }

    fun setSourceLanguage(lang: SupportedLanguage) {
        viewModelScope.launch { prefs.setSourceLanguage(lang) }
    }

    fun setTargetLanguage(lang: SupportedLanguage) {
        viewModelScope.launch { prefs.setTargetLanguage(lang) }
    }

    fun setMode(mode: TranslationMode) {
        viewModelScope.launch { prefs.setMode(mode) }
    }

    fun setQuality(quality: TranslationQuality) {
        viewModelScope.launch { prefs.setQuality(quality) }
    }

    fun setAudioSource(source: AudioSourcePreference) {
        viewModelScope.launch { prefs.setAudioSource(source) }
    }

    fun setDataSaver(enabled: Boolean) {
        viewModelScope.launch { prefs.setDataSaverEnabled(enabled) }
    }

    fun setPreserveContext(enabled: Boolean) {
        viewModelScope.launch { prefs.setPreserveContext(enabled) }
    }

    fun setCorrectSpeechErrors(enabled: Boolean) {
        viewModelScope.launch { prefs.setCorrectSpeechErrors(enabled) }
    }

    fun setOcrIntervalMs(ms: Long) {
        viewModelScope.launch { prefs.setOcrIntervalMs(ms) }
    }

    fun setAiVisionFallback(enabled: Boolean) {
        viewModelScope.launch { prefs.setAiVisionFallback(enabled) }
    }

    fun setOverlayOpacity(opacity: Float) {
        viewModelScope.launch { prefs.updateOverlayOpacity(opacity) }
    }

    fun setOverlayFontSize(sizeSp: Float) {
        viewModelScope.launch { prefs.updateOverlayFontSize(sizeSp) }
    }

    fun setOverlaySize(widthDp: Int, heightDp: Int) {
        viewModelScope.launch { prefs.updateOverlaySize(widthDp, heightDp) }
    }

    fun setOverlayDockMode(dockMode: OverlayDockMode) {
        viewModelScope.launch { prefs.setDockMode(dockMode) }
    }

    fun setShowOriginalText(show: Boolean) {
        viewModelScope.launch { prefs.setShowOriginalText(show) }
    }

    fun setOverlayHidden(hidden: Boolean) {
        viewModelScope.launch { prefs.setHidden(hidden) }
    }

    fun setOverlayMinimized(minimized: Boolean) {
        viewModelScope.launch { prefs.setMinimized(minimized) }
    }

    fun setHistoryQuery(query: String) {
        _historyQuery.value = query
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch { repository.deleteHistoryItem(id) }
    }

    fun clearAllHistory() {
        viewModelScope.launch { repository.clearAllHistory() }
    }

    fun clearCache() {
        viewModelScope.launch {
            repository.clearCache()
            engine.clearContext()
        }
    }

    fun resetDataStats() {
        viewModelScope.launch { prefs.resetDataStats() }
    }
}
