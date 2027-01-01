package com.example.ui.library

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.domain.QuickMasterPreset
import com.example.domain.RingtoneClipMath
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.StudioSwitch
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.rememberStudioHaptics

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickMasterRingtoneCard(
    record: AudioEntity,
    currentPositionMs: Long,
    isBusy: Boolean,
    onRunQuickMaster: (QuickMasterPreset) -> Unit,
    onCreateRingtoneClip: (startMs: Long, endMs: Long, applyFade: Boolean, setAsRingtone: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val haptics = rememberStudioHaptics()
    var selectedPresetName by rememberSaveable(record.id) { mutableStateOf(QuickMasterPreset.CLEAN_PODCAST.name) }
    val selectedPreset = remember(selectedPresetName) {
        QuickMasterPreset.entries.firstOrNull { it.name == selectedPresetName } ?: QuickMasterPreset.CLEAN_PODCAST
    }
    var showRingtoneMaker by rememberSaveable(record.id) { mutableStateOf(false) }
    var clipDurationSec by rememberSaveable(record.id) { mutableIntStateOf(RingtoneClipMath.DEFAULT_DURATION_SEC) }
    var clipStartMs by rememberSaveable(record.id) { mutableLongStateOf(0L) }
    var applyFade by rememberSaveable(record.id) { mutableStateOf(true) }

    val (safeStart, safeEnd) = remember(clipStartMs, clipDurationSec, record.durationMs) {
        RingtoneClipMath.clampRange(clipStartMs, clipDurationSec, record.durationMs)
    }
    val maxStartMs = (record.durationMs - (clipDurationSec * 1000L).coerceAtMost(record.durationMs)).coerceAtLeast(0L)

    GroupedCard(
        elevated = true,
        accentTint = c.accent,
        modifier = modifier.testTag("quick_master_ringtone_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                Text(
                    text = Studio.formatSectionLabel("ONE-TAP MASTERING & RINGTONE"),
                    style = StudioType.sectionLabel,
                    color = c.labelSecondary
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickMasterPreset.entries.forEach { preset ->
                    val selected = preset == selectedPreset
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (selected) c.accent else c.surfaceElevated)
                            .border(0.75.dp, if (selected) c.accent else c.separator, Studio.pill)
                            .clickable(enabled = !isBusy, role = Role.RadioButton) {
                                haptics.tick()
                                selectedPresetName = preset.name
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("quick_master_preset_${preset.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = preset.label,
                            style = StudioType.caption,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) Studio.onAccent else c.label
                        )
                    }
                }
            }

            Text(
                text = selectedPreset.subtitle,
                style = StudioType.caption,
                color = c.labelSecondary
            )

            PrimaryButton(
                text = "Master as ${selectedPreset.label}",
                enabled = !isBusy,
                onClick = {
                    haptics.confirm()
                    onRunQuickMaster(selectedPreset)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("run_quick_master_btn")
            )

            Hairline()

            // Progressive disclosure for Ringtone Clip Maker
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button) {
                        haptics.tick()
                        showRingtoneMaker = !showRingtoneMaker
                    }
                    .padding(vertical = 4.dp)
                    .testTag("toggle_ringtone_maker_btn"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = if (showRingtoneMaker) c.accent else c.labelSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text("Ringtone Clip Maker", style = StudioType.subhead, fontWeight = FontWeight.SemiBold, color = c.label)
                        Text(
                            text = "Trim, normalize & fade for phone ringtones",
                            style = StudioType.caption,
                            color = c.labelSecondary
                        )
                    }
                }
                Icon(
                    imageVector = if (showRingtoneMaker) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (showRingtoneMaker) "Collapse ringtone maker" else "Expand ringtone maker",
                    tint = c.labelSecondary
                )
            }

            AnimatedVisibility(visible = showRingtoneMaker) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Clip Length", style = StudioType.body, color = c.label)
                        Text(
                            text = "${RingtoneClipMath.formatMs(safeStart)} – ${RingtoneClipMath.formatMs(safeEnd)}",
                            style = StudioType.mono,
                            color = c.accent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RingtoneClipMath.ALLOWED_DURATIONS_SEC.forEach { sec ->
                            val selected = clipDurationSec == sec
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(if (selected) c.accent else c.surfaceElevated)
                                    .border(0.75.dp, if (selected) c.accent else c.separator, Studio.pill)
                                    .clickable(role = Role.RadioButton) {
                                        haptics.tick()
                                        clipDurationSec = sec
                                    }
                                    .testTag("ringtone_len_${sec}s"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${sec}s",
                                    style = StudioType.caption,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) Studio.onAccent else c.label
                                )
                            }
                        }
                    }

                    if (maxStartMs > 0L) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Start Offset", style = StudioType.subhead, color = c.label)
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(c.surfaceElevated)
                                    .border(0.75.dp, c.separator, Studio.pill)
                                    .clickable(role = Role.Button) {
                                        haptics.tick()
                                        val (ns, _) = RingtoneClipMath.clampRange(currentPositionMs, clipDurationSec, record.durationMs)
                                        clipStartMs = ns
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("ringtone_use_playhead_btn"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Default.Schedule, contentDescription = null, tint = c.accent, modifier = Modifier.size(14.dp))
                                Text("Use Playhead", style = StudioType.caption, color = c.accent, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Slider(
                            value = (safeStart.toFloat() / maxStartMs.toFloat()).coerceIn(0f, 1f),
                            onValueChange = { frac ->
                                clipStartMs = (frac * maxStartMs).toLong()
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = c.accent,
                                activeTrackColor = c.accent,
                                inactiveTrackColor = c.separator
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("ringtone_start_slider")
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Switch) {
                                haptics.tick()
                                applyFade = !applyFade
                            },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Smooth Fade In / Out", style = StudioType.body, color = c.label)
                            Text("0.6s fade in · 1.2s fade out for clean looping", style = StudioType.caption, color = c.labelSecondary)
                        }
                        StudioSwitch(
                            checked = applyFade,
                            onCheckedChange = { enabled ->
                                haptics.tick()
                                applyFade = enabled
                            },
                            modifier = Modifier.testTag("ringtone_fade_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SecondaryButton(
                            text = "Save Clip",
                            enabled = !isBusy,
                            onClick = {
                                haptics.confirm()
                                onCreateRingtoneClip(safeStart, safeEnd, applyFade, false)
                            },
                            modifier = Modifier.weight(1f).testTag("ringtone_save_clip_btn")
                        )
                        PrimaryButton(
                            text = "Set Ringtone",
                            enabled = !isBusy,
                            onClick = {
                                haptics.confirm()
                                onCreateRingtoneClip(safeStart, safeEnd, applyFade, true)
                            },
                            modifier = Modifier.weight(1.25f).testTag("ringtone_create_set_btn")
                        )
                    }
                }
            }
        }
    }
}
