package com.example.ui.library

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.BookmarkEntity
import com.example.ui.RepeatMode
import com.example.ui.components.AlbumCoverArt
import com.example.ui.components.GroupedCard
import com.example.ui.components.SpectrumVisualizer
import com.example.ui.components.WaveformScrubber
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.glass

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailPlayerSection(
    record: AudioEntity,
    isPlaying: Boolean,
    playbackProgress: Float,
    currentPositionMs: Long,
    playbackSpeed: Float,
    playbackPitch: Float,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    autoPlayNext: Boolean,
    isShuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    abLoopStartMs: Long?,
    abLoopEndMs: Long?,
    isAbLoopEnabled: Boolean,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onSkip: (Long) -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleAutoPlayNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenQueue: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onOpenEqualizer: () -> Unit,
    onSetAbLoopStart: () -> Unit,
    onSetAbLoopEnd: () -> Unit,
    onToggleAbLoop: () -> Unit,
    onClearAbLoop: () -> Unit,
    spectrumBands: List<Float>,
    bookmarks: List<BookmarkEntity>,
    onAddBookmark: (String) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    hasActiveFx: Boolean = false
) {
    val c = Studio.colors
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current

    GroupedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                c.accent.copy(alpha = if (c.isDark) 0.22f else 0.12f),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AlbumCoverArt(
                        albumArtUri = record.albumArtUri,
                        title = record.title,
                        size = 96.dp,
                        cornerRadius = 22.dp
                    )
                    SpectrumVisualizer(
                        isPlaying = isPlaying,
                        bands = spectrumBands
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = record.title,
                    style = StudioType.title,
                    color = c.label,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${record.artist} • ${record.album.ifBlank { record.genre }}",
                    style = StudioType.subhead,
                    color = c.labelSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(Studio.pill)
                            .background(c.accentSoft)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "${record.format.uppercase()} • ${record.bitrateKbps} kbps • ${record.sampleRateHz / 1000} kHz",
                            style = StudioType.mono,
                            color = c.accent
                        )
                    }
                    if (hasActiveFx) {
                        Box(
                            modifier = Modifier
                                .clip(Studio.pill)
                                .background(c.accent)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenEqualizer()
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "FX Active",
                                style = StudioType.mono,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val bookmarkFractions = remember(bookmarks, record.durationMs) {
                    if (record.durationMs <= 0L) emptyList()
                    else bookmarks.map { (it.positionMs.toFloat() / record.durationMs.toFloat()).coerceIn(0f, 1f) }
                }
                val loopRangeFractions = remember(abLoopStartMs, abLoopEndMs, record.durationMs) {
                    val start = abLoopStartMs
                    val end = abLoopEndMs
                    if (start != null && end != null && record.durationMs > 0L) {
                        (start.toFloat() / record.durationMs.toFloat()).coerceIn(0f, 1f) to
                            (end.toFloat() / record.durationMs.toFloat()).coerceIn(0f, 1f)
                    } else null
                }
                WaveformScrubber(
                    waveform = record.waveformList,
                    progress = playbackProgress,
                    durationMs = record.durationMs,
                    onSeek = onSeek,
                    loopRangeFractions = loopRangeFractions,
                    markerFractions = bookmarkFractions
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = AudioRepository.formatDuration(currentPositionMs),
                        style = StudioType.mono,
                        color = c.labelSecondary
                    )
                    Text(
                        text = AudioRepository.formatDuration(record.durationMs),
                        style = StudioType.mono,
                        color = c.labelSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSkipPrevious()
                    },
                    enabled = canSkipPrevious,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("player_skip_previous")
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = "Previous Track",
                        tint = if (canSkipPrevious) c.label else c.labelTertiary,
                        modifier = Modifier.size(26.dp)
                    )
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSkip(-10_000L)
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FastRewind,
                        contentDescription = "Rewind 10s",
                        tint = c.label,
                        modifier = Modifier.size(26.dp)
                    )
                }

                val playInteraction = remember { MutableInteractionSource() }
                val playPressed by playInteraction.collectIsPressedAsState()
                val playScale by animateFloatAsState(
                    targetValue = if (playPressed && !reduceMotion) 0.92f else 1f,
                    animationSpec = if (reduceMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
                    label = "detail_play_scale"
                )
                val playBrush = remember(c.accent) {
                    Brush.verticalGradient(
                        colors = listOf(lerp(c.accent, Color.White, 0.16f), c.accent)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .graphicsLayer {
                            scaleX = playScale
                            scaleY = playScale
                        }
                        .shadow(
                            elevation = if (c.isDark) 12.dp else 6.dp,
                            shape = CircleShape,
                            spotColor = c.accent.copy(alpha = 0.45f)
                        )
                        .clip(CircleShape)
                        .background(brush = playBrush)
                        .border(0.85.dp, Color.White.copy(alpha = 0.30f), CircleShape)
                        .clickable(
                            interactionSource = playInteraction,
                            indication = androidx.compose.material3.ripple(),
                            role = Role.Button
                        ) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTogglePlay()
                        }
                        .testTag("player_play_pause"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSkip(10_000L)
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FastForward,
                        contentDescription = "Forward 10s",
                        tint = c.label,
                        modifier = Modifier.size(26.dp)
                    )
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSkipNext()
                    },
                    enabled = canSkipNext,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("player_skip_next")
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Next Track",
                        tint = if (canSkipNext) c.label else c.labelTertiary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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
                        items(listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)) { speed ->
                            val active = playbackSpeed == speed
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
                                    color = if (active) Color.White else c.label
                                )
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
                                    color = if (active) Color.White else c.label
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
                            tint = if (isShuffleEnabled) Color.White else c.labelSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Shuffle",
                            style = StudioType.caption,
                            color = if (isShuffleEnabled) Color.White else c.labelSecondary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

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
                            tint = if (repeatActive) Color.White else c.labelSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = repeatText,
                            style = StudioType.caption,
                            color = if (repeatActive) Color.White else c.labelSecondary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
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
                            color = if (autoPlayNext) Color.White else c.labelSecondary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .glass(Studio.pill)
                            .clickable { onOpenQueue() }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("player_queue_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = "Open Playback Queue",
                            tint = c.accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }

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

                // A–B Loop Strip
                FlowRow(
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
                            contentDescription = "Toggle A-B Loop",
                            tint = if (isAbLoopEnabled) Color.White else c.labelSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Loop",
                            style = StudioType.caption,
                            color = if (isAbLoopEnabled) Color.White else c.labelSecondary,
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

                DetailBookmarksSection(
                    durationMs = record.durationMs,
                    currentPositionMs = currentPositionMs,
                    bookmarks = bookmarks,
                    onSeekFraction = onSeek,
                    onAddBookmark = onAddBookmark,
                    onDeleteBookmark = onDeleteBookmark
                )
            }
        }
    }
}
