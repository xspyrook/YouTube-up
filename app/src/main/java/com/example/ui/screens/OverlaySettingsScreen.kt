package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.OverlayDockMode
import com.example.domain.model.OverlayLiveState
import com.example.domain.model.OverlaySettings
import com.example.domain.model.TranslationMode
import com.example.domain.model.TranslationSettings
import com.example.overlay.FloatingOverlayContent
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun OverlaySettingsScreen(
    overlaySettings: OverlaySettings,
    translationSettings: TranslationSettings,
    liveState: OverlayLiveState,
    onOpacityChange: (Float) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onSizeChange: (Int, Int) -> Unit,
    onDockModeChange: (OverlayDockMode) -> Unit,
    onShowOriginalChange: (Boolean) -> Unit,
    onMinimizedChange: (Boolean) -> Unit,
    onHiddenChange: (Boolean) -> Unit,
    onModeChange: (TranslationMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val previewLiveState = liveState.copy(
        originalText = liveState.originalText.ifBlank {
            "Welcome back! Let's break down how this works in real time."
        },
        translatedText = if (liveState.originalText.isBlank()) {
            "أهلاً بكم مجدداً! دعونا نستعرض كيف يعمل هذا النظام لحظة بلحظة."
        } else {
            liveState.translatedText
        },
        detectedLanguageCode = if (liveState.detectedLanguageCode == "auto") "en" else liveState.detectedLanguageCode
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "إعدادات الشريط العائم",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )
            Text(
                text = "معاينة حية للشريط الأسود الشفاف فوق الفيديو مع خط Cairo",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }

        // Live interactive preview over simulated video canvas
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF0E1D2F), Color(0xFF0A141E), Color(0xFF102A26))
                        ),
                        shape = RoundedCornerShape(22.dp)
                    )
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(overlaySettings.widthDp.coerceIn(220, 340).dp)
                        .height(overlaySettings.heightDp.coerceIn(96, 180).dp)
                ) {
                    FloatingOverlayContent(
                        liveState = previewLiveState,
                        overlaySettings = overlaySettings.copy(isMinimized = false),
                        translationSettings = translationSettings,
                        isPreviewMode = true,
                        onDragDelta = { _, _ -> },
                        onResizeDelta = { _, _ -> },
                        onTogglePauseResume = {},
                        onToggleShowOriginal = { onShowOriginalChange(!overlaySettings.showOriginalText) },
                        onChangeFontSize = onFontSizeChange,
                        onToggleMinimize = { onMinimizedChange(!overlaySettings.isMinimized) },
                        onHideOverlay = { onHiddenChange(true) },
                        onCloseService = {},
                        onChangeOpacity = onOpacityChange,
                        onChangeDockMode = onDockModeChange,
                        onChangeMode = onModeChange,
                        onChangeWidthDp = { newW -> onSizeChange(newW, overlaySettings.heightDp) }
                    )
                }
            }
        }

        // Dimensions & Opacity & Font Size
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SliderSettingRow(
                        label = "درجة الشفافية",
                        valueText = "${(overlaySettings.opacity * 100).roundToInt()}%",
                        value = overlaySettings.opacity,
                        valueRange = 0.35f..0.98f,
                        testTag = "slider_overlay_opacity",
                        onValueChange = onOpacityChange
                    )
                    SliderSettingRow(
                        label = "حجم خط الترجمة العربية",
                        valueText = "${overlaySettings.fontSizeSp.roundToInt()} sp",
                        value = overlaySettings.fontSizeSp,
                        valueRange = 13f..30f,
                        testTag = "slider_overlay_font_size",
                        onValueChange = onFontSizeChange
                    )
                    SliderSettingRow(
                        label = "عرض الشريط العائم",
                        valueText = "${overlaySettings.widthDp} dp",
                        value = overlaySettings.widthDp.toFloat(),
                        valueRange = 220f..500f,
                        testTag = "slider_overlay_width",
                        onValueChange = { w -> onSizeChange(w.roundToInt(), overlaySettings.heightDp) }
                    )
                    SliderSettingRow(
                        label = "ارتفاع الشريط العائم",
                        valueText = "${overlaySettings.heightDp} dp",
                        value = overlaySettings.heightDp.toFloat(),
                        valueRange = 96f..300f,
                        testTag = "slider_overlay_height",
                        onValueChange = { h -> onSizeChange(overlaySettings.widthDp, h.roundToInt()) }
                    )
                }
            }
        }

        // Dock Position & Display Toggles
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "التثبيت والمظهر",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OverlayDockMode.entries.forEach { dock ->
                            FilterChip(
                                selected = overlaySettings.dockMode == dock,
                                onClick = { onDockModeChange(dock) },
                                label = { Text(dock.arabicLabel) },
                                modifier = Modifier.weight(1f),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanPrimary.copy(alpha = 0.2f),
                                    selectedLabelColor = CyanPrimary,
                                    containerColor = ObsidianSurfaceElevated,
                                    labelColor = TextSecondary
                                )
                            )
                        }
                    }

                    SwitchSettingRow(
                        title = "إظهار النص الأصلي بخط صغير",
                        subtitle = "عرض الجملة الأصلية أعلى الترجمة العربية للمقارنة",
                        checked = overlaySettings.showOriginalText,
                        testTag = "switch_show_original",
                        onCheckedChange = onShowOriginalChange
                    )
                    SwitchSettingRow(
                        title = "تصغير الشريط إلى فقاعة",
                        subtitle = "عرض أيقونة عائمة دائرية صغيرة عند عدم الحاجة للنص الكامل",
                        checked = overlaySettings.isMinimized,
                        testTag = "switch_minimized_bubble",
                        onCheckedChange = onMinimizedChange
                    )
                    SwitchSettingRow(
                        title = "إخفاء الشريط مؤقتاً",
                        subtitle = "إخفاء الشريط دون إغلاق خدمة الترجمة في الخلفية",
                        checked = overlaySettings.isHidden,
                        testTag = "switch_hidden_overlay",
                        onCheckedChange = onHiddenChange
                    )
                }
            }
        }
    }
}

@Composable
private fun SliderSettingRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    testTag: String,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
            Text(text = valueText, style = MaterialTheme.typography.labelLarge, color = CyanPrimary)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.testTag(testTag),
            colors = SliderDefaults.colors(
                thumbColor = CyanPrimary,
                activeTrackColor = CyanPrimary,
                inactiveTrackColor = ObsidianBorder
            )
        )
    }
}

@Composable
fun SwitchSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBg,
                checkedTrackColor = EmeraldSecondary,
                uncheckedTrackColor = ObsidianSurfaceElevated
            )
        )
    }
}
