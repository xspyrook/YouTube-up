package com.example.data.local

import com.example.domain.model.TranslationMode
import kotlinx.coroutines.flow.Flow

class HalaRepository(
    private val dao: TranslationDao,
    val preferences: UserPreferencesRepository
) {
    fun observeHistory(query: String = ""): Flow<List<TranslationRecordEntity>> {
        return if (query.isBlank()) {
            dao.observeHistory()
        } else {
            dao.searchHistory(query.trim())
        }
    }

    fun observeCacheCount(): Flow<Int> = dao.observeCacheCount()

    suspend fun saveHistory(
        sourceText: String,
        translatedText: String,
        detectedLanguage: String,
        targetLanguage: String,
        mode: TranslationMode,
        sourceApp: String
    ) {
        if (sourceText.isBlank() || translatedText.isBlank()) return
        dao.insertHistory(
            TranslationRecordEntity(
                sourceText = sourceText.trim(),
                translatedText = translatedText.trim(),
                detectedLanguage = detectedLanguage,
                targetLanguage = targetLanguage,
                mode = mode.name,
                sourceApp = sourceApp
            )
        )
    }

    suspend fun deleteHistoryItem(id: Long) = dao.deleteHistoryById(id)

    suspend fun clearAllHistory() = dao.clearAllHistory()

    suspend fun lookupCache(cacheKey: String): CachedTranslationEntity? {
        val hit = dao.getCachedTranslation(cacheKey)
        if (hit != null) {
            dao.incrementCacheHit(cacheKey)
        }
        return hit
    }

    suspend fun putCache(
        cacheKey: String,
        sourceText: String,
        translatedText: String,
        detectedLanguage: String,
        targetLanguage: String
    ) {
        dao.upsertCachedTranslation(
            CachedTranslationEntity(
                cacheKey = cacheKey,
                sourceText = sourceText,
                translatedText = translatedText,
                detectedLanguage = detectedLanguage,
                targetLanguage = targetLanguage
            )
        )
    }

    suspend fun clearCache() = dao.clearCache()
}
