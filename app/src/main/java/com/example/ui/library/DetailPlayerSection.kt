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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.BookmarkEntity
import com.example.dsp.EqualizerState
import com.example.ui.RepeatMode
import com.example.ui.components.AlbumCoverArt
import com.example.ui.components.GroupedCard
import com.example.domain.AudioQualityScorer
import com.example.domain.VisualizerStyle
import com.example.domain.WaveformCuePinClassifier
import com.example.ui.components.LiveDynamicsMeter
import com.example.ui.components.SpectrumVisualizer
import com.example.ui.components.StereoVuMeter
import com.example.ui.components.WaveformScrubber
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalReduceTransparency
import com.example.ui.theme.LocalStudioCustomization
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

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
    hasActiveFx: Boolean = false,
    masteringBypassActive: Boolean = false,
    onToggleMasteringBypass: () -> Unit = {},
    equalizerState: EqualizerState = EqualizerState(),
    masteringCompress: Boolean = false,
    scrubAuditionEnabled: Boolean = false,
    onToggleScrubAudition: (Boolean) -> Unit = {},
    onScrubAudition: ((Float) -> Unit)? = null,
    onScrubEnd: (() -> Unit)? = null,
    onOpenZenPlayer: (() -> Unit)? = null,
    onShowMessage: (String) -> Unit = {}
) {
    val c = Studio.colors
    val reduceMotion = LocalReduceMotion.current
    val reduceTransparency = LocalReduceTransparency.current
    val haptic = LocalHapticFeedback.current

    GroupedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            val custom = LocalStudioCustomization.current
            val isSimpleMode = custom.simpleMode
            val isRadial = custom.visualizerStyle == VisualizerStyle.RADIAL
            val haloAlpha = when {
                reduceTransparency -> 0f
                isPlaying -> if (c.isDark) 0.22f else 0.14f
                else -> if (c.isDark) 0.12f else 0.08f
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (haloAlpha > 0f) {
                            Modifier.drawWithCache {
                                val haloBrush = Brush.radialGradient(
                                    colors = listOf(c.accent.copy(alpha = haloAlpha), Color.Transparent),
                                    center = Offset(size.width / 2f, (size.height * 0.42f).coerceAtLeast(1f)),
                                    radius = (size.width * 0.56f).coerceAtLeast(1f)
                                )
                                onDrawBehind {
                                    drawRect(brush = haloBrush)
                                }
                            }
                        } else Modifier
                    )
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PlayerCenterpieceArtwork(
                    albumArtUri = record.albumArtUri,
                    title = record.title,
                    isPlaying = isPlaying,
                    spectrumBands = spectrumBands,
                    style = custom.playerArtworkStyle,
                    showRadialVisualizer = isRadial,
                    modifier = if (onOpenZenPlayer != null) {
                        Modifier.clickable(role = Role.Button) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenZenPlayer()
                        }
                    } else Modifier
                )
                if (onOpenZenPlayer != null && com.example.domain.TransportControlKey.ZEN !in custom.hiddenTransportControls) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(c.surfaceHighlight.copy(alpha = if (c.isDark) 0.72f else 0.86f))
                            .border(0.75.dp, c.glassStroke, Studio.pill)
                            .clickable(role = Role.Button) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenZenPlayer()
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .testTag("detail_open_zen_player"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.OpenInFull,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Zen Turntable Mode",
                            style = StudioType.caption,
                            color = c.label
                        )
                    }
                }
                if (!isRadial) {
                    SpectrumVisualizer(
                        isPlaying = isPlaying,
                        bands = spectrumBands
                    )
                }
                if (custom.showStereoVuMeter && !isSimpleMode) {
                    StereoVuMeter(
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
                val quality = remember(record.id, record.format, record.sampleRateHz, record.bitrateKbps, record.channels, record.waveformPoints) {
                    AudioQualityScorer.analyzeTrack(record)
                }
                val specParts = remember(record.format, record.bitrateKbps, quality) {
                    buildList {
                        add(record.format.uppercase())
                        if (record.bitrateKbps > 0) add("${record.bitrateKbps} kbps")
                        quality.sampleRateLabel?.let { add(it) }
                        add(quality.tier.label)
                    }.joinToString(" · ")
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(Studio.pill)
                            .background(c.accentSoft)
                            .border(0.6.dp, c.accent.copy(alpha = 0.25f), Studio.pill)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("detail_spec_pill")
                    ) {
                        Text(
                            text = specParts,
                            style = StudioType.mono,
                            color = c.accent
                        )
                    }
                    if (!isSimpleMode && quality.crestFactorDb != null) {
                        Box(
                            modifier = Modifier
                                .clip(Studio.pill)
                                .background(c.surfaceHighlight)
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                                .testTag("detail_crest_pill")
                        ) {
                            Text(
                                text = String.format(java.util.Locale.US, "%.1f dB crest", quality.crestFactorDb),
                                style = StudioType.mono,
                                color = c.labelSecondary
                            )
                        }
                    }
                    if (quality.hasPeakWarning) {
                        Box(
                            modifier = Modifier
                                .clip(Studio.pill)
                                .background(c.warning.copy(alpha = 0.16f))
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                                .testTag("detail_peak_warn_pill")
                        ) {
                            Text(
                                text = "Peak Hot",
                                style = StudioType.mono,
                                color = c.warning
                            )
                        }
                    }
                    if (hasActiveFx) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(Studio.pill)
                                .background(if (masteringBypassActive) c.surfaceHighlight else c.accentSoft)
                                .border(
                                    0.75.dp,
                                    if (masteringBypassActive) c.warning.copy(alpha = 0.55f) else c.accent.copy(alpha = 0.4f),
                                    Studio.pill
                                )
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = if (masteringBypassActive) {
                                        "Dry bypassed audio active, tap to enable audio effects"
                                    } else {
                                        "Processed audio effects active, tap to compare dry original"
                                    }
                                }
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleMasteringBypass()
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("detail_ab_fx_toggle"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (masteringBypassActive) "A/B: Dry" else "A/B: FX On",
                                style = StudioType.mono,
                                color = if (masteringBypassActive) c.warning else c.accent
                            )
                        }
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(Studio.pill)
                                .background(c.accent)
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Audio effects active, open Equalizer"
                                }
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenEqualizer()
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "FX Tune",
                                style = StudioType.mono,
                                color = Studio.onAccent
                            )
                        }
                    }
                }
                if (!isSimpleMode) {
                    quality.acousticReadout?.let { readout ->
                        Text(
                            text = readout,
                            style = StudioType.mono,
                            color = c.labelTertiary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .testTag("detail_acoustic_readout")
                        )
                    }
                }
            }

            if ((hasActiveFx || masteringCompress) && !isSimpleMode) {
                LiveDynamicsMeter(
                    spectrumBands = spectrumBands,
                    isPlaying = isPlaying,
                    compressDynamics = masteringCompress,
                    equalizerState = equalizerState
                )
            }

            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val cuePins = remember(bookmarks, record.durationMs) {
                    WaveformCuePinClassifier.buildPins(bookmarks, record.durationMs)
                }
                val bookmarkFractions = remember(cuePins) { cuePins.map { it.fraction } }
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
                    markerFractions = bookmarkFractions,
                    cuePins = cuePins,
                    lyricsText = record.lyricsText,
                    transcriptText = record.transcriptText,
                    enableZoom = true,
                    onScrubAudition = if (scrubAuditionEnabled) onScrubAudition else null,
                    onScrubEnd = if (scrubAuditionEnabled) onScrubEnd else null
                )
                if (!isSimpleMode) {
                    LoudnessHeatStripBar(waveform = record.waveformList)
                }
                if (cuePins.isNotEmpty() && record.durationMs > 0L) {
                    val prevCue = remember(bookmarks, currentPositionMs) {
                        WaveformCuePinClassifier.findPreviousCue(bookmarks, currentPositionMs)
                    }
                    val nextCue = remember(bookmarks, currentPositionMs) {
                        WaveformCuePinClassifier.findNextCue(bookmarks, currentPositionMs)
                    }
                    val studioHaptics = com.example.ui.theme.rememberStudioHaptics()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(Studio.pill)
                                .background(c.surfaceHighlight.copy(alpha = if (prevCue != null) 0.85f else 0.4f))
                                .border(0.65.dp, if (prevCue != null) c.accent.copy(alpha = 0.3f) else c.separator, Studio.pill)
                                .clickable(enabled = prevCue != null, role = Role.Button) {
                                    prevCue?.let {
                                        studioHaptics.tick()
                                        onSeek((it.positionMs.toFloat() / record.durationMs.toFloat()).coerceIn(0f, 1f))
                                    }
                                }
                                .padding(horizontal = 12.dp)
                                .testTag("cue_jump_prev"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = prevCue?.let { "◀ ${it.label.ifBlank { "Cue" }}" } ?: "◀ Prev Cue",
                                style = StudioType.mono,
                                color = if (prevCue != null) c.label else c.labelTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(Studio.pill)
                                .background(c.surfaceHighlight.copy(alpha = if (nextCue != null) 0.85f else 0.4f))
                                .border(0.65.dp, if (nextCue != null) c.accent.copy(alpha = 0.3f) else c.separator, Studio.pill)
                                .clickable(enabled = nextCue != null, role = Role.Button) {
                                    nextCue?.let {
                                        studioHaptics.tick()
                                        onSeek((it.positionMs.toFloat() / record.durationMs.toFloat()).coerceIn(0f, 1f))
                                    }
                                }
                                .padding(horizontal = 12.dp)
                                .testTag("cue_jump_next"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = nextCue?.let { "${it.label.ifBlank { "Cue" }} ▶" } ?: "Next Cue ▶",
                                style = StudioType.mono,
                                color = if (nextCue != null) c.label else c.labelTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = AudioRepository.formatDuration(currentPositionMs),
                        style = StudioType.mono,
                        color = c.labelSecondary
                    )
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (scrubAuditionEnabled) c.accentSoft else Color.Transparent)
                            .border(
                                0.75.dp,
                                if (scrubAuditionEnabled) c.accent else c.separator,
                                Studio.pill
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleScrubAudition(!scrubAuditionEnabled)
                            }
                            .padding(horizontal = 12.dp)
                            .testTag("scrub_audition_toggle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (scrubAuditionEnabled) "Audition On" else "Audition Off",
                            style = StudioType.caption,
                            color = if (scrubAuditionEnabled) c.accent else c.labelSecondary
                        )
                    }
                    var showRemaining by rememberSaveable(record.id) { mutableStateOf(false) }
                    val remainingMs = (record.durationMs - currentPositionMs).coerceAtLeast(0L)
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .clickable(role = Role.Button) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showRemaining = !showRemaining
                            }
                            .semantics {
                                contentDescription = if (showRemaining) {
                                    "Showing time remaining, tap to show total duration"
                                } else {
                                    "Showing total duration, tap to show time remaining"
                                }
                            }
                            .padding(horizontal = 6.dp)
                            .testTag("detail_duration_toggle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (showRemaining) {
                                "-${AudioRepository.formatDuration(remainingMs)}"
                            } else {
                                AudioRepository.formatDuration(record.durationMs)
                            },
                            style = StudioType.mono,
                            color = c.labelSecondary
                        )
                    }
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

                val skipSec = com.example.ui.theme.LocalStudioCustomization.current.clampedSkipIntervalSec
                val skipDeltaMs = skipSec * 1000L
                val studioHaptics = com.example.ui.theme.rememberStudioHaptics()
                IconButton(
                    onClick = {
                        studioHaptics.tick()
                        onSkip(-skipDeltaMs)
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FastRewind,
                        contentDescription = "Rewind ${skipSec}s",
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
                        tint = Studio.onAccent,
                        modifier = Modifier.size(34.dp)
                    )
                }

                IconButton(
                    onClick = {
                        studioHaptics.tick()
                        onSkip(skipDeltaMs)
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FastForward,
                        contentDescription = "Forward ${skipSec}s",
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
                DetailPlayerControlsColumn(
                    playbackSpeed = playbackSpeed,
                    playbackPitch = playbackPitch,
                    isShuffleEnabled = isShuffleEnabled,
                    repeatMode = repeatMode,
                    autoPlayNext = autoPlayNext,
                    abLoopStartMs = abLoopStartMs,
                    abLoopEndMs = abLoopEndMs,
                    isAbLoopEnabled = isAbLoopEnabled,
                    onSpeedChange = onSpeedChange,
                    onPitchChange = onPitchChange,
                    onToggleShuffle = onToggleShuffle,
                    onCycleRepeat = onCycleRepeat,
                    onToggleAutoPlayNext = onToggleAutoPlayNext,
                    onOpenQueue = onOpenQueue,
                    onOpenEqualizer = onOpenEqualizer,
                    onSetAbLoopStart = onSetAbLoopStart,
                    onSetAbLoopEnd = onSetAbLoopEnd,
                    onToggleAbLoop = onToggleAbLoop,
                    onClearAbLoop = onClearAbLoop
                )

                DetailBookmarksSection(
                    durationMs = record.durationMs,
                    currentPositionMs = currentPositionMs,
                    bookmarks = bookmarks,
                    onSeekFraction = onSeek,
                    onAddBookmark = onAddBookmark,
                    onDeleteBookmark = onDeleteBookmark,
                    trackTitle = record.title,
                    onExportMessage = onShowMessage
                )
            }
        }
    }
}
