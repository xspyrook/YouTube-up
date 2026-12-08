package com.example.capture.speech

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.domain.model.AudioSourcePreference
import com.example.domain.model.SupportedLanguage
import com.example.domain.model.TranslationMode
import com.example.engine.TranslationEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

private const val TAG = "LiveSpeechCapture"
private const val SAMPLE_RATE = 16000
private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT

class LiveSpeechCaptureController(
    private val context: Context,
    private val translationEngine: TranslationEngine,
    private val scope: CoroutineScope,
    private val onStatusUpdate: (String) -> Unit
) {
    private var captureJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var isMicRecognizerActive = false
    private var activeSourceLanguage = SupportedLanguage.AUTO
    private val mainHandler = Handler(Looper.getMainLooper())

    fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun start(
        mediaProjection: MediaProjection?,
        preference: AudioSourcePreference,
        sourceLanguage: SupportedLanguage,
        shouldYieldToCaptions: () -> Boolean
    ) {
        stop()
        activeSourceLanguage = sourceLanguage

        if (!hasRecordAudioPermission()) {
            onStatusUpdate("يرجى منح صلاحية الميكروفون لتشغيل ترجمة الكلام")
            return
        }

        val canUseInternalCapture = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            mediaProjection != null &&
            preference != AudioSourcePreference.MICROPHONE

        if (canUseInternalCapture && mediaProjection != null) {
            startInternalPlaybackCapture(
                projection = mediaProjection,
                allowFallbackToMic = preference == AudioSourcePreference.AUTO,
                shouldYieldToCaptions = shouldYieldToCaptions
            )
        } else {
            startMicrophoneSpeechRecognizer(shouldYieldToCaptions)
        }
    }

    fun stop() {
        captureJob?.cancel()
        captureJob = null
        releaseAudioRecord()
        stopMicrophoneRecognizer()
    }

    private fun startInternalPlaybackCapture(
        projection: MediaProjection,
        allowFallbackToMic: Boolean,
        shouldYieldToCaptions: () -> Boolean
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            if (allowFallbackToMic) startMicrophoneSpeechRecognizer(shouldYieldToCaptions)
            return
        }

        captureJob = scope.launch(Dispatchers.IO) {
            try {
                val config = AudioPlaybackCaptureConfiguration.Builder(projection)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .build()

                val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
                    .coerceAtLeast(SAMPLE_RATE / 2)

                val audioFormat = AudioFormat.Builder()
                    .setEncoding(AUDIO_FORMAT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(CHANNEL_CONFIG)
                    .build()

                val recorder = AudioRecord.Builder()
                    .setAudioFormat(audioFormat)
                    .setBufferSizeInBytes(minBuf * 2)
                    .setAudioPlaybackCaptureConfig(config)
                    .build()

                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    recorder.release()
                    if (allowFallbackToMic) {
                        onStatusUpdate("التطبيق يمنع الصوت الداخلي — تم التحويل للميكروفون")
                        startMicrophoneSpeechRecognizer(shouldYieldToCaptions)
                    } else {
                        onStatusUpdate("تعذر تهيئة التقاط الصوت الداخلي")
                    }
                    return@launch
                }

                audioRecord = recorder
                recorder.startRecording()
                onStatusUpdate("التقاط صوت الفيديو الداخلي نشط")

                val shortBuffer = ShortArray(1600) // 100ms chunks at 16kHz
                val voicedPcmStream = ByteArrayOutputStream()
                var voicedFramesCount = 0
                var silenceFramesCount = 0
                var consecutiveZeroEnergyFrames = 0
                var hasEverHeardInternalAudio = false

                while (isActive) {
                    val readCount = recorder.read(shortBuffer, 0, shortBuffer.size)
                    if (readCount <= 0) {
                        delay(50)
                        continue
                    }

                    if (shouldYieldToCaptions()) {
                        voicedPcmStream.reset()
                        voicedFramesCount = 0
                        continue
                    }

                    val rms = calculateRms(shortBuffer, readCount)
                    if (rms > 180.0) {
                        hasEverHeardInternalAudio = true
                        consecutiveZeroEnergyFrames = 0
                    } else {
                        consecutiveZeroEnergyFrames++
                    }

                    // If target app blocks AudioPlaybackCapture (pure silence for ~6 seconds while user expects audio)
                    if (allowFallbackToMic && !hasEverHeardInternalAudio && consecutiveZeroEnergyFrames > 65) {
                        onStatusUpdate("مصدر الصوت محمي — تم التحويل للميكروفون تلقائياً")
                        releaseAudioRecord()
                        startMicrophoneSpeechRecognizer(shouldYieldToCaptions)
                        return@launch
                    }

                    val isSpeechFrame = rms > 220.0
                    if (isSpeechFrame || voicedFramesCount > 0) {
                        writeShortsAsLittleEndian(shortBuffer, readCount, voicedPcmStream)
                        if (isSpeechFrame) {
                            voicedFramesCount++
                            silenceFramesCount = 0
                        } else {
                            silenceFramesCount++
                        }

                        // Segment on natural pause (~500ms silence after >=700ms speech) or max ~3.8s chunk
                        val shouldFlush = (voicedFramesCount >= 7 && silenceFramesCount >= 5) ||
                            (voicedFramesCount + silenceFramesCount >= 38)

                        if (shouldFlush) {
                            val pcmBytes = voicedPcmStream.toByteArray()
                            voicedPcmStream.reset()
                            voicedFramesCount = 0
                            silenceFramesCount = 0

                            if (pcmBytes.size >= 8000) {
                                val wavBytes = wrapPcmInWavHeader(pcmBytes, SAMPLE_RATE, 1, 16)
                                translationEngine.translateAudioSegment(
                                    wavBytes = wavBytes,
                                    sourceApp = "Internal Audio"
                                )
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                Log.e(TAG, "AudioPlaybackCapture SecurityException", e)
                if (allowFallbackToMic) {
                    onStatusUpdate("تم التحويل إلى الميكروفون")
                    startMicrophoneSpeechRecognizer(shouldYieldToCaptions)
                }
            } catch (e: Exception) {
                Log.e(TAG, "AudioPlaybackCapture error", e)
                if (allowFallbackToMic) {
                    startMicrophoneSpeechRecognizer(shouldYieldToCaptions)
                } else {
                    onStatusUpdate("تعذر التقاط الصوت: ${e.localizedMessage.orEmpty()}")
                }
            } finally {
                releaseAudioRecord()
            }
        }
    }

    private fun startMicrophoneSpeechRecognizer(shouldYieldToCaptions: () -> Boolean) {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                onStatusUpdate("خدمة التعرف الصوتي غير متوفرة على هذا الجهاز")
                return@post
            }
            isMicRecognizerActive = true
            onStatusUpdate("الترجمة عبر الميكروفون نشطة")
            launchRecognizerSession(shouldYieldToCaptions)
        }
    }

    private fun launchRecognizerSession(shouldYieldToCaptions: () -> Boolean) {
        if (!isMicRecognizerActive) return
        try {
            speechRecognizer?.destroy()
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = recognizer

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                if (activeSourceLanguage != SupportedLanguage.AUTO) {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, activeSourceLanguage.code)
                }
            }

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit

                override fun onPartialResults(partialResults: Bundle?) {
                    if (shouldYieldToCaptions()) return
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.length >= 4) {
                        scope.launch {
                            translationEngine.translateLiveText(
                                rawText = partial,
                                mode = TranslationMode.LIVE_SPEECH,
                                sourceApp = "Microphone",
                                isPartial = true
                            ).collect { }
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    val finalResult = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (finalResult.isNotBlank() && !shouldYieldToCaptions()) {
                        scope.launch {
                            translationEngine.translateLiveText(
                                rawText = finalResult,
                                mode = TranslationMode.LIVE_SPEECH,
                                sourceApp = "Microphone",
                                isPartial = false,
                                forceRetranslate = true
                            ).collect { }
                        }
                    }
                    scheduleNextMicSession(shouldYieldToCaptions, delayMs = 180L)
                }

                override fun onError(error: Int) {
                    val delayMs = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 250L
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 600L
                        else -> 1200L
                    }
                    scheduleNextMicSession(shouldYieldToCaptions, delayMs)
                }
            })
            recognizer.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed starting SpeechRecognizer", e)
            onStatusUpdate("تعذر تشغيل الميكروفون")
        }
    }

    private fun scheduleNextMicSession(shouldYieldToCaptions: () -> Boolean, delayMs: Long) {
        if (!isMicRecognizerActive) return
        mainHandler.postDelayed({
            if (isMicRecognizerActive) {
                launchRecognizerSession(shouldYieldToCaptions)
            }
        }, delayMs)
    }

    private fun stopMicrophoneRecognizer() {
        isMicRecognizerActive = false
        mainHandler.post {
            runCatching {
                speechRecognizer?.stopListening()
                speechRecognizer?.destroy()
            }
            speechRecognizer = null
        }
    }

    private fun releaseAudioRecord() {
        runCatching {
            audioRecord?.stop()
        }
        runCatching {
            audioRecord?.release()
        }
        audioRecord = null
    }

    private fun calculateRms(buffer: ShortArray, size: Int): Double {
        var sum = 0.0
        for (i in 0 until size) {
            val s = buffer[i].toDouble()
            sum += s * s
        }
        return if (size > 0) sqrt(sum / size) else 0.0
    }

    private fun writeShortsAsLittleEndian(
        input: ShortArray,
        size: Int,
        out: ByteArrayOutputStream
    ) {
        val bb = ByteBuffer.allocate(size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until size) {
            bb.putShort(input[i])
        }
        out.write(bb.array())
    }

    private fun wrapPcmInWavHeader(
        pcmData: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): ByteArray {
        val totalDataLen = pcmData.size + 36
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray())
        header.putInt(totalDataLen)
        header.put("WAVE".toByteArray())
        header.put("fmt ".toByteArray())
        header.putInt(16)
        header.putShort(1.toShort())
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort((channels * bitsPerSample / 8).toShort())
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray())
        header.putInt(pcmData.size)
        return header.array() + pcmData
    }
}
