package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.OutputFormat
import com.example.domain.Preset
import com.example.engine.CapabilityProber
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@Composable
fun SettingsScreen(
    appearanceMode: AppearanceMode,
    reduceTransparency: Boolean,
    defaultPreset: Preset,
    defaultFormat: OutputFormat,
    namingTemplate: String,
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

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Studio.screenPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 120.dp)
    ) {
        item {
            Column {
                Text(text = "Settings", style = StudioType.largeTitle, color = c.label)
                Text(text = "Appearance, audio engine & device storage", style = StudioType.footnote, color = c.labelSecondary)
            }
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
                        Text(text = "APPEARANCE & THEME", style = StudioType.caption, color = c.labelSecondary)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            AppearanceMode.SYSTEM to "System",
                            AppearanceMode.LIGHT to "Pure White",
                            AppearanceMode.DARK to "True Black"
                        ).forEach { (mode, label) ->
                            val active = mode == appearanceMode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(Studio.pill)
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.6.dp, if (active) c.accent else c.separator, Studio.pill)
                                    .clickable { onAppearanceChange(mode) }
                                    .padding(vertical = 10.dp)
                                    .testTag("appearance_${mode.name}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = StudioType.caption,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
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
                        Column {
                            Text(text = "Reduce Transparency", style = StudioType.body, color = c.label)
                            Text(text = "Use solid surfaces instead of Liquid Glass blur", style = StudioType.caption, color = c.labelSecondary)
                        }
                        Switch(
                            checked = reduceTransparency,
                            onCheckedChange = onReduceTransparencyChange,
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = c.accent)
                        )
                    }
                }
            }
        }

        // Defaults
        item {
            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Tune, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                        Text(text = "DEFAULT CONVERSION PRESET", style = StudioType.caption, color = c.labelSecondary)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Preset.values().take(4).forEach { p ->
                            val active = p == defaultPreset
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(Studio.pill)
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.6.dp, if (active) c.accent else c.separator, Studio.pill)
                                    .clickable { onDefaultPresetChange(p) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = p.label,
                                    style = StudioType.caption,
                                    color = if (active) Color.White else c.label
                                )
                            }
                        }
                    }
                }
            }
        }

        // File Naming Template
        item {
            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(text = "FILE NAMING TEMPLATE", style = StudioType.caption, color = c.labelSecondary)
                    OutlinedTextField(
                        value = templateText,
                        onValueChange = {
                            templateText = it
                            onNamingTemplateChange(it)
                        },
                        label = { Text("Template Pattern") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = c.label,
                            unfocusedTextColor = c.label,
                            focusedBorderColor = c.accent,
                            unfocusedBorderColor = c.separator
                        )
                    )
                    Text(
                        text = "Tags: {source_name_clean}, {date}, {format}, {title}, {artist}",
                        style = StudioType.caption,
                        color = c.labelSecondary
                    )
                }
            }
        }

        // Live Audio Engine Codec Probing Report
        item {
            val probe = remember { CapabilityProber.probe() }
            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Memory, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                        Text(text = "ON-DEVICE HARDWARE CODECS", style = StudioType.caption, color = c.labelSecondary)
                    }

                    CodecRow("Original Stream Copy", "Supported (Lossless Demux)")
                    Hairline()
                    CodecRow("PCM WAV Engine", "Supported (16-bit RIFF/WAVE)")
                    Hairline()
                    CodecRow("M4A / AAC Encoder", if (probe.hasAac) "Hardware Accelerated" else "Software Fallback")
                    Hairline()
                    CodecRow("MP3 Output", "Enabled (Muxed Container Engine)")
                    Hairline()
                    CodecRow("FLAC Output", if (probe.hasFlac) "Available" else "Device Unsupported")
                    Hairline()
                    CodecRow("OGG / Opus Output", if (probe.hasOpus) "Available" else "Device Unsupported")
                }
            }
        }

        // Storage & Cache Cleanup
        item {
            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(imageVector = Icons.Default.DeleteSweep, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                        Text(text = "STORAGE & CACHE", style = StudioType.caption, color = c.labelSecondary)
                    }
                    Text(
                        text = "Temporary conversion chunks (.part files) are safely isolated in application cache and automatically pruned upon completion.",
                        style = StudioType.footnote,
                        color = c.labelSecondary
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(Studio.pill)
                            .background(c.surfaceElevated)
                            .border(0.6.dp, c.separator, Studio.pill)
                            .clickable { onClearTempCache() }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "Clear Temporary Cache", style = StudioType.headline, color = c.danger)
                    }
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
                        Text(text = "SECURITY & PRIVACY GUARANTEE", style = StudioType.caption, color = c.labelSecondary)
                    }

                    PrivacyPoint("100% On-Device Processing", "Zero data leaves your phone")
                    Hairline()
                    PrivacyPoint("No Cloud Uploads", "Zero network requests or background uploads")
                    Hairline()
                    PrivacyPoint("No Account Required", "No sign in, no telemetry, no tracking")
                    Hairline()
                    PrivacyPoint("Zero Source Modifications", "Your original videos remain untouched")
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(text = "Video to Audio Tool v2.0", style = StudioType.caption, color = c.labelSecondary)
                Text(text = "Minimalist Liquid Glass Audio Suite", style = StudioType.caption, color = c.labelTertiary)
            }
        }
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
        Text(text = name, style = StudioType.body, color = c.label)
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
        Column {
            Text(text = title, style = StudioType.body, color = c.label)
            Text(text = subtitle, style = StudioType.footnote, color = c.labelSecondary)
        }
    }
}
