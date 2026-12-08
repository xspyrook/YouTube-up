package com.example.overlay

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.HalaAppContainer
import com.example.MainActivity
import com.example.R
import com.example.capture.accessibility.HalaCaptionAccessibilityService
import com.example.capture.screen.ScreenTextCaptureController
import com.example.capture.speech.LiveSpeechCaptureController
import com.example.domain.model.OverlayDockMode
import com.example.domain.model.OverlaySettings
import com.example.domain.model.ServiceStatus
import com.example.domain.model.TranslationMode
import com.example.domain.model.TranslationSettings
import com.example.ui.theme.HalaLiveTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val TAG = "FloatingTranslationSvc"
private const val CHANNEL_ID = "hala_floating_translator_channel"
private const val NOTIFICATION_ID = 4102

class FloatingTranslationService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var appContainer: HalaAppContainer
    private lateinit var windowManager: WindowManager
    private var overlayView: ComposeView? = null
    private var overlayLifecycleOwner: OverlayLifecycleOwner? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var mediaProjection: MediaProjection? = null
    private var screenCaptureController: ScreenTextCaptureController? = null
    private var speechCaptureController: LiveSpeechCaptureController? = null
    private var captionCollectorJob: Job? = null
    private var settingsObserverJob: Job? = null

    private var currentOverlaySettings = OverlaySettings()
    private var currentTranslationSettings = TranslationSettings()
    private var lastCaptionTimestampMs: Long = 0L
    private var isPaused: Boolean = false

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.i(TAG, "MediaProjection stopped by system or user.")
            screenCaptureController?.stop()
            mediaProjection = null
            appContainer.stateHolder.update {
                it.copy(
                    hasMediaProjection = false,
                    effectiveSourceDetail = "تم إيقاف التقاط الشاشة"
                )
            }
            serviceScope.launch { restartActiveCapturePipelines() }
        }
    }

    override fun onCreate() {
        super.onCreate()
        appContainer = HalaAppContainer.get(applicationContext)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()

        screenCaptureController = ScreenTextCaptureController(
            context = applicationContext,
            translationEngine = appContainer.translationEngine,
            scope = serviceScope,
            onStatusUpdate = { detail ->
                appContainer.stateHolder.update { it.copy(effectiveSourceDetail = detail) }
            }
        )

        speechCaptureController = LiveSpeechCaptureController(
            context = applicationContext,
            translationEngine = appContainer.translationEngine,
            scope = serviceScope,
            onStatusUpdate = { detail ->
                appContainer.stateHolder.update { it.copy(effectiveSourceDetail = detail) }
            }
        )

        observePreferencesAndCaptions()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopServiceAndCleanup()
                return START_NOT_STICKY
            }

            ACTION_TOGGLE_PAUSE -> {
                togglePauseResume()
            }

            ACTION_TOGGLE_VISIBILITY -> {
                serviceScope.launch {
                    val hidden = !currentOverlaySettings.isHidden
                    appContainer.preferences.setHidden(hidden)
                }
            }

            ACTION_ATTACH_PROJECTION -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                @Suppress("DEPRECATION")
                val data = intent.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
                if (resultCode == Activity.RESULT_OK && data != null) {
                    attachMediaProjection(resultCode, data)
                }
            }

            ACTION_START, null -> {
                startForegroundCompat(useMediaProjection = mediaProjection != null)
                if (!Settings.canDrawOverlays(this)) {
                    appContainer.stateHolder.setServiceStatus(
                        ServiceStatus.ERROR,
                        "مطلوب صلاحية الظهور فوق التطبيقات"
                    )
                    stopSelf()
                    return START_NOT_STICKY
                }
                ensureOverlayAttached()
                appContainer.stateHolder.setServiceStatus(
                    if (isPaused) ServiceStatus.PAUSED else ServiceStatus.RUNNING,
                    "شريط الترجمة نشط"
                )
                serviceScope.launch {
                    restartActiveCapturePipelines()
                }
            }
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        screenCaptureController?.onDisplayChanged()
        updateOverlayLayoutParams(currentOverlaySettings)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        captionCollectorJob?.cancel()
        settingsObserverJob?.cancel()
        screenCaptureController?.stop()
        speechCaptureController?.stop()
        runCatching {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        }
        mediaProjection = null
        detachOverlay()
        appContainer.stateHolder.setServiceStatus(ServiceStatus.STOPPED, "تم إيقاف الخدمة")
        appContainer.stateHolder.update { it.copy(hasMediaProjection = false) }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun attachMediaProjection(resultCode: Int, data: Intent) {
        // Android 14+ requires foreground service type MEDIA_PROJECTION before calling getMediaProjection
        startForegroundCompat(useMediaProjection = true)
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        runCatching {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        }
        val projection = manager.getMediaProjection(resultCode, data)
        if (projection != null) {
            projection.registerCallback(projectionCallback, null)
            mediaProjection = projection
            appContainer.stateHolder.update { it.copy(hasMediaProjection = true) }
            ensureOverlayAttached()
            appContainer.stateHolder.setServiceStatus(ServiceStatus.RUNNING, "التقاط الشاشة والصوت جاهز")
            serviceScope.launch { restartActiveCapturePipelines() }
        }
    }

    private fun startForegroundCompat(useMediaProjection: Boolean) {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val hasMic = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

            var fgType = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            if (useMediaProjection) {
                fgType = fgType or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            }
            if (hasMic) {
                fgType = fgType or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            startForeground(NOTIFICATION_ID, notification, fgType)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun observePreferencesAndCaptions() {
        settingsObserverJob = serviceScope.launch {
            launch {
                appContainer.preferences.overlaySettings.collect { settings ->
                    val sizeOrVisibilityChanged =
                        settings.widthDp != currentOverlaySettings.widthDp ||
                            settings.heightDp != currentOverlaySettings.heightDp ||
                            settings.isMinimized != currentOverlaySettings.isMinimized ||
                            settings.isHidden != currentOverlaySettings.isHidden ||
                            settings.dockMode != currentOverlaySettings.dockMode
                    currentOverlaySettings = settings
                    if (sizeOrVisibilityChanged) {
                        updateOverlayLayoutParams(settings)
                    }
                }
            }

            launch {
                appContainer.preferences.translationSettings.collect { settings ->
                    val modeChanged = settings.mode != currentTranslationSettings.mode ||
                        settings.audioSource != currentTranslationSettings.audioSource ||
                        settings.sourceLanguage != currentTranslationSettings.sourceLanguage
                    currentTranslationSettings = settings
                    appContainer.stateHolder.update { it.copy(activeMode = settings.mode) }
                    if (modeChanged && overlayView != null && !isPaused) {
                        restartActiveCapturePipelines()
                    }
                }
            }
        }

        captionCollectorJob = serviceScope.launch {
            appContainer.captionSignals.collect { signal ->
                if (isPaused) return@collect
                val mode = currentTranslationSettings.mode
                if (mode == TranslationMode.CAPTIONS || mode == TranslationMode.AUTO_SMART) {
                    lastCaptionTimestampMs = signal.timestamp
                    val appLabel = when (signal.sourcePackage) {
                        "com.google.android.youtube" -> "YouTube"
                        "com.facebook.katana", "com.facebook.lite" -> "Facebook"
                        else -> "Video Captions"
                    }
                    appContainer.stateHolder.update {
                        it.copy(effectiveSourceDetail = "ترجمات $appLabel التلقائية")
                    }
                    appContainer.translationEngine.translateLiveText(
                        rawText = signal.text,
                        mode = TranslationMode.CAPTIONS,
                        sourceApp = appLabel
                    ).collect { }
                }
            }
        }
    }

    private suspend fun restartActiveCapturePipelines() {
        screenCaptureController?.stop()
        speechCaptureController?.stop()

        if (isPaused) {
            appContainer.stateHolder.setServiceStatus(ServiceStatus.PAUSED, "الترجمة متوقفة مؤقتاً")
            return
        }

        val settings = appContainer.preferences.translationSettings.first()
        currentTranslationSettings = settings
        val projection = mediaProjection
        val captionsRecentlyActive = {
            settings.mode == TranslationMode.AUTO_SMART &&
                (System.currentTimeMillis() - lastCaptionTimestampMs) < 6000L
        }

        when (settings.mode) {
            TranslationMode.CAPTIONS -> {
                val enabled = HalaCaptionAccessibilityService.isAccessibilityEnabled(this)
                appContainer.stateHolder.update {
                    it.copy(
                        effectiveSourceDetail = if (enabled) {
                            "بانتظار الترجمة النصية في YouTube / Facebook"
                        } else {
                            "فعّل خدمة إمكانية الوصول لالتقاط ترجمات الفيديو"
                        }
                    )
                }
            }

            TranslationMode.SCREEN_OCR -> {
                if (projection != null) {
                    screenCaptureController?.start(
                        projection = projection,
                        intervalMsProvider = { appContainer.preferences.translationSettings.first().ocrIntervalMs },
                        aiVisionFallbackProvider = { appContainer.preferences.translationSettings.first().aiVisionFallbackEnabled },
                        shouldYieldToCaptions = { false }
                    )
                } else {
                    appContainer.stateHolder.update {
                        it.copy(effectiveSourceDetail = "اسمح بالتقاط الشاشة من لوحة التحكم لمسح النصوص")
                    }
                }
            }

            TranslationMode.LIVE_SPEECH -> {
                speechCaptureController?.start(
                    mediaProjection = projection,
                    preference = settings.audioSource,
                    sourceLanguage = settings.sourceLanguage,
                    shouldYieldToCaptions = { false }
                )
            }

            TranslationMode.AUTO_SMART -> {
                if (projection != null) {
                    screenCaptureController?.start(
                        projection = projection,
                        intervalMsProvider = { appContainer.preferences.translationSettings.first().ocrIntervalMs },
                        aiVisionFallbackProvider = { appContainer.preferences.translationSettings.first().aiVisionFallbackEnabled },
                        shouldYieldToCaptions = captionsRecentlyActive
                    )
                }
                if (speechCaptureController?.hasRecordAudioPermission() == true) {
                    speechCaptureController?.start(
                        mediaProjection = projection,
                        preference = settings.audioSource,
                        sourceLanguage = settings.sourceLanguage,
                        shouldYieldToCaptions = captionsRecentlyActive
                    )
                } else if (projection == null) {
                    appContainer.stateHolder.update {
                        it.copy(effectiveSourceDetail = "الوضع الذكي نشط (الترجمات النصية)")
                    }
                }
            }
        }
        updateNotification()
    }

    private fun togglePauseResume() {
        isPaused = !isPaused
        if (isPaused) {
            screenCaptureController?.stop()
            speechCaptureController?.stop()
            appContainer.stateHolder.setServiceStatus(ServiceStatus.PAUSED, "الترجمة متوقفة مؤقتاً")
        } else {
            appContainer.stateHolder.setServiceStatus(ServiceStatus.RUNNING, "استئناف الترجمة الفورية")
            serviceScope.launch { restartActiveCapturePipelines() }
        }
        updateNotification()
    }

    private fun ensureOverlayAttached() {
        if (overlayView != null) return

        val lifecycleOwner = OverlayLifecycleOwner().apply { onCreate() }
        overlayLifecycleOwner = lifecycleOwner

        val params = createLayoutParams(currentOverlaySettings)
        layoutParams = params

        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val liveState by appContainer.stateHolder.liveState.collectAsState()
                val overlaySettings by appContainer.preferences.overlaySettings.collectAsState(
                    initial = currentOverlaySettings
                )
                val translationSettings by appContainer.preferences.translationSettings.collectAsState(
                    initial = currentTranslationSettings
                )

                HalaLiveTheme {
                    FloatingOverlayContent(
                        liveState = liveState,
                        overlaySettings = overlaySettings,
                        translationSettings = translationSettings,
                        onDragDelta = { dx, dy -> handleDrag(dx, dy) },
                        onResizeDelta = { dw, dh -> handleResize(dw, dh) },
                        onTogglePauseResume = { togglePauseResume() },
                        onToggleShowOriginal = {
                            serviceScope.launch {
                                appContainer.preferences.setShowOriginalText(!overlaySettings.showOriginalText)
                            }
                        },
                        onChangeFontSize = { newSize ->
                            serviceScope.launch {
                                appContainer.preferences.updateOverlayFontSize(newSize)
                            }
                        },
                        onToggleMinimize = {
                            serviceScope.launch {
                                appContainer.preferences.setMinimized(!overlaySettings.isMinimized)
                            }
                        },
                        onHideOverlay = {
                            serviceScope.launch {
                                appContainer.preferences.setHidden(true)
                            }
                        },
                        onCloseService = { stopServiceAndCleanup() },
                        onChangeOpacity = { alpha ->
                            serviceScope.launch {
                                appContainer.preferences.updateOverlayOpacity(alpha)
                            }
                        },
                        onChangeDockMode = { dock ->
                            serviceScope.launch {
                                applyDockMode(dock)
                            }
                        },
                        onChangeMode = { mode ->
                            serviceScope.launch {
                                appContainer.preferences.setMode(mode)
                            }
                        },
                        onChangeWidthDp = { widthDp ->
                            serviceScope.launch {
                                appContainer.preferences.updateOverlaySize(
                                    widthDp = widthDp,
                                    heightDp = overlaySettings.heightDp
                                )
                            }
                        }
                    )
                }
            }
        }

        overlayView = composeView
        runCatching {
            windowManager.addView(composeView, params)
        }.onFailure { e ->
            Log.e(TAG, "Failed adding overlay view", e)
        }
    }

    private fun detachOverlay() {
        val view = overlayView ?: return
        runCatching {
            windowManager.removeView(view)
        }
        overlayLifecycleOwner?.onDestroy()
        overlayLifecycleOwner = null
        overlayView = null
        layoutParams = null
    }

    private fun createLayoutParams(settings: OverlaySettings): WindowManager.LayoutParams {
        val density = resources.displayMetrics.density
        val widthPx = if (settings.isMinimized) {
            (56 * density).roundToInt()
        } else {
            (settings.widthDp * density).roundToInt().coerceAtMost(resources.displayMetrics.widthPixels - 24)
        }
        val heightPx = if (settings.isMinimized) {
            (56 * density).roundToInt()
        } else {
            (settings.heightDp * density).roundToInt()
        }

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        return WindowManager.LayoutParams(
            widthPx,
            heightPx,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = settings.x.coerceIn(0, (resources.displayMetrics.widthPixels - widthPx).coerceAtLeast(0))
            y = computeYForDock(settings, heightPx)
        }
    }

    private fun computeYForDock(settings: OverlaySettings, heightPx: Int): Int {
        val screenH = resources.displayMetrics.heightPixels
        return when (settings.dockMode) {
            OverlayDockMode.TOP -> 96
            OverlayDockMode.BOTTOM -> (screenH - heightPx - 140).coerceAtLeast(96)
            OverlayDockMode.FREE -> settings.y.coerceIn(48, (screenH - heightPx - 48).coerceAtLeast(48))
        }
    }

    private fun updateOverlayLayoutParams(settings: OverlaySettings) {
        val view = overlayView ?: return
        val params = layoutParams ?: return
        if (settings.isHidden) {
            view.visibility = android.view.View.GONE
            return
        } else {
            view.visibility = android.view.View.VISIBLE
        }

        val density = resources.displayMetrics.density
        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels

        val widthPx = if (settings.isMinimized) {
            (56 * density).roundToInt()
        } else {
            (settings.widthDp * density).roundToInt().coerceAtMost((screenW - 24).coerceAtLeast(200))
        }
        val heightPx = if (settings.isMinimized) {
            (56 * density).roundToInt()
        } else {
            (settings.heightDp * density).roundToInt()
        }

        params.width = widthPx
        params.height = heightPx
        params.x = settings.x.coerceIn(0, (screenW - widthPx).coerceAtLeast(0))
        params.y = computeYForDock(settings, heightPx)

        runCatching {
            windowManager.updateViewLayout(view, params)
        }
    }

    private fun handleDrag(dx: Float, dy: Float) {
        val view = overlayView ?: return
        val params = layoutParams ?: return
        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels

        params.x = (params.x + dx.roundToInt()).coerceIn(0, (screenW - params.width).coerceAtLeast(0))
        params.y = (params.y + dy.roundToInt()).coerceIn(36, (screenH - params.height - 36).coerceAtLeast(36))
        runCatching {
            windowManager.updateViewLayout(view, params)
        }
        serviceScope.launch {
            appContainer.preferences.updateOverlayPosition(params.x, params.y, OverlayDockMode.FREE)
        }
    }

    private fun handleResize(dw: Float, dh: Float) {
        val view = overlayView ?: return
        val params = layoutParams ?: return
        val density = resources.displayMetrics.density
        val minW = (220 * density).roundToInt()
        val maxW = (resources.displayMetrics.widthPixels - 24).coerceAtLeast(minW)
        val minH = (96 * density).roundToInt()
        val maxH = (360 * density).roundToInt()

        params.width = (params.width + dw.roundToInt()).coerceIn(minW, maxW)
        params.height = (params.height + dh.roundToInt()).coerceIn(minH, maxH)
        runCatching {
            windowManager.updateViewLayout(view, params)
        }
        val newWidthDp = (params.width / density).roundToInt()
        val newHeightDp = (params.height / density).roundToInt()
        serviceScope.launch {
            appContainer.preferences.updateOverlaySize(newWidthDp, newHeightDp)
        }
    }

    private suspend fun applyDockMode(dock: OverlayDockMode) {
        val screenW = resources.displayMetrics.widthPixels
        val density = resources.displayMetrics.density
        val widthPx = (currentOverlaySettings.widthDp * density).roundToInt()
        val centeredX = ((screenW - widthPx) / 2).coerceAtLeast(12)
        val heightPx = (currentOverlaySettings.heightDp * density).roundToInt()
        val targetY = computeYForDock(currentOverlaySettings.copy(dockMode = dock), heightPx)
        appContainer.preferences.updateOverlayPosition(centeredX, targetY, dock)
    }

    private fun stopServiceAndCleanup() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_description)
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun updateNotification() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            10,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val toggleVisPending = PendingIntent.getService(
            this,
            11,
            Intent(this, FloatingTranslationService::class.java).apply { action = ACTION_TOGGLE_VISIBILITY },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val pausePending = PendingIntent.getService(
            this,
            12,
            Intent(this, FloatingTranslationService::class.java).apply { action = ACTION_TOGGLE_PAUSE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopPending = PendingIntent.getService(
            this,
            13,
            Intent(this, FloatingTranslationService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val title = if (isPaused) {
            getString(R.string.notification_title_paused)
        } else {
            getString(R.string.notification_title_active)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(currentTranslationSettings.mode.arabicLabel)
            .setContentIntent(openPending)
            .setOngoing(true)
            .addAction(0, getString(R.string.notification_action_toggle_overlay), toggleVisPending)
            .addAction(0, getString(R.string.notification_action_pause_resume), pausePending)
            .addAction(0, getString(R.string.notification_action_stop), stopPending)
            .build()
    }

    companion object {
        const val ACTION_START = "com.example.action.START_OVERLAY"
        const val ACTION_STOP = "com.example.action.STOP_OVERLAY"
        const val ACTION_TOGGLE_PAUSE = "com.example.action.TOGGLE_PAUSE"
        const val ACTION_TOGGLE_VISIBILITY = "com.example.action.TOGGLE_VISIBILITY"
        const val ACTION_ATTACH_PROJECTION = "com.example.action.ATTACH_PROJECTION"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        fun startService(context: Context) {
            val intent = Intent(context, FloatingTranslationService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun attachMediaProjection(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, FloatingTranslationService::class.java).apply {
                action = ACTION_ATTACH_PROJECTION
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun toggleVisibility(context: Context) {
            val intent = Intent(context, FloatingTranslationService::class.java).apply {
                action = ACTION_TOGGLE_VISIBILITY
            }
            context.startService(intent)
        }

        fun stopService(context: Context) {
            val intent = Intent(context, FloatingTranslationService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
