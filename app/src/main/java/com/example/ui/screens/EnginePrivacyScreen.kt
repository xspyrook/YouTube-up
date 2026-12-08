package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.AudioSourcePreference
import com.example.domain.model.DataUsageStats
import com.example.domain.model.TranslationQuality
import com.example.domain.model.TranslationSettings
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun EnginePrivacyScreen(
    translationSettings: TranslationSettings,
    dataStats: DataUsageStats,
    cacheCount: Int,
    onSelectQuality: (TranslationQuality) -> Unit,
    onSelectAudioSource: (AudioSourcePreference) -> Unit,
    onDataSaverChange: (Boolean) -> Unit,
    onPreserveContextChange: (Boolean) -> Unit,
    onCorrectSpeechErrorsChange: (Boolean) -> Unit,
    onOcrIntervalChange: (Long) -> Unit,
    onAiVisionFallbackChange: (Boolean) -> Unit,
    onClearCache: () -> Unit,
    onResetStats: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "جودة الترجمة وإدارة البيانات",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )
            Text(
                text = "إعدادات ذكاء Google Gemini، استهلاك الشبكة، وحماية الخصوصية",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }

        // 9. Translation Quality & AI Settings
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Psychology,
                            contentDescription = null,
                            tint = CyanPrimary
                        )
                        Text(
                            text = "إعدادات جودة الترجمة (Google AI)",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }

                    TranslationQuality.entries.forEach { quality ->
                        val selected = translationSettings.quality == quality
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelectQuality(quality) }
                                .testTag("quality_option_${quality.name.lowercase()}"),
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) CyanPrimary.copy(alpha = 0.14f) else ObsidianSurfaceElevated,
                            border = BorderStroke(1.dp, if (selected) CyanPrimary else ObsidianBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = quality.arabicLabel,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (selected) CyanPrimary else TextPrimary
                                    )
                                    Text(
                                        text = quality.description,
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

                    SwitchSettingRow(
                        title = "الاحتفاظ بسياق الفيديو والمحادثة",
                        subtitle = "ربط الجمل المتتالية لفهم الضمائر والتعبيرات الاصطلاحية بدقة",
                        checked = translationSettings.preserveContext,
                        testTag = "switch_preserve_context",
                        onCheckedChange = onPreserveContextChange
                    )

                    SwitchSettingRow(
                        title = "تصحيح أخطاء التعرف الصوتي تلقائياً",
                        subtitle = "إصلاح الكلمات الملتبسة من الميكروفون أو OCR قبل الترجمة",
                        checked = translationSettings.correctSpeechErrors,
                        testTag = "switch_correct_speech",
                        onCheckedChange = onCorrectSpeechErrorsChange
                    )
                }
            }
        }

        // Audio Source & Screen OCR Tuning
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "مصدر الصوت ومسح الشاشة",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )

                    AudioSourcePreference.entries.forEach { src ->
                        val selected = translationSettings.audioSource == src
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectAudioSource(src) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) EmeraldSecondary.copy(alpha = 0.14f) else ObsidianSurfaceElevated,
                            border = BorderStroke(1.dp, if (selected) EmeraldSecondary else ObsidianBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = src.arabicLabel,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (selected) EmeraldSecondary else TextPrimary
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "محدد",
                                        tint = EmeraldSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("سرعة فحص نصوص الشاشة", color = TextPrimary)
                            Text(
                                "${(translationSettings.ocrIntervalMs / 1000f)} ثانية",
                                color = CyanPrimary
                            )
                        }
                        Slider(
                            value = translationSettings.ocrIntervalMs.toFloat(),
                            onValueChange = { onOcrIntervalChange(it.roundToInt().toLong()) },
                            valueRange = 800f..3500f,
                            colors = SliderDefaults.colors(
                                thumbColor = CyanPrimary,
                                activeTrackColor = CyanPrimary
                            )
                        )
                    }

                    SwitchSettingRow(
                        title = "التعرف الذكي بالرؤية للنصوص غير اللاتينية",
                        subtitle = "إرسال شريط الترجمة فقط إلى Gemini Vision عند تعذر قراءة الخطوط المدمجة محلياً (مثل الروسية واليابانية)",
                        checked = translationSettings.aiVisionFallbackEnabled,
                        testTag = "switch_ai_vision_fallback",
                        onCheckedChange = onAiVisionFallbackChange
                    )
                }
            }
        }

        // 10. Data Usage Management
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DataSaverOn,
                            contentDescription = null,
                            tint = AmberAccent
                        )
                        Text(
                            text = "إدارة استهلاك البيانات والذاكرة المؤقتة",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatMiniTile(
                            label = "الترجمات الكلية",
                            value = "${dataStats.totalTranslations}",
                            color = CyanPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        StatMiniTile(
                            label = "من الذاكرة المؤقتة",
                            value = "${dataStats.cacheHits} ($cacheCount)",
                            color = EmeraldSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        StatMiniTile(
                            label = "البيانات المرسلة",
                            value = "${(dataStats.estimatedBytesSent / 1024L)} KB",
                            color = AmberAccent,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    SwitchSettingRow(
                        title = "وضع توفير البيانات",
                        subtitle = "استخدام نموذج Gemini Flash-Lite وتقليل وتيرة مسح الشاشة مع الاعتماد الأكبر على Cache",
                        checked = translationSettings.dataSaverEnabled,
                        testTag = "switch_data_saver",
                        onCheckedChange = onDataSaverChange
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onClearCache,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("clear_cache_button"),
                            border = BorderStroke(1.dp, ObsidianBorder),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Cached,
                                contentDescription = null,
                                tint = CyanPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("مسح الذاكرة المؤقتة", color = TextPrimary)
                        }
                        OutlinedButton(
                            onClick = onResetStats,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("reset_stats_button"),
                            border = BorderStroke(1.dp, ObsidianBorder),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("تصفير العدادات", color = TextSecondary)
                        }
                    }
                }
            }
        }

        // 9. Security & Privacy Transparency
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                border = BorderStroke(1.dp, EmeraldSecondary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = EmeraldSecondary
                        )
                        Text(
                            text = "الأمان وحماية الخصوصية",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    PrivacyBullet("لا يتم حفظ أي تسجيلات صوتية على ذاكرة الجهاز افتراضياً؛ تُعالج المقاطع مؤقتاً في الذاكرة ثم تُحذف فوراً.")
                    PrivacyBullet("استخراج النصوص من الشاشة يتم محلياً عبر ML Kit ولا تُرسل لقطات الشاشة إلى Google AI إلا إذا فعّلت خيار الرؤية الذكية.")
                    PrivacyBullet("خدمة إمكانية الوصول تتجاهل تلقائياً حقول كلمات المرور ومربعات الكتابة ولا تسجل أي بيانات حساسة.")
                    PrivacyBullet("تُرسل النصوص أو المقاطع الملتقطة فقط عند تشغيل الترجمة عبر اتصال مشفر ومؤمن بواسطة Firebase App Check دون تضمين مفاتيح API داخل APK.")
                }
            }
        }
    }
}

@Composable
private fun StatMiniTile(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = ObsidianSurfaceElevated,
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            Text(text = value, style = MaterialTheme.typography.titleMedium, color = color)
        }
    }
}

@Composable
private fun PrivacyBullet(text: String) {
    Text(
        text = "• $text",
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary
    )
}
