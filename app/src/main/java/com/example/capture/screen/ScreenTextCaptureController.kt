package com.example.capture.screen

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.WindowManager
import com.example.domain.model.TranslationMode
import com.example.engine.TranslationEngine
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

private const val TAG = "ScreenTextCapture"

class ScreenTextCaptureController(
    private val context: Context,
    private val translationEngine: TranslationEngine,
    private val scope: CoroutineScope,
    private val onStatusUpdate: (String) -> Unit
) {
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureJob: Job? = null
    private var handlerThread: HandlerThread? = null
    private var handler: Handler? = null

    private val recognizer: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private var screenWidth = 720
    private var screenHeight = 1280
    private var screenDensity = 320
    private var lastProcessedText = ""

    fun start(
        projection: MediaProjection,
        intervalMsProvider: suspend () -> Long,
        aiVisionFallbackProvider: suspend () -> Boolean,
        shouldYieldToCaptions: () -> Boolean
    ) {
        stop()
        mediaProjection = projection
        updateDisplayMetrics()

        handlerThread = HandlerThread("HalaScreenOcrThread").apply { start() }
        handler = Handler(handlerThread!!.looper)

        setupVirtualDisplay(projection)

        captureJob = scope.launch {
            onStatusUpdate("التقاط نصوص الشاشة نشط (ML Kit)")
            while (isActive) {
                val interval = intervalMsProvider().coerceIn(700L, 4000L)
                delay(interval)

                if (shouldYieldToCaptions()) {
                    continue
                }

                val bitmap = acquireLatestBitmap() ?: continue
                try {
                    val subtitleCrop = cropSubtitleBand(bitmap)
                    val extracted = recognizeTextOnDevice(subtitleCrop)

                    if (extracted.isNotBlank()) {
                        val cleaned = filterSubtitleNoise(extracted)
                        if (cleaned.length >= 3 && cleaned != lastProcessedText) {
                            lastProcessedText = cleaned
                            translationEngine.translateLiveText(
                                rawText = cleaned,
                                mode = TranslationMode.SCREEN_OCR,
                                sourceApp = "Screen OCR"
                            ).collect { /* updates HalaLiveStateHolder */ }
                        }
                    } else if (aiVisionFallbackProvider()) {
                        translationEngine.translateScreenBitmapWithAi(
                            bitmap = subtitleCrop,
                            sourceApp = "Screen AI OCR"
                        )
                    }
                    if (subtitleCrop !== bitmap) {
                        subtitleCrop.recycle()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Error during screen OCR cycle", e)
                } finally {
                    bitmap.recycle()
                }
            }
        }
    }

    fun onDisplayChanged() {
        val projection = mediaProjection ?: return
        updateDisplayMetrics()
        virtualDisplay?.release()
        imageReader?.close()
        setupVirtualDisplay(projection)
    }

    fun stop() {
        captureJob?.cancel()
        captureJob = null
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
        handlerThread?.quitSafely()
        handlerThread = null
        handler = null
        mediaProjection = null
        lastProcessedText = ""
    }

    private fun updateDisplayMetrics() {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = context.resources.displayMetrics
        // Scale down to ~720px on short edge for low memory and fast OCR
        val rawW = metrics.widthPixels.coerceAtLeast(360)
        val rawH = metrics.heightPixels.coerceAtLeast(360)
        val scale = if (minOf(rawW, rawH) > 720) 720f / minOf(rawW, rawH) else 1f
        screenWidth = (rawW * scale).toInt().coerceAtLeast(360)
        screenHeight = (rawH * scale).toInt().coerceAtLeast(360)
        screenDensity = metrics.densityDpi
        @Suppress("UNUSED_VARIABLE")
        val unusedWm = wm
    }

    private fun setupVirtualDisplay(projection: MediaProjection) {
        imageReader = ImageReader.newInstance(screenWidth, screenHeight, PixelFormat.RGBA_8888, 2)
        virtualDisplay = projection.createVirtualDisplay(
            "HalaScreenCapture",
            screenWidth,
            screenHeight,
            screenDensity,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader!!.surface,
            null,
            handler
        )
    }

    private fun acquireLatestBitmap(): Bitmap? {
        val reader = imageReader ?: return null
        var image: Image? = null
        return try {
            image = reader.acquireLatestImage() ?: return null
            val planes = image.planes
            val buffer = planes[0].buffer
            val pixelStride = planes[0].pixelStride
            val rowStride = planes[0].rowStride
            val rowPadding = rowStride - pixelStride * image.width
            val bitmap = Bitmap.createBitmap(
                image.width + rowPadding / pixelStride,
                image.height,
                Bitmap.Config.ARGB_8888
            )
            bitmap.copyPixelsFromBuffer(buffer)
            if (rowPadding == 0) {
                bitmap
            } else {
                val cropped = Bitmap.createBitmap(bitmap, 0, 0, image.width, image.height)
                bitmap.recycle()
                cropped
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed acquiring screen image", e)
            null
        } finally {
            image?.close()
        }
    }

    /**
     * Focuses on the video + subtitle region while avoiding top status bar and bottom system nav bar.
     */
    private fun cropSubtitleBand(source: Bitmap): Bitmap {
        val top = (source.height * 0.14f).toInt().coerceIn(0, source.height - 1)
        val bottom = (source.height * 0.90f).toInt().coerceIn(top + 1, source.height)
        val cropHeight = (bottom - top).coerceAtLeast(1)
        return Bitmap.createBitmap(source, 0, top, source.width, cropHeight)
    }

    private suspend fun recognizeTextOnDevice(bitmap: Bitmap): String {
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        return suspendCancellableCoroutine { cont ->
            recognizer.process(inputImage)
                .addOnSuccessListener { visionText ->
                    if (!cont.isActive) return@addOnSuccessListener
                    // Prefer bottom-half / subtitle-shaped blocks
                    val blocks = visionText.textBlocks
                    val selected = blocks
                        .filter { block ->
                            val text = block.text.trim()
                            text.length >= 3 && !isUiTimestampOrCounter(text)
                        }
                        .sortedBy { it.boundingBox?.top ?: 0 }
                        .takeLast(3)
                        .joinToString(" ") { it.text.replace("\n", " ").trim() }
                    cont.resume(selected)
                }
                .addOnFailureListener { e ->
                    Log.w(TAG, "ML Kit OCR failed", e)
                    if (cont.isActive) cont.resume("")
                }
        }
    }

    private fun isUiTimestampOrCounter(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.matches(Regex("^\\d{1,2}:\\d{2}(:\\d{2})?(\\s*/\\s*\\d{1,2}:\\d{2}(:\\d{2})?)?$"))) {
            return true
        }
        if (trimmed.matches(Regex("^[0-9.,KkMmBb+]+$"))) {
            return true
        }
        return false
    }

    private fun filterSubtitleNoise(raw: String): String {
        val noiseWords = setOf(
            "subscribe", "subscribed", "like", "dislike", "share", "remix",
            "download", "save", "skip ad", "skip ads", "comments", "live",
            "اشتراك", "مشترك", "إعجاب", "مشاركة", "تعليقات", "تخطي الإعلان"
        )
        return raw.lines()
            .map { it.trim() }
            .filter { line ->
                line.length >= 3 &&
                    line.lowercase() !in noiseWords &&
                    !isUiTimestampOrCounter(line)
            }
            .joinToString(" ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
