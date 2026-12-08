package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.configureAppCheck
import com.example.domain.model.ServiceStatus
import com.example.overlay.FloatingTranslationService
import com.example.ui.navigation.DashboardRoute
import com.example.ui.navigation.EnginePrivacyRoute
import com.example.ui.navigation.HistoryRoute
import com.example.ui.navigation.OverlaySettingsRoute
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EnginePrivacyScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.OverlaySettingsScreen
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.HalaLiveTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.HalaMainViewModel

private data class TopNavItem<T : Any>(
    val route: T,
    val label: String,
    val icon: ImageVector
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            HalaLiveTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    HalaLiveAppRoot()
                }
            }
        }
    }
}

@Composable
private fun HalaLiveAppRoot(
    viewModel: HalaMainViewModel = viewModel()
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val liveState by viewModel.liveState.collectAsStateWithLifecycle()
    val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
    val translationSettings by viewModel.translationSettings.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val sandboxState by viewModel.sandboxState.collectAsStateWithLifecycle()
    val historyRecords by viewModel.historyRecords.collectAsStateWithLifecycle()
    val historyQuery by viewModel.historyQuery.collectAsStateWithLifecycle()
    val dataStats by viewModel.dataUsageStats.collectAsStateWithLifecycle()
    val cacheCount by viewModel.cacheCount.collectAsStateWithLifecycle()

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshPermissions(context)
        if (Settings.canDrawOverlays(context)) {
            FloatingTranslationService.startService(context)
        }
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            if (Settings.canDrawOverlays(context)) {
                FloatingTranslationService.attachMediaProjection(context, result.resultCode, result.data!!)
                Toast.makeText(context, "تم تفعيل التقاط الشاشة والصوت الداخلي", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "فعّل صلاحية الظهور فوق التطبيقات أولاً", Toast.LENGTH_SHORT).show()
            }
        }
        viewModel.refreshPermissions(context)
    }

    val runtimePermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissions(context)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions(context)
    }

    val requestRuntimePermissions: () -> Unit = {
        val permsToRequest = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (permsToRequest.isNotEmpty()) {
            runtimePermissionsLauncher.launch(permsToRequest.toTypedArray())
        } else {
            Toast.makeText(context, "صلاحيات الميكروفون والإشعارات مفعّلة بالفعل", Toast.LENGTH_SHORT).show()
        }
    }

    val requestOverlayPermission: () -> Unit = {
        if (!Settings.canDrawOverlays(context)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
            overlayPermissionLauncher.launch(intent)
        } else {
            Toast.makeText(context, "صلاحية الظهور فوق التطبيقات مفعّلة", Toast.LENGTH_SHORT).show()
        }
    }

    val requestMediaProjection: () -> Unit = {
        if (!Settings.canDrawOverlays(context)) {
            requestOverlayPermission()
        } else {
            val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
        }
    }

    val startOrStopOverlay: () -> Unit = {
        val isRunning = liveState.serviceStatus == ServiceStatus.RUNNING ||
            liveState.serviceStatus == ServiceStatus.PAUSED
        if (isRunning) {
            FloatingTranslationService.stopService(context)
        } else {
            if (!Settings.canDrawOverlays(context)) {
                requestOverlayPermission()
            } else {
                FloatingTranslationService.startService(context)
            }
        }
    }

    val navItems = listOf(
        TopNavItem(DashboardRoute, "التحكم", Icons.Rounded.Dashboard),
        TopNavItem(HistoryRoute, "السجل", Icons.Rounded.History),
        TopNavItem(OverlaySettingsRoute, "الشريط", Icons.Rounded.Layers),
        TopNavItem(EnginePrivacyRoute, "الجودة", Icons.Rounded.Tune)
    )

    val navigateTo: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        navItems.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(item.route) },
                                icon = {
                                    Icon(imageVector = item.icon, contentDescription = item.label)
                                },
                                label = { Text(item.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CyanPrimary,
                                    selectedTextColor = CyanPrimary,
                                    indicatorColor = CyanPrimary.copy(alpha = 0.16f),
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = ObsidianSurface) {
                        navItems.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(item.route) },
                                icon = {
                                    Icon(imageVector = item.icon, contentDescription = item.label)
                                },
                                label = { Text(item.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CyanPrimary,
                                    selectedTextColor = CyanPrimary,
                                    indicatorColor = CyanPrimary.copy(alpha = 0.16f),
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = DashboardRoute,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                    ) {
                        composable<DashboardRoute> {
                            DashboardScreen(
                                liveState = liveState,
                                overlaySettings = overlaySettings,
                                translationSettings = translationSettings,
                                permissions = permissions,
                                sandboxState = sandboxState,
                                onStartOrStopOverlay = startOrStopOverlay,
                                onToggleOverlayVisibility = {
                                    FloatingTranslationService.toggleVisibility(context)
                                },
                                onRequestMediaProjection = requestMediaProjection,
                                onRequestOverlayPermission = requestOverlayPermission,
                                onRequestMicAndNotifPermissions = requestRuntimePermissions,
                                onOpenAccessibilitySettings = {
                                    context.startActivity(
                                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                        }
                                    )
                                },
                                onCheckAiConnection = { viewModel.checkAiConnection() },
                                onSelectSourceLanguage = { viewModel.setSourceLanguage(it) },
                                onSelectTargetLanguage = { viewModel.setTargetLanguage(it) },
                                onSelectMode = { viewModel.setMode(it) },
                                onOpenExternalApp = { pkg ->
                                    if (Settings.canDrawOverlays(context) &&
                                        liveState.serviceStatus == ServiceStatus.STOPPED
                                    ) {
                                        FloatingTranslationService.startService(context)
                                    }
                                    val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
                                    if (launchIntent != null) {
                                        context.startActivity(launchIntent)
                                    } else {
                                        val webUrl = if (pkg.contains("youtube")) {
                                            "https://m.youtube.com"
                                        } else {
                                            "https://m.facebook.com"
                                        }
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(webUrl))
                                        )
                                    }
                                },
                                onTestTranslation = { viewModel.translateSampleText(it) }
                            )
                        }

                        composable<HistoryRoute> {
                            HistoryScreen(
                                records = historyRecords,
                                searchQuery = historyQuery,
                                onSearchChange = { viewModel.setHistoryQuery(it) },
                                onDeleteItem = { viewModel.deleteHistoryItem(it) },
                                onClearAll = { viewModel.clearAllHistory() }
                            )
                        }

                        composable<OverlaySettingsRoute> {
                            OverlaySettingsScreen(
                                overlaySettings = overlaySettings,
                                translationSettings = translationSettings,
                                liveState = liveState,
                                onOpacityChange = { viewModel.setOverlayOpacity(it) },
                                onFontSizeChange = { viewModel.setOverlayFontSize(it) },
                                onSizeChange = { w, h -> viewModel.setOverlaySize(w, h) },
                                onDockModeChange = { viewModel.setOverlayDockMode(it) },
                                onShowOriginalChange = { viewModel.setShowOriginalText(it) },
                                onMinimizedChange = { viewModel.setOverlayMinimized(it) },
                                onHiddenChange = { viewModel.setOverlayHidden(it) },
                                onModeChange = { viewModel.setMode(it) }
                            )
                        }

                        composable<EnginePrivacyRoute> {
                            EnginePrivacyScreen(
                                translationSettings = translationSettings,
                                dataStats = dataStats,
                                cacheCount = cacheCount,
                                onSelectQuality = { viewModel.setQuality(it) },
                                onSelectAudioSource = { viewModel.setAudioSource(it) },
                                onDataSaverChange = { viewModel.setDataSaver(it) },
                                onPreserveContextChange = { viewModel.setPreserveContext(it) },
                                onCorrectSpeechErrorsChange = { viewModel.setCorrectSpeechErrors(it) },
                                onOcrIntervalChange = { viewModel.setOcrIntervalMs(it) },
                                onAiVisionFallbackChange = { viewModel.setAiVisionFallback(it) },
                                onClearCache = { viewModel.clearCache() },
                                onResetStats = { viewModel.resetDataStats() }
                            )
                        }
                    }
                }
            }
        }
    }
}
