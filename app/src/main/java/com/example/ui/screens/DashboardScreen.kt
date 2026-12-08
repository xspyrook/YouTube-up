package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenshotMonitor
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.AiConnectionStatus
import com.example.domain.model.OverlayLiveState
import com.example.domain.model.OverlaySettings
import com.example.domain.model.ServiceStatus
import com.example.domain.model.SupportedLanguage
import com.example.domain.model.TranslationMode
import com.example.domain.model.TranslationSettings
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.PermissionSnapshot
import com.example.ui.viewmodel.SandboxTranslationState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    liveState: OverlayLiveState,
    overlaySettings: OverlaySettings,
    translationSettings: TranslationSettings,
    permissions: PermissionSnapshot,
    sandboxState: SandboxTranslationState,
    onStartOrStopOverlay: () -> Unit,
    onToggleOverlayVisibility: () -> Unit,
    onRequestMediaProjection: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestMicAndNotifPermissions: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onCheckAiConnection: () -> Unit,
    onSelectSourceLanguage: (SupportedLanguage) -> Unit,
    onSelectTargetLanguage: (SupportedLanguage) -> Unit,
    onSelectMode: (TranslationMode) -> Unit,
    onOpenExternalApp: (String) -> Unit,
    onTestTranslation: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isRunning = liveState.serviceStatus == ServiceStatus.RUNNING ||
        liveState.serviceStatus == ServiceStatus.PAUSED
    var testInput by remember {
        mutableStateOf("Honestly, I wasn't expecting this plot twist at the end of the episode!")
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Hero Launch Card with generated artwork + Service & AI Status
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.hala_hero_banner_1796724380947),
                        contentDescription = "خلفية هلا لايف للمترجم الفوري",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        ObsidianBg.copy(alpha = 0.45f),
                                        ObsidianSurface.copy(alpha = 0.96f)
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "هلا لايف — المترجم العائم",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "ترجمة عربية فورية فوق YouTube وFacebook بالذكاء الاصطناعي",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                            StatusPill(
                                label = liveState.serviceStatus.arabicLabel,
                                color = when (liveState.serviceStatus) {
                                    ServiceStatus.RUNNING -> EmeraldSecondary
                                    ServiceStatus.PAUSED -> AmberAccent
                                    ServiceStatus.ERROR -> CoralError
                                    ServiceStatus.STOPPED -> TextSecondary
                                }
                            )
                        }

                        // Primary Launch CTA + Quick Visibility
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = onStartOrStopOverlay,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("start_stop_overlay_button"),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isRunning) CoralError else CyanPrimary,
                                    contentColor = ObsidianBg
                                )
                            ) {
                                Icon(
                                    imageVector = if (isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isRunning) "إيقاف الترجمة العائمة" else "بدء الترجمة العائمة",
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (isRunning) {
                                FilledTonalButton(
                                    onClick = onToggleOverlayVisibility,
                                    modifier = Modifier
                                        .height(52.dp)
                                        .testTag("toggle_overlay_visibility_button"),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Icon(
                                        imageVector = if (overlaySettings.isHidden) {
                                            Icons.Rounded.Visibility
                                        } else {
                                            Icons.Rounded.VisibilityOff
                                        },
                                        contentDescription = "إظهار أو إخفاء الشريط"
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2 & 3. Service Status + Google AI Connection Status Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatusDetailCard(
                    title = "حالة خدمة الترجمة",
                    value = liveState.serviceStatus.arabicLabel,
                    subtitle = liveState.effectiveSourceDetail,
                    accent = if (isRunning) EmeraldSecondary else TextSecondary,
                    icon = Icons.Rounded.Layers,
                    modifier = Modifier.weight(1f)
                )
                StatusDetailCard(
                    title = "حالة Google AI",
                    value = liveState.aiStatus.arabicLabel,
                    subtitle = liveState.errorMessage ?: "Gemini Hydrogen + Lite",
                    accent = when (liveState.aiStatus) {
                        AiConnectionStatus.CONNECTED -> EmeraldSecondary
                        AiConnectionStatus.CONNECTING -> CyanPrimary
                        AiConnectionStatus.OFFLINE, AiConnectionStatus.ERROR -> CoralError
                        AiConnectionStatus.READY -> CyanPrimary
                    },
                    icon = Icons.Rounded.AutoAwesome,
                    trailingAction = {
                        IconButton(
                            onClick = onCheckAiConnection,
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("check_ai_connection_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "فحص اتصال Google AI",
                                tint = CyanPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Permissions & Capture Readiness
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "الصلاحيات والالتقاط",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PermissionBadgeChip(
                            label = "الظهور فوق التطبيقات",
                            granted = permissions.overlayGranted,
                            icon = Icons.Rounded.Layers,
                            testTag = "perm_overlay_chip",
                            onClick = onRequestOverlayPermission
                        )
                        PermissionBadgeChip(
                            label = "التقاط الشاشة والصوت الداخلي",
                            granted = liveState.hasMediaProjection,
                            icon = Icons.Rounded.ScreenshotMonitor,
                            testTag = "perm_projection_chip",
                            onClick = onRequestMediaProjection
                        )
                        PermissionBadgeChip(
                            label = "الميكروفون البديل",
                            granted = permissions.micGranted,
                            icon = Icons.Rounded.Mic,
                            testTag = "perm_mic_chip",
                            onClick = onRequestMicAndNotifPermissions
                        )
                        PermissionBadgeChip(
                            label = "ترجمات YouTube/FB",
                            granted = permissions.accessibilityEnabled,
                            icon = Icons.Rounded.AccessibilityNew,
                            testTag = "perm_accessibility_chip",
                            onClick = onOpenAccessibilitySettings
                        )
                        PermissionBadgeChip(
                            label = "الإشعارات",
                            granted = permissions.notificationGranted,
                            icon = Icons.Rounded.NotificationsActive,
                            testTag = "perm_notif_chip",
                            onClick = onRequestMicAndNotifPermissions
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onOpenExternalApp("com.google.android.youtube") },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("open_youtube_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ObsidianBorder)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OndemandVideo,
                                contentDescription = null,
                                tint = CoralError,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("فتح YouTube", color = TextPrimary)
                        }
                        OutlinedButton(
                            onClick = { onOpenExternalApp("com.facebook.katana") },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("open_facebook_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ObsidianBorder)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                tint = CyanPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("فتح Facebook", color = TextPrimary)
                        }
                    }
                }
            }
        }

        // 4 & 5. Source & Target Languages
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "اللغة المصدر واللغة المستهدفة",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LanguageDropdownBox(
                            label = "اللغة المصدر",
                            selected = translationSettings.sourceLanguage,
                            options = SupportedLanguage.sourceOptions,
                            onSelect = onSelectSourceLanguage,
                            testTag = "source_language_selector",
                            modifier = Modifier.weight(1f)
                        )
                        LanguageDropdownBox(
                            label = "اللغة المستهدفة",
                            selected = translationSettings.targetLanguage,
                            options = SupportedLanguage.targetOptions,
                            onSelect = onSelectTargetLanguage,
                            testTag = "target_language_selector",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 6. Translation Mode Selector
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "وضع الترجمة والتقاط المحتوى",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )

                    TranslationMode.entries.forEach { mode ->
                        val selected = translationSettings.mode == mode
                        val modeIcon = when (mode) {
                            TranslationMode.AUTO_SMART -> Icons.Rounded.AutoAwesome
                            TranslationMode.CAPTIONS -> Icons.Rounded.ClosedCaption
                            TranslationMode.SCREEN_OCR -> Icons.Rounded.ScreenshotMonitor
                            TranslationMode.LIVE_SPEECH -> Icons.Rounded.GraphicEq
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onSelectMode(mode) }
                                .testTag("mode_card_${mode.name.lowercase()}"),
                            color = if (selected) CyanPrimary.copy(alpha = 0.14f) else ObsidianSurfaceElevated,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(
                                1.dp,
                                if (selected) CyanPrimary else ObsidianBorder
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(
                                            if (selected) CyanPrimary.copy(alpha = 0.2f) else ObsidianSurface,
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = modeIcon,
                                        contentDescription = null,
                                        tint = if (selected) CyanPrimary else TextSecondary
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mode.arabicLabel,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (selected) CyanPrimary else TextPrimary
                                    )
                                    Text(
                                        text = mode.description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "محدد",
                                        tint = CyanPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Instant AI Translation Sandbox
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = null,
                            tint = EmeraldSecondary
                        )
                        Text(
                            text = "اختبار فوري لمحرك Google AI",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }

                    OutlinedTextField(
                        value = testInput,
                        onValueChange = { testInput = it },
                        label = { Text("جملة فيديو بأي لغة للاختبار الفوري") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sandbox_input_field"),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanPrimary,
                            unfocusedBorderColor = ObsidianBorder
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onTestTranslation(testInput) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("sandbox_translate_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldSecondary,
                                contentColor = ObsidianBg
                            )
                        ) {
                            Text("ترجمة فورية الآن", fontWeight = FontWeight.Bold)
                        }
                    }

                    AnimatedVisibility(visible = sandboxState !is SandboxTranslationState.Idle) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = ObsidianSurfaceElevated,
                            border = BorderStroke(1.dp, ObsidianBorder)
                        ) {
                            Box(modifier = Modifier.padding(12.dp)) {
                                when (sandboxState) {
                                    is SandboxTranslationState.Loading -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = CyanPrimary
                                            )
                                            Text("جاري الترجمة السياقية عبر Gemini...", color = TextSecondary)
                                        }
                                    }
                                    is SandboxTranslationState.Streaming -> {
                                        Text(
                                            text = sandboxState.partialArabic,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = CyanPrimary
                                        )
                                    }
                                    is SandboxTranslationState.Success -> {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = "اللغة المكتشفة: ${SupportedLanguage.fromCode(sandboxState.detectedLang).arabicName}" +
                                                    if (sandboxState.fromCache) " • من الذاكرة المؤقتة ⚡" else "",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = EmeraldSecondary
                                            )
                                            Text(
                                                text = sandboxState.translated,
                                                style = MaterialTheme.typography.titleLarge,
                                                color = TextPrimary,
                                                modifier = Modifier.testTag("sandbox_result_text")
                                            )
                                        }
                                    }
                                    is SandboxTranslationState.Error -> {
                                        Text(
                                            text = sandboxState.message,
                                            color = CoralError,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                    SandboxTranslationState.Idle -> Unit
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPill(label: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(color, CircleShape)
            )
            Text(
                text = label,
                color = color,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun StatusDetailCard(
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    trailingAction: (@Composable () -> Unit)? = null
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                }
                if (trailingAction != null) {
                    trailingAction()
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 11.sp,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PermissionBadgeChip(
    label: String,
    granted: Boolean,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    FilterChip(
        selected = granted,
        onClick = onClick,
        modifier = Modifier.testTag(testTag),
        leadingIcon = {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
        },
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = EmeraldSecondary.copy(alpha = 0.18f),
            selectedLabelColor = EmeraldSecondary,
            selectedLeadingIconColor = EmeraldSecondary,
            containerColor = ObsidianSurfaceElevated,
            labelColor = TextSecondary
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = granted,
            borderColor = ObsidianBorder,
            selectedBorderColor = EmeraldSecondary.copy(alpha = 0.5f)
        )
    )
}

@Composable
private fun LanguageDropdownBox(
    label: String,
    selected: SupportedLanguage,
    options: List<SupportedLanguage>,
    onSelect: (SupportedLanguage) -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { expanded = true }
                .testTag(testTag),
            shape = RoundedCornerShape(14.dp),
            color = ObsidianSurfaceElevated,
            border = BorderStroke(1.dp, ObsidianBorder)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = selected.arabicName,
                    style = MaterialTheme.typography.titleMedium,
                    color = CyanPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = selected.englishName,
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.sp,
                    color = TextSecondary
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(ObsidianSurfaceElevated)
        ) {
            options.forEach { lang ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "${lang.arabicName} (${lang.englishName})",
                            color = if (lang == selected) CyanPrimary else TextPrimary
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelect(lang)
                    }
                )
            }
        }
    }
}
