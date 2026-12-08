package com.example.engine

import android.graphics.Bitmap
import com.example.domain.model.SupportedLanguage
import com.example.domain.model.TranslationQuality
import com.example.domain.model.TranslationRequest
import com.example.domain.model.TranslationStreamUpdate
import kotlinx.coroutines.flow.Flow

/**
 * Independent translation provider abstraction allowing models or AI backends
 * to be swapped or extended without modifying UI or capture services.
 */
interface TranslationProvider {
    val providerId: String
    val displayName: String

    fun translateStream(request: TranslationRequest): Flow<TranslationStreamUpdate>

    suspend fun transcribeAndTranslateAudio(
        wavBytes: ByteArray,
        sourceLanguage: SupportedLanguage,
        targetLanguage: SupportedLanguage,
        contextHistory: List<com.example.domain.model.ContextPair>,
        quality: TranslationQuality
    ): TranslationStreamUpdate

    suspend fun recognizeAndTranslateImage(
        bitmap: Bitmap,
        sourceLanguage: SupportedLanguage,
        targetLanguage: SupportedLanguage,
        contextHistory: List<com.example.domain.model.ContextPair>,
        quality: TranslationQuality
    ): TranslationStreamUpdate

    suspend fun checkHealth(): Result<String>
}
