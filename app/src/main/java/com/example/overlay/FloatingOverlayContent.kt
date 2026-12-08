package com.example.overlay

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.AiConnectionStatus
import com.example.domain.model.OverlayDockMode
import com.example.domain.model.OverlayLiveState
import com.example.domain.model.OverlaySettings
import com.example.domain.model.ServiceStatus
import com.example.domain.model.SupportedLanguage
import com.example.domain.model.TranslationMode
import com.example.domain.model.TranslationSettings
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.OverlayBlackBase
import com.example.ui.theme.OverlayGlassBorder
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FloatingOverlayContent(
    liveState: OverlayLiveState,
    overlaySettings: OverlaySettings,
    translationSettings: TranslationSettings,
    isPreviewMode: Boolean = false,
    onDragDelta: (Float, Float) -> Unit,
    onResizeDelta: (Float, Float) -> Unit,
    onTogglePauseResume: () -> Unit,
    onToggleShowOriginal: () -> Unit,
    onChangeFontSize: (Float) -> Unit,
    onToggleMinimize: () -> Unit,
    onHideOverlay: () -> Unit,
    onCloseService: () -> Unit,
    onChangeOpacity: (Float) -> Unit,
    onChangeDockMode: (OverlayDockMode) -> Unit,
    onChangeMode: (TranslationMode) -> Unit,
    onChangeWidthDp: (Int) -> Unit
) {
    var showQuickSettings by remember { mutableStateOf(false) }

    if (overlaySettings.isMinimized) {
        MinimizedFloatingBubble(
            isPaused = liveState.serviceStatus == ServiceStatus.PAUSED,
            isTranslating = liveState.isTranslating,
            onDragDelta = onDragDelta,
            onExpand = onToggleMinimize
        )
        return
    }

    val statusDotColor by animateColorAsState(
        targetValue = when {
            liveState.serviceStatus == ServiceStatus.PAUSED -> AmberAccent
            liveState.aiStatus == AiConnectionStatus.OFFLINE ||
                liveState.aiStatus == AiConnectionStatus.ERROR -> CoralError
            liveState.isTranslating -> CyanPrimary
            else -> EmeraldSecondary
        },
        label = "statusDotColor"
    )

    val pulseTransition = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    val cardBg = OverlayBlackBase.copy(alpha = overlaySettings.opacity.coerceIn(0.35f, 0.98f))
    val glassGradient = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF141B29).copy(alpha = (overlaySettings.opacity * 0.95f).coerceIn(0.35f, 0.96f)),
            cardBg
        )
    )

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(20.dp))
                .background(glassGradient)
                .border(
                    BorderStroke(
                        width = 1.dp,
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                CyanPrimary.copy(alpha = 0.45f),
                                OverlayGlassBorder.copy(alpha = 0.7f),
                                EmeraldSecondary.copy(alpha = 0.35f)
                            )
                        )
                    ),
                    shape = RoundedCornerShape(20.dp)
                ),
            color = Color.Transparent,
            shape = RoundedCornerShape(20.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    // Header control bar (also acts as drag handle)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(Unit) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    onDragDelta(dragAmount.x, dragAmount.y)
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DragIndicator,
                                contentDescription = stringResource(R.string.overlay_content_description_drag),
                                tint = TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .alpha(if (liveState.isTranslating) pulseAlpha else 1f)
                                    .background(statusDotColor, CircleShape)
                            )
                            val detectedLabel = SupportedLanguage.fromCode(liveState.detectedLanguageCode)
                            val langText = if (detectedLabel == SupportedLanguage.AUTO) {
                                "AUTO → AR"
                            } else {
                                "${detectedLabel.code.uppercase()} → ${translationSettings.targetLanguage.code.uppercase()}"
                            }
                            Text(
                                text = langText,
                                color = CyanPrimary,
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                            if (liveState.isFromCache) {
                                Text(
                                    text = "⚡",
                                    color = AmberAccent,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            OverlayActionIcon(
                                icon = if (liveState.serviceStatus == ServiceStatus.PAUSED) {
                                    Icons.Rounded.PlayArrow
                                } else {
                                    Icons.Rounded.Pause
                                },
                                contentDescription = "إيقاف أو استئناف الترجمة",
                                tint = if (liveState.serviceStatus == ServiceStatus.PAUSED) AmberAccent else TextPrimary,
                                testTag = "overlay_pause_resume_btn",
                                onClick = onTogglePauseResume
                            )
                            OverlayActionIcon(
                                icon = if (overlaySettings.showOriginalText) {
                                    Icons.Rounded.Visibility
                                } else {
                                    Icons.Rounded.VisibilityOff
                                },
                                contentDescription = "إظهار أو إخفاء النص الأصلي",
                                tint = if (overlaySettings.showOriginalText) CyanPrimary else TextSecondary,
                                testTag = "overlay_toggle_original_btn",
                                onClick = onToggleShowOriginal
                            )
                            OverlayActionIcon(
                                icon = Icons.Rounded.TextDecrease,
                                contentDescription = "تصغير الخط",
                                testTag = "overlay_font_dec_btn",
                                onClick = { onChangeFontSize(overlaySettings.fontSizeSp - 2f) }
                            )
                            OverlayActionIcon(
                                icon = Icons.Rounded.TextIncrease,
                                contentDescription = "تكبير الخط",
                                testTag = "overlay_font_inc_btn",
                                onClick = { onChangeFontSize(overlaySettings.fontSizeSp + 2f) }
                            )
                            OverlayActionIcon(
                                icon = Icons.Rounded.Settings,
                                contentDescription = "الإعدادات السريعة",
                                tint = if (showQuickSettings) CyanPrimary else TextPrimary,
                                testTag = "overlay_quick_settings_btn",
                                onClick = { showQuickSettings = !showQuickSettings }
                            )
                            OverlayActionIcon(
                                icon = Icons.Rounded.FullscreenExit,
                                contentDescription = "تصغير إلى فقاعة",
                                testTag = "overlay_minimize_btn",
                                onClick = onToggleMinimize
                            )
                            if (!isPreviewMode) {
                                OverlayActionIcon(
                                    icon = Icons.Rounded.Close,
                                    contentDescription = "إغلاق شريط الترجمة",
                                    tint = CoralError,
                                    testTag = "overlay_close_btn",
                                    onClick = onCloseService
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    if (showQuickSettings) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "الإعدادات السريعة (${liveState.effectiveSourceDetail})",
                                color = TextSecondary,
                                fontFamily = CairoFontFamily,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                TranslationMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = translationSettings.mode == mode,
                                        onClick = { onChangeMode(mode) },
                                        label = {
                                            Text(
                                                text = mode.shortLabel,
                                                fontFamily = CairoFontFamily,
                                                fontSize = 11.sp
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CyanPrimary.copy(alpha = 0.22f),
                                            selectedLabelColor = CyanPrimary
                                        )
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "الشفافية",
                                    color = TextSecondary,
                                    fontFamily = CairoFontFamily,
                                    fontSize = 11.sp
                                )
                                Slider(
                                    value = overlaySettings.opacity,
                                    onValueChange = onChangeOpacity,
                                    valueRange = 0.40f..0.98f,
                                    modifier = Modifier.weight(1f),
                                    colors = SliderDefaults.colors(
                                        thumbColor = CyanPrimary,
                                        activeTrackColor = CyanPrimary
                                    )
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                QuickChipButton(
                                    label = "أعلى",
                                    icon = Icons.Rounded.VerticalAlignTop,
                                    selected = overlaySettings.dockMode == OverlayDockMode.TOP,
                                    onClick = { onChangeDockMode(OverlayDockMode.TOP) }
                                )
                                QuickChipButton(
                                    label = "أسفل",
                                    icon = Icons.Rounded.VerticalAlignBottom,
                                    selected = overlaySettings.dockMode == OverlayDockMode.BOTTOM,
                                    onClick = { onChangeDockMode(OverlayDockMode.BOTTOM) }
                                )
                                QuickChipButton(
                                    label = "ضيق",
                                    selected = overlaySettings.widthDp <= 290,
                                    onClick = { onChangeWidthDp(275) }
                                )
                                QuickChipButton(
                                    label = "عريض",
                                    selected = overlaySettings.widthDp >= 360,
                                    onClick = { onChangeWidthDp(375) }
                                )
                                if (!isPreviewMode) {
                                    QuickChipButton(
                                        label = "إخفاء",
                                        selected = false,
                                        onClick = onHideOverlay
                                    )
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.Center
                        ) {
                            AnimatedVisibility(
                                visible = overlaySettings.showOriginalText && liveState.originalText.isNotBlank()
                            ) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = liveState.originalText,
                                        color = TextSecondary,
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = (overlaySettings.fontSizeSp * 0.68f).coerceIn(10f, 16f).sp,
                                        lineHeight = (overlaySettings.fontSizeSp * 0.9f).sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 4.dp)
                                    )
                                }
                            }

                            val displayArabic = when {
                                liveState.errorMessage != null && liveState.translatedText.isBlank() ->
                                    liveState.errorMessage
                                liveState.serviceStatus == ServiceStatus.PAUSED ->
                                    "الترجمة متوقفة مؤقتاً — اضغط تشغيل للاستمرار"
                                else -> liveState.translatedText
                            }

                            Text(
                                text = displayArabic,
                                color = if (liveState.errorMessage != null && liveState.translatedText.isBlank()) {
                                    CoralError
                                } else {
                                    TextPrimary
                                },
                                fontFamily = CairoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = overlaySettings.fontSizeSp.sp,
                                lineHeight = (overlaySettings.fontSizeSp * 1.38f).sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("overlay_translated_text")
                            )
                        }
                    }
                }

                // Bottom corner resize handle
                if (!isPreviewMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(22.dp)
                            .pointerInput(Unit) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    onResizeDelta(dragAmount.x, dragAmount.y)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInFull,
                            contentDescription = stringResource(R.string.overlay_content_description_resize),
                            tint = CyanPrimary.copy(alpha = 0.65f),
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MinimizedFloatingBubble(
    isPaused: Boolean,
    isTranslating: Boolean,
    onDragDelta: (Float, Float) -> Unit,
    onExpand: () -> Unit
) {
    val borderColor = when {
        isPaused -> AmberAccent
        isTranslating -> CyanPrimary
        else -> EmeraldSecondary
    }
    Surface(
        modifier = Modifier
            .size(56.dp)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDragDelta(dragAmount.x, dragAmount.y)
                }
            }
            .clickable(onClick = onExpand)
            .testTag("overlay_minimized_bubble"),
        shape = CircleShape,
        color = OverlayBlackBase.copy(alpha = 0.92f),
        border = BorderStroke(2.dp, borderColor),
        shadowElevation = 8.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.Translate,
                contentDescription = "توسيع شريط الترجمة",
                tint = CyanPrimary,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

@Composable
private fun OverlayActionIcon(
    icon: ImageVector,
    contentDescription: String,
    tint: Color = TextPrimary,
    testTag: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(30.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
private fun QuickChipButton(
    label: String,
    icon: ImageVector? = null,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) CyanPrimary.copy(alpha = 0.22f) else Color(0xFF1A2333),
        border = BorderStroke(
            1.dp,
            if (selected) CyanPrimary else OverlayGlassBorder
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) CyanPrimary else TextSecondary,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = label,
                color = if (selected) CyanPrimary else TextPrimary,
                fontFamily = CairoFontFamily,
                fontSize = 11.sp
            )
        }
    }
}
