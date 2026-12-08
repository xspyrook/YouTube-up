package com.example

import android.content.Context
import com.example.ai.GeminiTranslationProvider
import com.example.data.local.HalaDatabase
import com.example.data.local.HalaRepository
import com.example.data.local.UserPreferencesRepository
import com.example.engine.HalaLiveStateHolder
import com.example.engine.TranslationEngine
import com.example.engine.TranslationProvider
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class CaptionSignal(
    val text: String,
    val sourcePackage: String,
    val timestamp: Long = System.currentTimeMillis()
)

class HalaAppContainer private constructor(context: Context) {
    private val appContext = context.applicationContext

    val database: HalaDatabase by lazy { HalaDatabase.getInstance(appContext) }
    val preferences: UserPreferencesRepository by lazy { UserPreferencesRepository(appContext) }
    val repository: HalaRepository by lazy { HalaRepository(database.translationDao(), preferences) }
    val stateHolder: HalaLiveStateHolder by lazy { HalaLiveStateHolder() }
    val translationProvider: TranslationProvider by lazy { GeminiTranslationProvider() }
    val translationEngine: TranslationEngine by lazy {
        TranslationEngine(
            context = appContext,
            provider = translationProvider,
            repository = repository,
            stateHolder = stateHolder
        )
    }

    private val _captionSignals = MutableSharedFlow<CaptionSignal>(extraBufferCapacity = 32)
    val captionSignals: SharedFlow<CaptionSignal> = _captionSignals.asSharedFlow()

    fun emitCaptionSignal(signal: CaptionSignal) {
        _captionSignals.tryEmit(signal)
    }

    companion object {
        @Volatile
        private var INSTANCE: HalaAppContainer? = null

        fun get(context: Context): HalaAppContainer {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: HalaAppContainer(context).also { INSTANCE = it }
            }
        }
    }
}
