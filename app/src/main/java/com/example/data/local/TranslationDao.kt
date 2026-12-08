package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TranslationDao {
    @Query("SELECT * FROM translation_history ORDER BY timestamp DESC LIMIT 300")
    fun observeHistory(): Flow<List<TranslationRecordEntity>>

    @Query(
        "SELECT * FROM translation_history " +
            "WHERE sourceText LIKE '%' || :query || '%' OR translatedText LIKE '%' || :query || '%' " +
            "ORDER BY timestamp DESC LIMIT 300"
    )
    fun searchHistory(query: String): Flow<List<TranslationRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(record: TranslationRecordEntity): Long

    @Query("DELETE FROM translation_history WHERE id = :id")
    suspend fun deleteHistoryById(id: Long)

    @Query("DELETE FROM translation_history")
    suspend fun clearAllHistory()

    @Query("SELECT * FROM translation_cache WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getCachedTranslation(cacheKey: String): CachedTranslationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedTranslation(entry: CachedTranslationEntity)

    @Query("UPDATE translation_cache SET hitCount = hitCount + 1, timestamp = :now WHERE cacheKey = :cacheKey")
    suspend fun incrementCacheHit(cacheKey: String, now: Long = System.currentTimeMillis())

    @Query("SELECT COUNT(*) FROM translation_cache")
    fun observeCacheCount(): Flow<Int>

    @Query("DELETE FROM translation_cache")
    suspend fun clearCache()
}
