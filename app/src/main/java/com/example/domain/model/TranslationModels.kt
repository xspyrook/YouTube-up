package com.example.domain.model

enum class TranslationMode(val arabicLabel: String, val shortLabel: String, val description: String) {
    AUTO_SMART(
        arabicLabel = "الوضع الذكي التلقائي",
        shortLabel = "تلقائي",
        description = "يعطي الأولوية للترجمات النصية الأصلية ثم ينتقل لالتقاط الشاشة أو الصوت عند الحاجة."
    ),
    CAPTIONS(
        arabicLabel = "الترجمات النصية الأصلية",
        shortLabel = "ترجمات الفيديو",
        description = "يلتقط نصوص الترجمة التلقائية في YouTube وFacebook بأقل استهلاك للموارد."
    ),
    SCREEN_OCR(
        arabicLabel = "ترجمة النصوص على الشاشة",
        shortLabel = "مسح الشاشة",
        description = "يلتقط الترجمات المدمجة والنصوص الظاهرة داخل الفيديو عبر MediaProjection وML Kit."
    ),
    LIVE_SPEECH(
        arabicLabel = "ترجمة الكلام المباشر",
        shortLabel = "صوت مباشر",
        description = "يلتقط صوت الفيديو الداخلي (أو الميكروفون كبديل) ويترجمه لحظياً مع حفظ السياق."
    )
}

enum class TranslationQuality(val arabicLabel: String, val description: String) {
    FAST_LITE(
        arabicLabel = "سريع (توفير البيانات)",
        description = "يستخدم نموذج Gemini Flash-Lite لأقل زمن استجابة وأقل استهلاك بيانات."
    ),
    BALANCED(
        arabicLabel = "متوازن (موصى به)",
        description = "يستخدم Gemini Hydrogen مع التفكير المنخفض لفهم السياق والسرعة معاً."
    ),
    HIGH_ACCURACY(
        arabicLabel = "دقة سياقية عالية",
        description = "تحليل أعمق للتعبيرات الاصطلاحية واللهجات وتصحيح أخطاء الصوت."
    )
}

enum class AudioSourcePreference(val arabicLabel: String) {
    AUTO("تلقائي (الصوت الداخلي ثم الميكروفون)"),
    INTERNAL_AUDIO("صوت التطبيق الداخلي فقط"),
    MICROPHONE("الميكروفون (مع تقليل الضوضاء)")
}

enum class OverlayDockMode(val arabicLabel: String) {
    FREE("حر في أي مكان"),
    TOP("مثبت بالأعلى"),
    BOTTOM("مثبت بالأسفل")
}

enum class ServiceStatus(val arabicLabel: String) {
    STOPPED("متوقفة"),
    RUNNING("نشطة الآن"),
    PAUSED("متوقفة مؤقتاً"),
    ERROR("تحتاج مراجعة")
}

enum class AiConnectionStatus(val arabicLabel: String) {
    READY("جاهز للاتصال"),
    CONNECTING("جاري الترجمة..."),
    CONNECTED("متصل بـ Google AI"),
    OFFLINE("لا يوجد اتصال بالإنترنت"),
    ERROR("تعذر الاتصال بالمحرك")
}

enum class SupportedLanguage(
    val code: String,
    val arabicName: String,
    val englishName: String,
    val isRtl: Boolean = false
) {
    AUTO("auto", "اكتشاف تلقائي", "Auto Detect"),
    ARABIC("ar", "العربية", "Arabic", isRtl = true),
    ENGLISH("en", "الإنجليزية", "English"),
    RUSSIAN("ru", "الروسية", "Russian"),
    GERMAN("de", "الألمانية", "German"),
    FRENCH("fr", "الفرنسية", "French"),
    SPANISH("es", "الإسبانية", "Spanish"),
    ITALIAN("it", "الإيطالية", "Italian"),
    TURKISH("tr", "التركية", "Turkish"),
    PERSIAN("fa", "الفارسية", "Persian", isRtl = true),
    JAPANESE("ja", "اليابانية", "Japanese"),
    CHINESE("zh", "الصينية", "Chinese"),
    KOREAN("ko", "الكورية", "Korean"),
    PORTUGUESE("pt", "البرتغالية", "Portuguese"),
    UKRAINIAN("uk", "الأوكرانية", "Ukrainian"),
    HINDI("hi", "الهندية", "Hindi"),
    INDONESIAN("id", "الإندونيسية", "Indonesian");

    companion object {
        val sourceOptions: List<SupportedLanguage> = entries.filter { it != ARABIC } + ARABIC
        val targetOptions: List<SupportedLanguage> = listOf(ARABIC, ENGLISH, FRENCH, TURKISH, GERMAN, SPANISH)

        fun fromCode(code: String): SupportedLanguage {
            val normalized = code.trim().lowercase().substringBefore("-")
            return entries.firstOrNull { it.code == normalized } ?: AUTO
        }
    }
}

data class OverlaySettings(
    val x: Int = 24,
    val y: Int = 180,
    val widthDp: Int = 340,
    val heightDp: Int = 138,
    val opacity: Float = 0.88f,
    val fontSizeSp: Float = 18f,
    val showOriginalText: Boolean = true,
    val dockMode: OverlayDockMode = OverlayDockMode.BOTTOM,
    val isMinimized: Boolean = false,
    val isHidden: Boolean = false
)

data class TranslationSettings(
    val sourceLanguage: SupportedLanguage = SupportedLanguage.AUTO,
    val targetLanguage: SupportedLanguage = SupportedLanguage.ARABIC,
    val mode: TranslationMode = TranslationMode.AUTO_SMART,
    val quality: TranslationQuality = TranslationQuality.BALANCED,
    val audioSource: AudioSourcePreference = AudioSourcePreference.AUTO,
    val dataSaverEnabled: Boolean = false,
    val preserveContext: Boolean = true,
    val correctSpeechErrors: Boolean = true,
    val ocrIntervalMs: Long = 1300L,
    val maxContextLines: Int = 4,
    val aiVisionFallbackEnabled: Boolean = false
)

data class DataUsageStats(
    val estimatedBytesSent: Long = 0L,
    val totalTranslations: Int = 0,
    val cacheHits: Int = 0
) {
    val estimatedSavedKb: Long
        get() = (cacheHits * 650L) / 1024L
}

data class TranslationRequest(
    val text: String,
    val sourceLanguage: SupportedLanguage,
    val targetLanguage: SupportedLanguage,
    val contextHistory: List<ContextPair>,
    val quality: TranslationQuality,
    val correctErrors: Boolean,
    val isPartial: Boolean = false,
    val sourceApp: String = "",
    val mode: TranslationMode = TranslationMode.AUTO_SMART
)

data class ContextPair(
    val source: String,
    val translated: String
)

data class TranslationResult(
    val originalText: String,
    val correctedSourceText: String,
    val translatedText: String,
    val detectedLanguageCode: String,
    val isFromCache: Boolean = false,
    val isIncomplete: Boolean = false,
    val estimatedBytesUsed: Int = 0
)

sealed interface TranslationStreamUpdate {
    data class Streaming(
        val partialTranslation: String,
        val detectedLanguageCode: String
    ) : TranslationStreamUpdate

    data class Completed(val result: TranslationResult) : TranslationStreamUpdate
    data class Error(val message: String, val isOffline: Boolean = false) : TranslationStreamUpdate
}

data class OverlayLiveState(
    val serviceStatus: ServiceStatus = ServiceStatus.STOPPED,
    val aiStatus: AiConnectionStatus = AiConnectionStatus.READY,
    val activeMode: TranslationMode = TranslationMode.AUTO_SMART,
    val effectiveSourceDetail: String = "جاهز لالتقاط الترجمة",
    val originalText: String = "",
    val translatedText: String = "شغّل فيديو على YouTube أو Facebook لبدء الترجمة الفورية هنا",
    val detectedLanguageCode: String = "auto",
    val isTranslating: Boolean = false,
    val isFromCache: Boolean = false,
    val isRevisionUpdated: Boolean = false,
    val errorMessage: String? = null,
    val hasMediaProjection: Boolean = false,
    val hasMicrophonePermission: Boolean = false,
    val hasAccessibilityEnabled: Boolean = false,
    val hasOverlayPermission: Boolean = false
)
