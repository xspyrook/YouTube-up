package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "translation_history")
data class TranslationRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sourceText: String,
    val translatedText: String,
    val detectedLanguage: String,
    val targetLanguage: String,
    val mode: String,
    val sourceApp: String,
    val timestamp: Long = System.currentTimeMillis()
)
