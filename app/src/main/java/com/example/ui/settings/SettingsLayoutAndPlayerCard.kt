package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.ExportFolderSanitizer
import com.example.domain.HapticIntensity
import com.example.domain.LibraryDensity
import com.example.domain.LibrarySwipeAction
import com.example.domain.StartupTabMode
import com.example.domain.StudioCustomizationConfig
import com.example.domain.TrackCardBadge
import com.example.domain.VisualizerStyle
import com.example.domain.WaveformColorTheme
import com.example.domain.WaveformStyle
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.SpectrumVisualizer
import com.example.ui.components.StudioSwitch
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.rememberStudioHaptics
import kotlin.math.roundToInt

private val FOLDER_TOKENS = listOf("{{artist}}", "{{album}}", "{{genre}}", "{{format}}")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsLayoutAndPlayerCard(
    config: StudioCustomizationConfig,
    onUpdateCustomization: ((StudioCustomizationConfig) -> StudioCustomizationConfig) -> Unit,
    onSaveExportFolders: (musicTemplate: String, moviesTemplate: String) -> Unit
) {
    val c = Studio.colors
    val haptics = rememberStudioHaptics()
    val reduceMotion = LocalReduceMotion.current

    var musicFolder by remember { mutableStateOf(config.exportMusicFolderTemplate) }
    var moviesFolder by remember { mutableStateOf(config.exportMoviesFolderTemplate) }

    LaunchedEffect(config.exportMusicFolderTemplate, config.exportMoviesFolderTemplate) {
        musicFolder = config.exportMusicFolderTemplate
        moviesFolder = config.exportMoviesFolderTemplate
    }

    val musicPreview = remember(musicFolder) {
        ExportFolderSanitizer.resolveRelativeSubfolder(
            baseDirectory = "Music",
            template = musicFolder,
            artist = "Aura",
            album = "Live",
            genre = "Acoustic",
            format = "m4a"
        )
    }
    val moviesPreview = remember(moviesFolder) {
        ExportFolderSanitizer.resolveRelativeSubfolder(
            baseDirectory = "Movies",
            template = moviesFolder,
            artist = "Aura",
            album = "Live",
            genre = "Acoustic",
            format = "mp4"
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Library & Interaction Customization Card
        GroupedCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.ViewAgenda, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Text(Studio.formatSectionLabel("LIBRARY & INTERACTION"), style = Studio.type.sectionLabel, color = c.labelSecondary)
                }

                Text("Card Density", style = StudioType.body, color = c.label)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LibraryDensity.entries.forEach { density ->
                        ChoiceChip(
                            label = density.label,
                            selected = config.libraryDensity == density,
                            testTag = "library_density_${density.name.lowercase()}",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                haptics.tick()
                                onUpdateCustomization { it.copy(libraryDensity = density) }
                            }
                        )
                    }
                }

                Text("Card Metadata Badges", style = StudioType.body, color = c.label)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TrackCardBadge.entries.forEach { badge ->
                        val active = badge in config.visibleCardBadges
                        ChoiceChip(
                            label = badge.label,
                            selected = active,
                            testTag = "card_badge_${badge.name.lowercase()}",
                            onClick = {
                                haptics.tick()
                                onUpdateCustomization { prev ->
                                    val next = if (badge in prev.visibleCardBadges) {
                                        prev.visibleCardBadges - badge
                                    } else {
                                        prev.visibleCardBadges + badge
                                    }
                                    prev.copy(visibleCardBadges = next)
                                }
                            }
                        )
                    }
                }

                Hairline()

                Text("Swipe Right Action", style = StudioType.body, color = c.label)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LibrarySwipeAction.entries.forEach { action ->
                        ChoiceChip(
                            label = action.label,
                            selected = config.swipeRightAction == action,
                            testTag = "swipe_right_${action.name.lowercase()}",
                            onClick = {
                                haptics.tick()
                                onUpdateCustomization { it.copy(swipeRightAction = action) }
                            }
                        )
                    }
                }

                Text("Swipe Left Action", style = StudioType.body, color = c.label)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LibrarySwipeAction.entries.forEach { action ->
                        ChoiceChip(
                            label = action.label,
                            selected = config.swipeLeftAction == action,
                            testTag = "swipe_left_${action.name.lowercase()}",
                            onClick = {
                                haptics.tick()
                                onUpdateCustomization { it.copy(swipeLeftAction = action) }
                            }
                        )
                    }
                }

                Hairline()

                Text("Startup Tab", style = StudioType.body, color = c.label)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StartupTabMode.entries.forEach { mode ->
                        ChoiceChip(
                            label = mode.label,
                            selected = config.startupTabMode == mode,
                            testTag = "startup_tab_${mode.name.lowercase()}",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                haptics.tick()
                                onUpdateCustomization { it.copy(startupTabMode = mode) }
                            }
                        )
                    }
                }

                Text("Haptic Feedback", style = StudioType.body, color = c.label)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HapticIntensity.entries.forEach { level ->
                        ChoiceChip(
                            label = level.label,
                            selected = config.hapticIntensity == level,
                            testTag = "haptic_intensity_${level.name.lowercase()}",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                haptics.confirm()
                                onUpdateCustomization { it.copy(hapticIntensity = level) }
                            }
                        )
                    }
                }
            }
        }

        // Player, Visualizer & Waveform Card
        GroupedCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.GraphicEq, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Text(Studio.formatSectionLabel("PLAYER & VISUALIZER"), style = Studio.type.sectionLabel, color = c.labelSecondary)
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.surfaceElevated)
                        .border(0.75.dp, c.separator, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("settings_visualizer_preview"),
                    contentAlignment = Alignment.Center
                ) {
                    SpectrumVisualizer(
                        isPlaying = !reduceMotion,
                        styleOverride = config.visualizerStyle,
                        peakHoldOverride = config.visualizerPeakHold,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    )
                }

                Text("Visualizer Style", style = StudioType.body, color = c.label)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VisualizerStyle.entries.forEach { style ->
                        ChoiceChip(
                            label = style.label,
                            selected = config.visualizerStyle == style,
                            testTag = "visualizer_style_${style.name.lowercase()}",
                            onClick = {
                                haptics.tick()
                                onUpdateCustomization { it.copy(visualizerStyle = style) }
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            haptics.tick()
                            onUpdateCustomization { it.copy(visualizerPeakHold = !it.visualizerPeakHold) }
                        }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Peak-Hold Caps", style = StudioType.body, color = c.label)
                        Text("Display falling peak markers above active bars", style = StudioType.caption, color = c.labelSecondary)
                    }
                    StudioSwitch(
                        checked = config.visualizerPeakHold,
                        onCheckedChange = { enabled ->
                            haptics.tick()
                            onUpdateCustomization { it.copy(visualizerPeakHold = enabled) }
                        },
                        modifier = Modifier.testTag("visualizer_peak_hold_switch")
                    )
                }

                Hairline()

                Text("Waveform Style", style = StudioType.body, color = c.label)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WaveformStyle.entries.forEach { wf ->
                        ChoiceChip(
                            label = wf.label,
                            selected = config.waveformStyle == wf,
                            testTag = "waveform_style_${wf.name.lowercase()}",
                            onClick = {
                                haptics.tick()
                                onUpdateCustomization { it.copy(waveformStyle = wf) }
                            }
                        )
                    }
                }

                Text("Waveform Color Theme", style = StudioType.body, color = c.label)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WaveformColorTheme.entries.forEach { theme ->
                        val active = config.waveformColorTheme == theme
                        val dotColor = if (theme.startArgb != 0L) Color(theme.startArgb) else c.accent
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(Studio.pill)
                                .background(if (active) c.accent else c.surfaceElevated)
                                .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                .clickable {
                                    haptics.tick()
                                    onUpdateCustomization { it.copy(waveformColorTheme = theme) }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("waveform_theme_${theme.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (active) Studio.onAccent else dotColor)
                            )
                            Text(
                                text = theme.label,
                                style = StudioType.caption,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (active) Studio.onAccent else c.label
                            )
                        }
                    }
                }

                Hairline()

                Text("Skip Interval", style = StudioType.body, color = c.label)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioCustomizationConfig.ALLOWED_SKIP_INTERVALS.forEach { sec ->
                        ChoiceChip(
                            label = "${sec}s",
                            selected = config.clampedSkipIntervalSec == sec,
                            testTag = "skip_interval_${sec}s",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                haptics.tick()
                                onUpdateCustomization { it.copy(skipIntervalSec = sec) }
                            }
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Crossfade • ${if (config.clampedCrossfadeSec == 0) "Off" else "${config.clampedCrossfadeSec}s"}",
                        style = StudioType.body,
                        color = c.label
                    )
                    Text(
                        text = "Smoothly blend consecutive tracks during auto-play",
                        style = StudioType.caption,
                        color = c.labelSecondary
                    )
                }
                Slider(
                    value = config.clampedCrossfadeSec.toFloat(),
                    onValueChange = { raw ->
                        val sec = raw.roundToInt().coerceIn(0, StudioCustomizationConfig.MAX_CROSSFADE_SEC)
                        onUpdateCustomization { it.copy(crossfadeDurationSec = sec) }
                    },
                    valueRange = 0f..StudioCustomizationConfig.MAX_CROSSFADE_SEC.toFloat(),
                    steps = StudioCustomizationConfig.MAX_CROSSFADE_SEC - 1,
                    colors = SliderDefaults.colors(
                        thumbColor = c.accent,
                        activeTrackColor = c.accent,
                        inactiveTrackColor = c.surfaceHighlight
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("crossfade_duration_slider")
                )
            }
        }

        // Default Export Folder Rules Card
        GroupedCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Text(Studio.formatSectionLabel("EXPORT FOLDER RULES"), style = Studio.type.sectionLabel, color = c.labelSecondary)
                }

                OutlinedTextField(
                    value = musicFolder,
                    onValueChange = { musicFolder = it },
                    label = { Text("Music subfolder template") },
                    singleLine = true,
                    supportingText = { Text("Preview: $musicPreview") },
                    colors = studioTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("export_music_folder_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FOLDER_TOKENS.forEach { token ->
                        ChoiceChip(
                            label = token,
                            selected = false,
                            testTag = "music_token_${token.trim('{', '}')}",
                            onClick = {
                                haptics.tick()
                                musicFolder = if (musicFolder.isBlank() || musicFolder.endsWith("/")) {
                                    "$musicFolder$token"
                                } else {
                                    "$musicFolder/$token"
                                }
                            }
                        )
                    }
                }

                OutlinedTextField(
                    value = moviesFolder,
                    onValueChange = { moviesFolder = it },
                    label = { Text("Movies subfolder template") },
                    singleLine = true,
                    supportingText = { Text("Preview: $moviesPreview") },
                    colors = studioTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("export_movies_folder_input")
                )

                Button(
                    onClick = {
                        haptics.confirm()
                        onSaveExportFolders(musicFolder, moviesFolder)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.accent,
                        contentColor = Studio.onAccent
                    ),
                    shape = Studio.pill,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("save_export_folders_button")
                ) {
                    Text("Save Export Folder Rules", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ChoiceChip(
    label: String,
    selected: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val c = Studio.colors
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(Studio.pill)
            .background(if (selected) c.accent else c.surfaceElevated)
            .border(0.75.dp, if (selected) c.accent else c.separator, Studio.pill)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = StudioType.caption,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) Studio.onAccent else c.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
