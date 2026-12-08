package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.domain.model.ContextPair
import com.example.domain.model.SupportedLanguage
import com.example.domain.model.TranslationQuality
import com.example.domain.model.TranslationRequest
import com.example.domain.model.TranslationResult
import com.example.domain.model.TranslationStreamUpdate
import com.example.engine.TranslationProvider
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayOutputStream

private const val TAG = "GeminiProvider"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class GeminiTranslationProvider : TranslationProvider {

    override val providerId: String = "google_gemini_firebase_ai"
    override val displayName: String = "Google Gemini (Firebase AI Logic)"

    private val translationSchema = Schema.obj(
        properties = mapOf(
            "detectedLanguage" to Schema.string(
                description = "ISO 639-1 two-letter source language code, e.g. en, ru, de, fr, es, ja, ko, zh, tr, fa, pt, it"
            ),
            "correctedSource" to Schema.string(
                description = "Cleaned and speech/OCR-corrected source sentence"
            ),
            "arabicTranslation" to Schema.string(
                description = "Natural, idiomatic, context-aware translation in target language (Arabic by default)"
            ),
            "isIncomplete" to Schema.boolean(
                description = "True if the source utterance seems mid-sentence and may continue"
            )
        ),
        optionalProperties = listOf("isIncomplete")
    )

    private val systemInstructionContent: Content = content {
        text(
            """
            You are Hala Live Translator, an expert real-time simultaneous video & audio translator.
            Your goal is natural, idiomatic, context-aware translation into Modern Standard Arabic (or the requested target language) for live videos, YouTube, and Facebook streams.
            Rules:
            1. Understand context from previous lines instead of word-for-word literal translation.
            2. Preserve idioms, slang, dialects, tone, and cultural expressions naturally.
            3. If the input comes from ASR (speech-to-text) or OCR and has minor recognition errors, silently infer and fix the intended words in `correctedSource` before translating.
            4. If a sentence is incomplete due to live streaming, translate smoothly so it reads naturally on a live subtitle bar and set `isIncomplete` to true.
            5. Never add explanations, markdown, or extra commentary outside the JSON schema.
            """.trimIndent()
        )
    }

    private fun buildConfig(level: ThinkingLevel, structured: Boolean = true) = generationConfig {
        if (structured) {
            responseMimeType = "application/json"
            responseSchema = translationSchema
            maxOutputTokens = 4096
        } else {
            maxOutputTokens = 512
        }
        temperature = 0.2f
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            generationConfig = buildConfig(ThinkingLevel.LOW, structured = true),
            systemInstruction = systemInstructionContent
        )
    }

    private val fallbackLiteModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = buildConfig(ThinkingLevel.MINIMAL, structured = true),
            systemInstruction = systemInstructionContent
        )
    }

    private val healthModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = buildConfig(ThinkingLevel.MINIMAL, structured = false)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        quality: TranslationQuality,
        block: suspend (GenerativeModel) -> T
    ): T {
        if (quality == TranslationQuality.FAST_LITE) {
            return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackLiteModel) }
        }

        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_MODEL_MS()}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackLiteModel) }
    }

    private fun PRIMARY_MODEL_MS(): Long = PRIMARY_TIMEOUT_MS

    override fun translateStream(request: TranslationRequest): Flow<TranslationStreamUpdate> = flow {
        val prompt = buildTextPrompt(request)
        try {
            val jsonString = runWithFallback(request.quality) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        val partialTranslation = extractPartialJsonStringField(buffer, "arabicTranslation")
                        val partialLang = extractPartialJsonStringField(buffer, "detectedLanguage")
                            .ifBlank { request.sourceLanguage.code }
                        if (partialTranslation.isNotBlank()) {
                            emit(
                                TranslationStreamUpdate.Streaming(
                                    partialTranslation = partialTranslation,
                                    detectedLanguageCode = partialLang
                                )
                            )
                        }
                    }
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                emit(TranslationStreamUpdate.Error("أعاد نموذج الذكاء الاصطناعي استجابة فارغة."))
                return@flow
            }

            val parsed = parseTranslationJson(
                jsonString = jsonString,
                originalText = request.text,
                fallbackLang = request.sourceLanguage.code,
                estimatedBytes = prompt.toByteArray().size + jsonString.toByteArray().size
            )
            emit(TranslationStreamUpdate.Completed(parsed))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Translation stream timed out after fallback", e)
            emit(TranslationStreamUpdate.Error("انتهت مهلة الاتصال بالترجمة، أعد المحاولة."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Translation stream failed", e)
            emit(
                TranslationStreamUpdate.Error(
                    e.localizedMessage ?: "تعذر إتمام الترجمة عبر Google AI."
                )
            )
        }
    }

    override suspend fun transcribeAndTranslateAudio(
        wavBytes: ByteArray,
        sourceLanguage: SupportedLanguage,
        targetLanguage: SupportedLanguage,
        contextHistory: List<ContextPair>,
        quality: TranslationQuality
    ): TranslationStreamUpdate {
        val contextBlock = formatContext(contextHistory)
        val sourceHint = if (sourceLanguage == SupportedLanguage.AUTO) {
            "Auto-detect the spoken language."
        } else {
            "Expected spoken language: ${sourceLanguage.englishName} (${sourceLanguage.code})."
        }
        val promptText = buildString {
            appendLine("Listen to this short live video/speech audio clip.")
            appendLine("1. Transcribe the spoken words accurately into `correctedSource` (if silence or unintelligible noise with no speech, return empty strings).")
            appendLine("2. $sourceHint")
            appendLine("3. Translate naturally into ${targetLanguage.englishName} (${targetLanguage.code}) in `arabicTranslation`.")
            if (contextBlock.isNotBlank()) {
                appendLine("Recent video context:")
                appendLine(contextBlock)
            }
        }

        return try {
            val multimodalPrompt = content {
                inlineData(wavBytes, "audio/wav")
                text(promptText)
            }

            val jsonString = runWithFallback(quality) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(multimodalPrompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return TranslationStreamUpdate.Error("لم يتم التعرف على كلام واضح في المقطع.")
            }

            val parsed = parseTranslationJson(
                jsonString = jsonString,
                originalText = "",
                fallbackLang = sourceLanguage.code,
                estimatedBytes = wavBytes.size + promptText.length + jsonString.length
            )
            TranslationStreamUpdate.Completed(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Audio translation timed out", e)
            TranslationStreamUpdate.Error("انتهت مهلة معالجة الصوت.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Audio translation failed", e)
            TranslationStreamUpdate.Error(e.localizedMessage ?: "فشلت ترجمة الصوت المباشر.")
        }
    }

    override suspend fun recognizeAndTranslateImage(
        bitmap: Bitmap,
        sourceLanguage: SupportedLanguage,
        targetLanguage: SupportedLanguage,
        contextHistory: List<ContextPair>,
        quality: TranslationQuality
    ): TranslationStreamUpdate {
        val contextBlock = formatContext(contextHistory)
        val jpegBytes = ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 78, out)
            out.toByteArray()
        }
        val promptText = buildString {
            appendLine("Extract only the video subtitle/caption or primary overlaid spoken text from this cropped video frame.")
            appendLine("Ignore player buttons, timestamps, or channel UI. Put the extracted text in `correctedSource`.")
            appendLine("Translate it naturally into ${targetLanguage.englishName} (${targetLanguage.code}) in `arabicTranslation`.")
            if (sourceLanguage != SupportedLanguage.AUTO) {
                appendLine("Source language hint: ${sourceLanguage.englishName} (${sourceLanguage.code}).")
            }
            if (contextBlock.isNotBlank()) {
                appendLine("Recent subtitle context:")
                appendLine(contextBlock)
            }
        }

        return try {
            val multimodalPrompt = content {
                image(bitmap)
                text(promptText)
            }

            val jsonString = runWithFallback(quality) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(multimodalPrompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return TranslationStreamUpdate.Error("لم يتم العثور على نص قابل للترجمة في اللقطة.")
            }

            val parsed = parseTranslationJson(
                jsonString = jsonString,
                originalText = "",
                fallbackLang = sourceLanguage.code,
                estimatedBytes = jpegBytes.size + jsonString.length
            )
            TranslationStreamUpdate.Completed(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Vision OCR translation timed out", e)
            TranslationStreamUpdate.Error("انتهت مهلة تحليل نص الشاشة.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Vision OCR translation failed", e)
            TranslationStreamUpdate.Error(e.localizedMessage ?: "فشل تحليل نص الشاشة بالذكاء الاصطناعي.")
        }
    }

    override suspend fun checkHealth(): Result<String> {
        return try {
            val response = withTimeout(15_000L) {
                healthModel.generateContent("Reply with OK only.")
            }
            val reply = response.text.orEmpty().trim()
            if (reply.isNotEmpty()) {
                Result.success("متصل بنموذج $PRIMARY_MODEL_NAME")
            } else {
                Result.failure(IllegalStateException("استجابة فارغة من Google AI"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Health check failed", e)
            Result.failure(e)
        }
    }

    private fun buildTextPrompt(request: TranslationRequest): String {
        val contextBlock = formatContext(request.contextHistory)
        val sourceHint = if (request.sourceLanguage == SupportedLanguage.AUTO) {
            "Auto-detect source language."
        } else {
            "Source language: ${request.sourceLanguage.englishName} (${request.sourceLanguage.code})."
        }
        val errorNote = if (request.correctErrors) {
            "Fix minor speech-to-text or OCR typos in correctedSource before translating."
        } else {
            "Keep correctedSource faithful to the input text."
        }
        val qualityHint = when (request.quality) {
            TranslationQuality.FAST_LITE -> "Be concise and fast."
            TranslationQuality.BALANCED -> "Balance speed with natural idiomatic Arabic."
            TranslationQuality.HIGH_ACCURACY -> "Prioritize nuanced cultural idioms, dialect adaptation, and contextual accuracy."
        }
        return buildString {
            appendLine(sourceHint)
            appendLine("Target language: ${request.targetLanguage.englishName} (${request.targetLanguage.code}).")
            appendLine(errorNote)
            appendLine(qualityHint)
            if (request.isPartial) {
                appendLine("Note: This is an ongoing partial live caption; translate smoothly without inventing endings.")
            }
            if (request.sourceApp.isNotBlank()) {
                appendLine("App context: ${request.sourceApp}")
            }
            if (contextBlock.isNotBlank()) {
                appendLine("Previous lines for context (do NOT re-translate these):")
                appendLine(contextBlock)
            }
            appendLine("Current text to translate:")
            append(request.text)
        }
    }

    private fun formatContext(history: List<ContextPair>): String {
        if (history.isEmpty()) return ""
        return history.joinToString("\n") { pair ->
            "- [${pair.source}] -> [${pair.translated}]"
        }
    }

    private fun parseTranslationJson(
        jsonString: String,
        originalText: String,
        fallbackLang: String,
        estimatedBytes: Int
    ): TranslationResult {
        val json = JSONObject(jsonString)
        val detected = json.optString("detectedLanguage", fallbackLang).ifBlank { fallbackLang }
        val corrected = json.optString("correctedSource", originalText).ifBlank { originalText }
        val translated = json.optString("arabicTranslation", "").trim()
        val isIncomplete = json.optBoolean("isIncomplete", false)
        return TranslationResult(
            originalText = originalText.ifBlank { corrected },
            correctedSourceText = corrected,
            translatedText = translated,
            detectedLanguageCode = detected,
            isFromCache = false,
            isIncomplete = isIncomplete,
            estimatedBytesUsed = estimatedBytes
        )
    }

    private fun extractPartialJsonStringField(buffer: StringBuilder, key: String): String {
        val raw = buffer.toString()
        val keyToken = "\"$key\""
        val keyIndex = raw.indexOf(keyToken)
        if (keyIndex < 0) return ""
        val colonIndex = raw.indexOf(':', keyIndex + keyToken.length)
        if (colonIndex < 0) return ""
        val firstQuote = raw.indexOf('"', colonIndex + 1)
        if (firstQuote < 0) return ""
        val out = StringBuilder()
        var i = firstQuote + 1
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < raw.length) {
                when (val next = raw[i + 1]) {
                    '"' -> out.append('"')
                    '\\' -> out.append('\\')
                    'n' -> out.append('\n')
                    't' -> out.append(' ')
                    else -> out.append(next)
                }
                i += 2
            } else if (ch == '"') {
                break
            } else {
                out.append(ch)
                i++
            }
        }
        return out.toString()
    }
}
