package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioRepository
import com.example.domain.CustomizationListOps
import com.example.domain.TransportControlKey
import com.example.ui.RepeatMode
import com.example.ui.theme.LocalStudioCustomization
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.glass
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailPlayerControlsColumn(
    playbackSpeed: Float,
    playbackPitch: Float,
    isShuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    autoPlayNext: Boolean,
    abLoopStartMs: Long?,
    abLoopEndMs: Long?,
    isAbLoopEnabled: Boolean,
    onSpeedChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleAutoPlayNext: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onSetAbLoopStart: () -> Unit,
    onSetAbLoopEnd: () -> Unit,
    onToggleAbLoop: () -> Unit,
    onClearAbLoop: () -> Unit
) {
    val c = Studio.colors
    val custom = LocalStudioCustomization.current
    val haptic = LocalHapticFeedback.current
    val speedPresets = CustomizationListOps.normalizeSpeedPresets(custom.quickSpeedPresets)
    val hidden = custom.hiddenTransportControls
    val orderedControls = TransportControlKey.normalizeOrder(custom.transportControlOrder)

    if (TransportControlKey.SPEED !in hidden) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "SPEED",
                style = StudioType.sectionLabel,
                color = c.labelSecondary,
                modifier = Modifier.width(44.dp)
            )
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(speedPresets) { speed ->
                    val active = abs(playbackSpeed - speed) < 0.01f
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (active) c.accent else c.surfaceElevated)
                            .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                            .semantics {
                                role = Role.RadioButton
                                contentDescription = "Playback speed ${speed}x"
                                stateDescription = if (active) "Selected" else "Not selected"
                            }
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSpeedChange(speed)
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${speed}x",
                            style = StudioType.mono,
                            color = if (active) Studio.onAccent else c.label
                        )
                    }
                }
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "PITCH",
            style = StudioType.sectionLabel,
            color = c.labelSecondary,
            modifier = Modifier.width(44.dp)
        )
        LazyRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(listOf(0.8f, 0.9f, 1.0f, 1.1f, 1.25f)) { pitch ->
                val active = playbackPitch == pitch
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .background(if (active) c.accent else c.surfaceElevated)
                        .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                        .semantics {
                            role = Role.RadioButton
                            contentDescription = "Playback pitch ${pitch}x"
                            stateDescription = if (active) "Selected" else "Not selected"
                        }
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPitchChange(pitch)
                        }
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                        .testTag("pitch_chip_$pitch"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${pitch}x",
                        style = StudioType.mono,
                        color = if (active) Studio.onAccent else c.label
                    )
                }
            }
        }
    }

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        orderedControls.forEach { key ->
            if (key in hidden) return@forEach
            when (key) {
                TransportControlKey.SHUFFLE -> {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (isShuffleEnabled) c.accent else c.surfaceElevated)
                            .border(0.75.dp, if (isShuffleEnabled) c.accent else c.separator, Studio.pill)
                            .semantics(mergeDescendants = true) {
                                role = Role.Switch
                                contentDescription = "Shuffle playback"
                                stateDescription = if (isShuffleEnabled) "On" else "Off"
                            }
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleShuffle()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("player_shuffle_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = null,
                            tint = if (isShuffleEnabled) Studio.onAccent else c.labelSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Shuffle",
                            style = StudioType.caption,
                            color = if (isShuffleEnabled) Studio.onAccent else c.labelSecondary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
                TransportControlKey.REPEAT -> {
                    val repeatActive = repeatMode != RepeatMode.OFF
                    val repeatText = when (repeatMode) {
                        RepeatMode.OFF -> "Off"
                        RepeatMode.ALL -> "All"
                        RepeatMode.ONE -> "One"
                    }
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (repeatActive) c.accent else c.surfaceElevated)
                            .border(0.75.dp, if (repeatActive) c.accent else c.separator, Studio.pill)
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Repeat mode"
                                stateDescription = repeatText
                            }
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCycleRepeat()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("player_repeat_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                            contentDescription = null,
                            tint = if (repeatActive) Studio.onAccent else c.labelSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = repeatText,
                            style = StudioType.caption,
                            color = if (repeatActive) Studio.onAccent else c.labelSecondary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
                TransportControlKey.QUEUE -> {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .glass(Studio.pill)
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Open Playback Queue"
                            }
                            .clickable { onOpenQueue() }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("player_queue_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                TransportControlKey.EQ -> {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(c.accentSoft)
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Open Equalizer"
                            }
                            .clickable { onOpenEqualizer() }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "EQ",
                            style = StudioType.caption,
                            color = c.accent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                TransportControlKey.SPEED,
                TransportControlKey.AB_LOOP,
                TransportControlKey.SLEEP_TIMER,
                TransportControlKey.ZEN -> Unit
            }
        }

        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(Studio.pill)
                .background(if (autoPlayNext) c.accent else c.surfaceElevated)
                .border(0.75.dp, if (autoPlayNext) c.accent else c.separator, Studio.pill)
                .semantics(mergeDescendants = true) {
                    role = Role.Switch
                    contentDescription = "Auto-play next track"
                    stateDescription = if (autoPlayNext) "On" else "Off"
                }
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleAutoPlayNext()
                }
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("auto_play_next_toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Auto",
                style = StudioType.caption,
                color = if (autoPlayNext) Studio.onAccent else c.labelSecondary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }

    if (TransportControlKey.AB_LOOP !in hidden) FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "A–B",
            style = StudioType.sectionLabel,
            color = c.labelSecondary,
            modifier = Modifier
                .align(Alignment.CenterVertically)
                .padding(end = 2.dp)
        )
        Box(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(Studio.pill)
                .background(if (abLoopStartMs != null) c.accentSoft else c.surfaceElevated)
                .border(0.75.dp, if (abLoopStartMs != null) c.accent else c.separator, Studio.pill)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = "Set A-B loop start point"
                    stateDescription = abLoopStartMs?.let { AudioRepository.formatDuration(it) } ?: "Not set"
                }
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSetAbLoopStart()
                }
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("ab_set_a"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = abLoopStartMs?.let { "A ${AudioRepository.formatDuration(it)}" } ?: "Set A",
                style = StudioType.mono,
                color = if (abLoopStartMs != null) c.accent else c.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(Studio.pill)
                .background(if (abLoopEndMs != null) c.accentSoft else c.surfaceElevated)
                .border(0.75.dp, if (abLoopEndMs != null) c.accent else c.separator, Studio.pill)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = "Set A-B loop end point"
                    stateDescription = abLoopEndMs?.let { AudioRepository.formatDuration(it) } ?: "Not set"
                }
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSetAbLoopEnd()
                }
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("ab_set_b"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = abLoopEndMs?.let { "B ${AudioRepository.formatDuration(it)}" } ?: "Set B",
                style = StudioType.mono,
                color = if (abLoopEndMs != null) c.accent else c.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(Studio.pill)
                .background(if (isAbLoopEnabled) c.accent else c.surfaceElevated)
                .border(0.75.dp, if (isAbLoopEnabled) c.accent else c.separator, Studio.pill)
                .semantics(mergeDescendants = true) {
                    role = Role.Switch
                    contentDescription = "Toggle A-B loop"
                    stateDescription = if (isAbLoopEnabled) "On" else "Off"
                }
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggleAbLoop()
                }
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("ab_loop_toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Loop,
                contentDescription = null,
                tint = if (isAbLoopEnabled) Studio.onAccent else c.labelSecondary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = "Loop",
                style = StudioType.caption,
                color = if (isAbLoopEnabled) Studio.onAccent else c.labelSecondary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
        if (abLoopStartMs != null || abLoopEndMs != null) {
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClearAbLoop()
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("ab_clear")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Clear A-B Loop",
                    tint = c.labelSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
