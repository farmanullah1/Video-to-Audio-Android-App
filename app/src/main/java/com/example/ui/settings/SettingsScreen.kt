package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.AudioRepository
import com.example.domain.OutputFormat
import com.example.domain.Preset
import com.example.domain.StorageStats
import com.example.engine.CapabilityProber
import com.example.engine.EngineRouter
import com.example.naming.NamingEngine
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.SecondaryButton
import com.example.ui.components.StudioScreenHeader
import com.example.ui.components.StudioSwitch
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    appearanceMode: AppearanceMode,
    reduceTransparency: Boolean,
    defaultPreset: Preset,
    defaultFormat: OutputFormat,
    namingTemplate: String,
    storageStats: StorageStats,
    bottomClearance: Dp,
    onAppearanceChange: (AppearanceMode) -> Unit,
    onReduceTransparencyChange: (Boolean) -> Unit,
    onDefaultPresetChange: (Preset) -> Unit,
    onDefaultFormatChange: (OutputFormat) -> Unit,
    onNamingTemplateChange: (String) -> Unit,
    onClearTempCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    var templateText by remember(namingTemplate) { mutableStateOf(namingTemplate) }

    val namingPreview = remember(templateText, defaultFormat) {
        NamingEngine.applyTemplate(
            template = templateText.ifBlank { NamingEngine.DEFAULT_TEMPLATE },
            sourceName = "VID_20250412_Concert.mp4",
            format = defaultFormat.ext.ifBlank { "m4a" },
            title = "Live Encore",
            artist = "Studio"
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Studio.screenPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = bottomClearance + 24.dp)
    ) {
        item {
            StudioScreenHeader(
                title = "Settings",
                subtitle = "Theme, conversion defaults & device storage"
            )
        }

        // Appearance Mode
        item {
            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Palette, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                        Text(text = "APPEARANCE & THEME", style = StudioType.sectionLabel, color = c.labelSecondary)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            AppearanceMode.SYSTEM to "System",
                            AppearanceMode.LIGHT to "Pure White",
                            AppearanceMode.DARK to "OLED Black"
                        ).forEach { (mode, label) ->
                            val active = mode == appearanceMode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 42.dp)
                                    .clip(Studio.pill)
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                    .clickable { onAppearanceChange(mode) }
                                    .padding(vertical = 10.dp)
                                    .testTag("appearance_${mode.name}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = StudioType.caption,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) Color.White else c.label
                                )
                            }
                        }
                    }

                    Hairline()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(text = "Reduce Transparency", style = StudioType.body, color = c.label)
                            Text(text = "Use solid surfaces instead of glass blur", style = StudioType.caption, color = c.labelSecondary)
                        }
                        StudioSwitch(
                            checked = reduceTransparency,
                            onCheckedChange = onReduceTransparencyChange
                        )
                    }
                }
            }
        }

        // Default Preset & Default Output Format
        item {
            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Tune, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                        Text(text = "DEFAULT CONVERSION PRESET", style = StudioType.sectionLabel, color = c.labelSecondary)
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Preset.entries.forEach { p ->
                            val active = p == defaultPreset
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 38.dp)
                                    .clip(Studio.pill)
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                    .clickable { onDefaultPresetChange(p) }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                    .testTag("settings_preset_${p.name}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = p.label,
                                    style = StudioType.caption,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) Color.White else c.label
                                )
                            }
                        }
                    }

                    Hairline()

                    Text(text = "DEFAULT OUTPUT FORMAT", style = StudioType.sectionLabel, color = c.labelSecondary)

                    val capsForFormats = remember { CapabilityProber.probe() }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutputFormat.entries.forEach { fmt ->
                            val active = fmt == defaultFormat
                            val isFallback = EngineRouter.isFallbackToM4a(fmt, capsForFormats)
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 38.dp)
                                    .clip(Studio.pill)
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                    .clickable { onDefaultFormatChange(fmt) }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                    .testTag("settings_format_${fmt.name}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isFallback) "${fmt.label}*" else fmt.label,
                                    style = StudioType.caption,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) Color.White else c.label
                                )
                            }
                        }
                    }
                    if (EngineRouter.isFallbackToM4a(defaultFormat, capsForFormats)) {
                        Text(
                            text = "*Device lacks native ${defaultFormat.name} encoder — automatically saves M4A (AAC).",
                            style = StudioType.caption,
                            color = c.warning
                        )
                    }
                }
            }
        }

        // File Naming Template + Live Preview
        item {
            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(text = "FILE NAMING TEMPLATE", style = StudioType.sectionLabel, color = c.labelSecondary)
                    OutlinedTextField(
                        value = templateText,
                        onValueChange = {
                            templateText = it
                            onNamingTemplateChange(it)
                        },
                        label = { Text("Template Pattern") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = studioTextFieldColors()
                    )
                    Text(
                        text = "Preview: $namingPreview",
                        style = StudioType.mono,
                        color = c.accent
                    )
                    Text(
                        text = "Tags: {source_name_clean}, {date}, {format}, {title}, {artist}",
                        style = StudioType.caption,
                        color = c.labelSecondary
                    )
                }
            }
        }

        // Storage Usage Breakdown
        item {
            val totalAppBytes = (storageStats.libraryBytes + storageStats.cacheBytes).coerceAtLeast(1L)
            val libraryShare = (storageStats.libraryBytes.toFloat() / totalAppBytes.toFloat()).coerceIn(0f, 1f)

            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Storage, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                        Text(text = "STORAGE BREAKDOWN", style = StudioType.sectionLabel, color = c.labelSecondary)
                    }

                    // Visual Storage Bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(Studio.pill)
                            .background(c.surfaceHighlight)
                    ) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            if (storageStats.libraryBytes > 0L) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .weight(libraryShare.coerceAtLeast(0.05f))
                                        .background(c.accent)
                                )
                            }
                            if (storageStats.cacheBytes > 0L) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .weight((1f - libraryShare).coerceAtLeast(0.05f))
                                        .background(c.warning)
                                )
                            }
                        }
                    }

                    StorageMetricRow(
                        label = "Audio Library (${storageStats.trackCount} tracks)",
                        value = AudioRepository.formatFileSize(storageStats.libraryBytes),
                        accent = c.accent
                    )
                    Hairline()
                    StorageMetricRow(
                        label = "Temporary Cache & Samples",
                        value = AudioRepository.formatFileSize(storageStats.cacheBytes),
                        accent = c.warning
                    )
                    Hairline()
                    StorageMetricRow(
                        label = "Device Free Space",
                        value = AudioRepository.formatFileSize(storageStats.availableBytes),
                        accent = c.labelSecondary
                    )

                    SecondaryButton(
                        text = "Clear Temporary Cache",
                        icon = Icons.Default.DeleteSweep,
                        danger = true,
                        onClick = onClearTempCache,
                        modifier = Modifier.testTag("clear_cache_button")
                    )
                }
            }
        }

        // Hardware Codecs
        item {
            val probe = remember { CapabilityProber.probe() }
            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Memory, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                        Text(text = "ON-DEVICE HARDWARE CODECS", style = StudioType.sectionLabel, color = c.labelSecondary)
                    }

                    CodecRow("Original Stream Copy", "Lossless Demux")
                    Hairline()
                    CodecRow("PCM WAV Engine", "16-bit RIFF/WAVE")
                    Hairline()
                    CodecRow("M4A / AAC Encoder", if (probe.hasAac) "Hardware Accelerated" else "Software Fallback")
                    Hairline()
                    CodecRow("MP3 Output", if (probe.hasMp3) "Native Encoder" else "M4A / AAC Fallback")
                    Hairline()
                    CodecRow("FLAC Output", if (probe.hasFlac) "Native Lossless Stream" else "M4A / AAC Fallback")
                    Hairline()
                    CodecRow("OGG / Opus Output", if (probe.hasOpus) "Available (API 29+)" else "M4A / AAC Fallback")
                    Hairline()
                    CodecRow(
                        "System Audio Codecs",
                        "${probe.hardwareEncoderCount} HW • ${probe.softwareEncoderCount} SW Encoders • ${probe.decoderCount} Decoders"
                    )
                }
            }
        }

        // Privacy Guarantee
        item {
            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Lock, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                        Text(text = "PRIVACY & SECURITY", style = StudioType.sectionLabel, color = c.labelSecondary)
                    }

                    PrivacyPoint("100% On-Device Processing", "Audio never leaves your phone")
                    Hairline()
                    PrivacyPoint("Zero Cloud Uploads", "No telemetry, tracking, or accounts")
                    Hairline()
                    PrivacyPoint("Non-Destructive Source Handling", "Original videos remain untouched")
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(text = "Video to Audio Tool v2.0", style = StudioType.caption, color = c.labelSecondary)
                Text(text = "Minimalist On-Device Audio Studio", style = StudioType.caption, color = c.labelTertiary)
            }
        }
    }
}

@Composable
private fun StorageMetricRow(label: String, value: String, accent: Color) {
    val c = Studio.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = StudioType.body, color = c.label, modifier = Modifier.weight(1f))
        Text(text = value, style = StudioType.mono, color = accent, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun CodecRow(name: String, status: String) {
    val c = Studio.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = name, style = StudioType.body, color = c.label, modifier = Modifier.weight(1f))
        Text(text = status, style = StudioType.footnote, color = c.accent)
    }
}

@Composable
private fun PrivacyPoint(title: String, subtitle: String) {
    val c = Studio.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = Icons.Default.CheckCircle, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = StudioType.body, color = c.label)
            Text(text = subtitle, style = StudioType.footnote, color = c.labelSecondary)
        }
    }
}
