package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.ui.components.AlbumCoverArt
import com.example.ui.components.AnimatedPlayingEqualizerBars
import com.example.ui.components.SleepTimerChip
import com.example.ui.components.SpectrumVisualizer
import com.example.ui.components.StudioProgress
import com.example.ui.theme.LocalStudioCustomization
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.glass

@Composable
internal fun FloatingMiniPlayerPill(
    record: AudioEntity,
    isPlaying: Boolean,
    progress: Float,
    spectrumBands: List<Float>,
    sleepTimerRemainingSeconds: Long?,
    reduceTransparency: Boolean,
    canSkipNext: Boolean = false,
    onTogglePlay: () -> Unit,
    onSkipNext: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    onOpenDetail: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    val pillShape = Studio.pill

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Studio.screenPadding, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        val compactPill = maxWidth < 380.dp
        val activeSleepTimerSeconds = sleepTimerRemainingSeconds?.takeIf { it > 0L }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = if (c.isDark) 12.dp else 8.dp,
                    shape = pillShape,
                    spotColor = c.accent.copy(alpha = if (c.isDark) 0.25f else 0.14f)
                )
                .glass(
                    shape = pillShape,
                    opaque = reduceTransparency,
                    accentTint = if (isPlaying) c.accent else null,
                    elevated = true
                )
                .clickable { onOpenDetail() }
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AlbumCoverArt(
                        albumArtUri = record.albumArtUri,
                        title = record.title,
                        size = 40.dp,
                        cornerRadius = 11.dp
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 6.dp)
                    ) {
                        Text(
                            text = record.title,
                            style = StudioType.subhead,
                            color = c.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${record.format.uppercase()} • ${record.artist}",
                                style = StudioType.caption,
                                color = c.labelSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (compactPill && activeSleepTimerSeconds != null) {
                                Row(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .background(c.accentSoft)
                                        .border(0.75.dp, c.accent.copy(alpha = 0.35f), CircleShape)
                                        .clickable(onClick = onOpenSleepTimer)
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Bedtime,
                                        contentDescription = "Active sleep timer",
                                        tint = c.accent,
                                        modifier = Modifier.size(10.dp)
                                    )
                                    Text(
                                        text = AudioRepository.formatDuration(activeSleepTimerSeconds * 1000L),
                                        style = StudioType.mono,
                                        color = c.accent
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    if (!compactPill && activeSleepTimerSeconds != null) {
                        SleepTimerChip(
                            remainingSeconds = activeSleepTimerSeconds,
                            onClick = onOpenSleepTimer
                        )
                    }
                    if (!compactPill) {
                        IconButton(
                            onClick = onOpenQueue,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                contentDescription = "Open Playback Queue",
                                tint = c.labelSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTogglePlay()
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = c.accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    if (!compactPill && canSkipNext) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSkipNext()
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipNext,
                                contentDescription = "Next Track",
                                tint = c.label,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss player",
                            tint = c.labelTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (isPlaying) {
                SpectrumVisualizer(
                    isPlaying = true,
                    bands = spectrumBands,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            } else {
                StudioProgress(
                    fraction = progress,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
internal fun TabletTransportBar(
    record: AudioEntity,
    isPlaying: Boolean,
    progress: Float,
    currentPositionMs: Long,
    sleepTimerRemainingSeconds: Long?,
    reduceTransparency: Boolean,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    onTogglePlay: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenDetail: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(24.dp)
    val activeSleepTimerSeconds = sleepTimerRemainingSeconds?.takeIf { it > 0L }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Studio.screenPadding, vertical = 6.dp)
            .shadow(
                elevation = if (c.isDark) 14.dp else 8.dp,
                shape = shape,
                spotColor = c.accent.copy(alpha = if (c.isDark) 0.25f else 0.14f)
            )
            .glass(
                shape = shape,
                opaque = reduceTransparency,
                accentTint = if (isPlaying) c.accent else null,
                elevated = true
            )
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("tablet_transport_bar"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(0.38f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button, onClick = onOpenDetail)
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AlbumCoverArt(
                    albumArtUri = record.albumArtUri,
                    title = record.title,
                    size = 42.dp,
                    cornerRadius = 11.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AnimatedPlayingEqualizerBars(
                            isPlaying = isPlaying,
                            tint = c.accent,
                            modifier = Modifier.size(width = 12.dp, height = 12.dp)
                        )
                        Text(
                            text = record.title,
                            style = StudioType.subhead,
                            fontWeight = FontWeight.SemiBold,
                            color = c.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "${record.format.uppercase()} • ${record.artist}",
                        style = StudioType.caption,
                        color = c.labelSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(
                modifier = Modifier.weight(0.34f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSkipPrevious()
                        },
                        enabled = canSkipPrevious,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Previous Track",
                            tint = if (canSkipPrevious) c.label else c.labelTertiary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onTogglePlay()
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = c.accent,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSkipNext()
                        },
                        enabled = canSkipNext,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next Track",
                            tint = if (canSkipNext) c.label else c.labelTertiary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Text(
                    text = "${AudioRepository.formatDuration(currentPositionMs)} / ${AudioRepository.formatDuration(record.durationMs)}",
                    style = StudioType.mono,
                    color = c.labelSecondary
                )
            }

            Row(
                modifier = Modifier.weight(0.28f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenEqualizer()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Equalizer",
                        tint = c.accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenQueue()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = "Open Playback Queue",
                        tint = c.labelSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (activeSleepTimerSeconds != null) {
                    SleepTimerChip(
                        remainingSeconds = activeSleepTimerSeconds,
                        onClick = onOpenSleepTimer
                    )
                } else {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenSleepTimer()
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bedtime,
                            contentDescription = "Sleep Timer",
                            tint = c.labelSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss player",
                        tint = c.labelTertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        StudioProgress(
            fraction = progress,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        val skipHintSec = LocalStudioCustomization.current.clampedSkipIntervalSec
        Text(
            text = "Space Play/Pause  ·  ←/→ ±${skipHintSec}s  ·  Shift+←/→ Track  ·  L A–B Loop  ·  M Pause  ·  Ctrl+F Search",
            style = StudioType.caption,
            color = c.labelTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 1.dp)
        )
    }
}
