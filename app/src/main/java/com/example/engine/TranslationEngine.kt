package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.LruCache
import com.example.data.local.HalaRepository
import com.example.domain.model.AiConnectionStatus
import com.example.domain.model.ContextPair
import com.example.domain.model.OverlayLiveState
import com.example.domain.model.ServiceStatus
import com.example.domain.model.SupportedLanguage
import com.example.domain.model.TranslationMode
import com.example.domain.model.TranslationQuality
import com.example.domain.model.TranslationRequest
import com.example.domain.model.TranslationResult
import com.example.domain.model.TranslationSettings
import com.example.domain.model.TranslationStreamUpdate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class HalaLiveStateHolder {
    private val _liveState = MutableStateFlow(OverlayLiveState())
    val liveState: StateFlow<OverlayLiveState> = _liveState.asStateFlow()

    fun update(transform: (OverlayLiveState) -> OverlayLiveState) {
        _liveState.update(transform)
    }

    fun setServiceStatus(status: ServiceStatus, detail: String? = null) {
        _liveState.update { current ->
            current.copy(
                serviceStatus = status,
                effectiveSourceDetail = detail ?: current.effectiveSourceDetail
            )
        }
    }

    fun setPermissions(
        overlay: Boolean,
        accessibility: Boolean,
        mic: Boolean,
        mediaProjection: Boolean
    ) {
        _liveState.update {
            it.copy(
                hasOverlayPermission = overlay,
                hasAccessibilityEnabled = accessibility,
                hasMicrophonePermission = mic,
                hasMediaProjection = mediaProjection
            )
        }
    }
}

class TranslationEngine(
    private val context: Context,
    private val provider: TranslationProvider,
    private val repository: HalaRepository,
    private val stateHolder: HalaLiveStateHolder
) {
    private val memoryCache = LruCache<String, TranslationResult>(150)
    private val contextBuffer = ArrayDeque<ContextPair>()
    private val contextMutex = Mutex()
    private var lastNormalizedSource: String = ""
    private var lastTranslationText: String = ""

    fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun buildCacheKey(text: String, targetLang: String): String {
        val normalized = normalizeForDedup(text)
        return "${targetLang.lowercase()}|$normalized"
    }

    fun normalizeForDedup(text: String): String {
        return text.trim()
            .replace(Regex("\\s+"), " ")
            .lowercase()
    }

    /**
     * Checks if new text is identical or trivial duplicate of previous caption.
     * Also detects if new text is a revision/extension of the immediate previous phrase.
     */
    fun classifyInput(rawText: String): InputClassification {
        val normalized = normalizeForDedup(rawText)
        if (normalized.length < 2) return InputClassification.IGNORE
        if (normalized == lastNormalizedSource) return InputClassification.DUPLICATE
        val isRevision = lastNormalizedSource.isNotBlank() &&
            (normalized.startsWith(lastNormalizedSource) ||
                similarityRatio(normalized, lastNormalizedSource) >= 0.72)
        return if (isRevision) InputClassification.REVISION else InputClassification.NEW_SEGMENT
    }

    enum class InputClassification {
        IGNORE,
        DUPLICATE,
        REVISION,
        NEW_SEGMENT
    }

    fun translateLiveText(
        rawText: String,
        mode: TranslationMode,
        sourceApp: String = "",
        isPartial: Boolean = false,
        forceRetranslate: Boolean = false
    ): Flow<TranslationStreamUpdate> = flow {
        val cleanText = rawText.trim().replace(Regex("\\s+"), " ")
        if (cleanText.length < 2) return@flow

        val classification = classifyInput(cleanText)
        if (!forceRetranslate && (classification == InputClassification.IGNORE || classification == InputClassification.DUPLICATE)) {
            return@flow
        }

        val settings = repository.preferences.translationSettings.first()
        val effectiveQuality = if (settings.dataSaverEnabled) TranslationQuality.FAST_LITE else settings.quality
        val targetCode = settings.targetLanguage.code
        val cacheKey = buildCacheKey(cleanText, targetCode)

        // 1. Check fast in-memory + persistent Room cache first
        if (!forceRetranslate) {
            val memHit = memoryCache.get(cacheKey)
            if (memHit != null) {
                lastNormalizedSource = normalizeForDedup(cleanText)
                lastTranslationText = memHit.translatedText
                repository.preferences.recordCacheHit()
                updateLiveOverlayWithResult(memHit, mode, isRevision = false)
                emit(TranslationStreamUpdate.Completed(memHit.copy(isFromCache = true)))
                return@flow
            }

            val diskHit = repository.lookupCache(cacheKey)
            if (diskHit != null) {
                val cachedResult = TranslationResult(
                    originalText = cleanText,
                    correctedSourceText = diskHit.sourceText,
                    translatedText = diskHit.translatedText,
                    detectedLanguageCode = diskHit.detectedLanguage,
                    isFromCache = true,
                    estimatedBytesUsed = 0
                )
                memoryCache.put(cacheKey, cachedResult)
                lastNormalizedSource = normalizeForDedup(cleanText)
                lastTranslationText = cachedResult.translatedText
                repository.preferences.recordCacheHit()
                updateLiveOverlayWithResult(cachedResult, mode, isRevision = false)
                emit(TranslationStreamUpdate.Completed(cachedResult))
                return@flow
            }
        }

        // 2. Check connectivity before hitting Google AI
        if (!isNetworkAvailable()) {
            stateHolder.update {
                it.copy(
                    aiStatus = AiConnectionStatus.OFFLINE,
                    isTranslating = false,
                    errorMessage = "لا يوجد اتصال بالإنترنت حالياً"
                )
            }
            emit(TranslationStreamUpdate.Error("لا يوجد اتصال بالإنترنت.", isOffline = true))
            return@flow
        }

        val isRevision = classification == InputClassification.REVISION
        lastNormalizedSource = normalizeForDedup(cleanText)

        stateHolder.update {
            it.copy(
                aiStatus = AiConnectionStatus.CONNECTING,
                activeMode = mode,
                originalText = cleanText,
                isTranslating = true,
                isFromCache = false,
                isRevisionUpdated = isRevision,
                errorMessage = null
            )
        }

        val historySnapshot = if (settings.preserveContext) {
            contextMutex.withLock { contextBuffer.toList().takeLast(settings.maxContextLines) }
        } else {
            emptyList()
        }

        val request = TranslationRequest(
            text = cleanText,
            sourceLanguage = settings.sourceLanguage,
            targetLanguage = settings.targetLanguage,
            contextHistory = historySnapshot,
            quality = effectiveQuality,
            correctErrors = settings.correctSpeechErrors,
            isPartial = isPartial,
            sourceApp = sourceApp,
            mode = mode
        )

        provider.translateStream(request).collect { update ->
            when (update) {
                is TranslationStreamUpdate.Streaming -> {
                    stateHolder.update {
                        it.copy(
                            aiStatus = AiConnectionStatus.CONNECTING,
                            originalText = cleanText,
                            translatedText = update.partialTranslation,
                            detectedLanguageCode = update.detectedLanguageCode,
                            isTranslating = true,
                            isRevisionUpdated = isRevision
                        )
                    }
                    emit(update)
                }

                is TranslationStreamUpdate.Completed -> {
                    val result = update.result
                    if (result.translatedText.isNotBlank()) {
                        lastTranslationText = result.translatedText
                        memoryCache.put(cacheKey, result)
                        repository.putCache(
                            cacheKey = cacheKey,
                            sourceText = result.correctedSourceText,
                            translatedText = result.translatedText,
                            detectedLanguage = result.detectedLanguageCode,
                            targetLanguage = targetCode
                        )
                        repository.preferences.recordNetworkTranslation(result.estimatedBytesUsed)
                        if (!isPartial) {
                            appendContext(result.correctedSourceText, result.translatedText, settings.maxContextLines)
                            repository.saveHistory(
                                sourceText = result.correctedSourceText,
                                translatedText = result.translatedText,
                                detectedLanguage = result.detectedLanguageCode,
                                targetLanguage = targetCode,
                                mode = mode,
                                sourceApp = sourceApp.ifBlank { "Hala Live" }
                            )
                        }
                        updateLiveOverlayWithResult(result, mode, isRevision)
                    }
                    emit(update)
                }

                is TranslationStreamUpdate.Error -> {
                    stateHolder.update {
                        it.copy(
                            aiStatus = if (update.isOffline) AiConnectionStatus.OFFLINE else AiConnectionStatus.ERROR,
                            isTranslating = false,
                            errorMessage = update.message
                        )
                    }
                    emit(update)
                }
            }
        }
    }

    suspend fun translateAudioSegment(
        wavBytes: ByteArray,
        sourceApp: String = "Live Audio"
    ): TranslationStreamUpdate {
        if (!isNetworkAvailable()) {
            stateHolder.update {
                it.copy(aiStatus = AiConnectionStatus.OFFLINE, isTranslating = false, errorMessage = "انقطع الاتصال بالإنترنت")
            }
            return TranslationStreamUpdate.Error("لا يوجد اتصال بالإنترنت", isOffline = true)
        }

        val settings = repository.preferences.translationSettings.first()
        val effectiveQuality = if (settings.dataSaverEnabled) TranslationQuality.FAST_LITE else settings.quality
        val historySnapshot = if (settings.preserveContext) {
            contextMutex.withLock { contextBuffer.toList().takeLast(settings.maxContextLines) }
        } else {
            emptyList()
        }

        stateHolder.update {
            it.copy(
                aiStatus = AiConnectionStatus.CONNECTING,
                activeMode = TranslationMode.LIVE_SPEECH,
                isTranslating = true,
                errorMessage = null
            )
        }

        val update = provider.transcribeAndTranslateAudio(
            wavBytes = wavBytes,
            sourceLanguage = settings.sourceLanguage,
            targetLanguage = settings.targetLanguage,
            contextHistory = historySnapshot,
            quality = effectiveQuality
        )

        when (update) {
            is TranslationStreamUpdate.Completed -> {
                val res = update.result
                if (res.translatedText.isNotBlank() && res.correctedSourceText.isNotBlank()) {
                    lastNormalizedSource = normalizeForDedup(res.correctedSourceText)
                    lastTranslationText = res.translatedText
                    appendContext(res.correctedSourceText, res.translatedText, settings.maxContextLines)
                    repository.preferences.recordNetworkTranslation(res.estimatedBytesUsed)
                    repository.saveHistory(
                        sourceText = res.correctedSourceText,
                        translatedText = res.translatedText,
                        detectedLanguage = res.detectedLanguageCode,
                        targetLanguage = settings.targetLanguage.code,
                        mode = TranslationMode.LIVE_SPEECH,
                        sourceApp = sourceApp
                    )
                    updateLiveOverlayWithResult(res, TranslationMode.LIVE_SPEECH, isRevision = false)
                } else {
                    stateHolder.update { it.copy(aiStatus = AiConnectionStatus.CONNECTED, isTranslating = false) }
                }
            }
            is TranslationStreamUpdate.Error -> {
                stateHolder.update {
                    it.copy(
                        aiStatus = if (update.isOffline) AiConnectionStatus.OFFLINE else AiConnectionStatus.ERROR,
                        isTranslating = false,
                        errorMessage = update.message
                    )
                }
            }
            is TranslationStreamUpdate.Streaming -> Unit
        }
        return update
    }

    suspend fun translateScreenBitmapWithAi(
        bitmap: Bitmap,
        sourceApp: String = "Screen AI"
    ): TranslationStreamUpdate {
        if (!isNetworkAvailable()) {
            return TranslationStreamUpdate.Error("لا يوجد اتصال بالإنترنت", isOffline = true)
        }
        val settings = repository.preferences.translationSettings.first()
        val effectiveQuality = if (settings.dataSaverEnabled) TranslationQuality.FAST_LITE else settings.quality
        val historySnapshot = if (settings.preserveContext) {
            contextMutex.withLock { contextBuffer.toList().takeLast(settings.maxContextLines) }
        } else {
            emptyList()
        }

        stateHolder.update {
            it.copy(
                aiStatus = AiConnectionStatus.CONNECTING,
                activeMode = TranslationMode.SCREEN_OCR,
                isTranslating = true
            )
        }

        val update = provider.recognizeAndTranslateImage(
            bitmap = bitmap,
            sourceLanguage = settings.sourceLanguage,
            targetLanguage = settings.targetLanguage,
            contextHistory = historySnapshot,
            quality = effectiveQuality
        )

        if (update is TranslationStreamUpdate.Completed) {
            val res = update.result
            if (res.translatedText.isNotBlank() &&
                normalizeForDedup(res.correctedSourceText) != lastNormalizedSource
            ) {
                lastNormalizedSource = normalizeForDedup(res.correctedSourceText)
                appendContext(res.correctedSourceText, res.translatedText, settings.maxContextLines)
                repository.preferences.recordNetworkTranslation(res.estimatedBytesUsed)
                repository.saveHistory(
                    sourceText = res.correctedSourceText,
                    translatedText = res.translatedText,
                    detectedLanguage = res.detectedLanguageCode,
                    targetLanguage = settings.targetLanguage.code,
                    mode = TranslationMode.SCREEN_OCR,
                    sourceApp = sourceApp
                )
                updateLiveOverlayWithResult(res, TranslationMode.SCREEN_OCR, isRevision = false)
            } else {
                stateHolder.update { it.copy(aiStatus = AiConnectionStatus.CONNECTED, isTranslating = false) }
            }
        } else if (update is TranslationStreamUpdate.Error) {
            stateHolder.update {
                it.copy(
                    aiStatus = AiConnectionStatus.ERROR,
                    isTranslating = false,
                    errorMessage = update.message
                )
            }
        }
        return update
    }

    suspend fun checkAiConnectivity(): AiConnectionStatus {
        if (!isNetworkAvailable()) {
            stateHolder.update { it.copy(aiStatus = AiConnectionStatus.OFFLINE) }
            return AiConnectionStatus.OFFLINE
        }
        stateHolder.update { it.copy(aiStatus = AiConnectionStatus.CONNECTING) }
        return try {
            val result = provider.checkHealth()
            val status = if (result.isSuccess) AiConnectionStatus.CONNECTED else AiConnectionStatus.ERROR
            stateHolder.update {
                it.copy(
                    aiStatus = status,
                    errorMessage = result.exceptionOrNull()?.localizedMessage
                )
            }
            status
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            stateHolder.update { it.copy(aiStatus = AiConnectionStatus.ERROR, errorMessage = e.localizedMessage) }
            AiConnectionStatus.ERROR
        }
    }

    suspend fun clearContext() {
        contextMutex.withLock {
            contextBuffer.clear()
            lastNormalizedSource = ""
            lastTranslationText = ""
        }
    }

    private suspend fun appendContext(source: String, translated: String, maxSize: Int) {
        if (source.isBlank() || translated.isBlank()) return
        contextMutex.withLock {
            contextBuffer.addLast(ContextPair(source, translated))
            while (contextBuffer.size > maxSize.coerceIn(1, 8)) {
                contextBuffer.removeFirst()
            }
        }
    }

    private fun updateLiveOverlayWithResult(
        result: TranslationResult,
        mode: TranslationMode,
        isRevision: Boolean
    ) {
        stateHolder.update {
            it.copy(
                aiStatus = AiConnectionStatus.CONNECTED,
                activeMode = mode,
                originalText = result.correctedSourceText,
                translatedText = result.translatedText,
                detectedLanguageCode = result.detectedLanguageCode,
                isTranslating = false,
                isFromCache = result.isFromCache,
                isRevisionUpdated = isRevision,
                errorMessage = null
            )
        }
    }

    private fun similarityRatio(a: String, b: String): Double {
        if (a.isEmpty() && b.isEmpty()) return 1.0
        val maxLen = maxOf(a.length, b.length)
        if (maxLen == 0) return 1.0
        val wordsA = a.split(' ').toSet()
        val wordsB = b.split(' ').toSet()
        val intersection = wordsA.intersect(wordsB).size
        val union = wordsA.union(wordsB).size
        return if (union == 0) 0.0 else intersection.toDouble() / union.toDouble()
    }
}
