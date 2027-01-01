package com.example.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.BookmarkEntity
import com.example.domain.PlayerArtworkStyle
import com.example.domain.VisualizerStyle
import com.example.domain.WaveformCuePinClassifier
import com.example.domain.ZenDeckStyle
import com.example.text.LrcCodec
import com.example.ui.components.AlbumCoverArt
import com.example.ui.components.WaveformScrubber
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalStudioCustomization
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.rememberStudioHaptics
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.sp

/**
 * Full-screen distraction-free Turntable & Zen listening overlay sharing live playback state.
 */
@Composable
internal fun ZenTurntablePlayerOverlay(
    record: AudioEntity,
    isPlaying: Boolean,
    playbackProgress: Float,
    currentPositionMs: Long,
    spectrumBands: List<Float>,
    bookmarks: List<BookmarkEntity>,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onSkip: (Long) -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onDismiss: () -> Unit,
    onSelectDeckStyle: ((ZenDeckStyle) -> Unit)? = null,
    onOpenAmbientSoundscapes: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onDismiss)
    val c = Studio.colors
    val custom = LocalStudioCustomization.current
    val reduceMotion = LocalReduceMotion.current
    val haptics = rememberStudioHaptics()
    val skipSec = custom.clampedSkipIntervalSec
    val skipDeltaMs = skipSec * 1000L
    var localDeckStyle by remember(custom.zenDeckStyle) { mutableStateOf(custom.zenDeckStyle) }
    val activeDeck = localDeckStyle
    val bassEnergy = remember(spectrumBands, isPlaying) {
        if (!isPlaying || spectrumBands.isEmpty()) 0f
        else spectrumBands.take(4).average().toFloat().coerceIn(0f, 1f)
    }

    val activeLyricLine = remember(record.lyricsText, currentPositionMs) {
        if (record.lyricsText.isBlank()) null
        else {
            val lines = LrcCodec.parse(record.lyricsText)
            if (lines.isEmpty()) null
            else lines.lastOrNull { (it.startMs ?: Long.MAX_VALUE) <= currentPositionMs }?.text
                ?: lines.firstOrNull()?.text
        }
    }
    val cuePins = remember(bookmarks, record.durationMs) {
        WaveformCuePinClassifier.buildPins(bookmarks, record.durationMs)
    }
    val glowAlpha = if (custom.ambientBassGlowEnabled && !reduceMotion) {
        (0.08f + bassEnergy * 0.24f).coerceIn(0.06f, 0.34f)
    } else 0.08f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(c.background)
            .drawBehind {
                if (custom.ambientBassGlowEnabled && custom.zenAccentRingGlow) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(c.accent.copy(alpha = glowAlpha), Color.Transparent),
                            center = androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height * 0.38f),
                            radius = maxOf(size.width, size.height) * 0.62f
                        )
                    )
                }
            }
            .testTag("zen_turntable_player")
    ) {
        BlurredArtworkBackdrop(albumArtUri = record.albumArtUri)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .widthIn(max = 600.dp)
                .align(Alignment.Center)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = "ZEN TURNTABLE",
                        style = StudioType.mono,
                        color = c.accent
                    )
                    Text(
                        text = "${record.format.uppercase()} · ${AudioRepository.formatDuration(record.durationMs)}",
                        style = StudioType.caption,
                        color = c.labelSecondary
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onOpenAmbientSoundscapes != null) {
                        IconButton(
                            onClick = {
                                haptics.tick()
                                onOpenAmbientSoundscapes()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("zen_ambient_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(c.surfaceHighlight.copy(alpha = 0.85f))
                                    .border(0.75.dp, c.glassStroke, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = "Ambient Soundscapes",
                                    tint = c.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = {
                            haptics.tick()
                            onDismiss()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("zen_player_close_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(c.surfaceHighlight.copy(alpha = 0.85f))
                                .border(0.75.dp, c.glassStroke, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Exit Zen Player",
                                tint = c.label,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.testTag("zen_deck_switcher")
                ) {
                    ZenDeckStyle.entries.forEach { deck ->
                        val selected = deck == activeDeck
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(Studio.pill)
                                .background(if (selected) c.accentSoft else c.surfaceHighlight.copy(alpha = 0.55f))
                                .border(0.75.dp, if (selected) c.accent else c.glassStroke, Studio.pill)
                                .clickable(role = Role.RadioButton) {
                                    haptics.tick()
                                    localDeckStyle = deck
                                    onSelectDeckStyle?.invoke(deck)
                                }
                                .padding(horizontal = 14.dp)
                                .testTag("zen_deck_${deck.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = deck.label,
                                style = StudioType.mono,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) c.accent else c.labelSecondary
                            )
                        }
                    }
                }

                AnimatedContent(
                    targetState = activeDeck,
                    transitionSpec = {
                        if (reduceMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        else fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                    },
                    label = "zen_deck_stage"
                ) { deck ->
                    when (deck) {
                        ZenDeckStyle.VINYL -> PlayerCenterpieceArtwork(
                            albumArtUri = record.albumArtUri,
                            title = record.title,
                            isPlaying = isPlaying,
                            spectrumBands = spectrumBands,
                            style = PlayerArtworkStyle.VINYL_DISC,
                            showRadialVisualizer = true,
                            accentRingGlowOverride = custom.zenAccentRingGlow
                        )
                        ZenDeckStyle.CASSETTE -> CassetteDeckArtwork(
                            title = record.title,
                            artist = record.artist,
                            progress = playbackProgress,
                            isPlaying = isPlaying,
                            bassEnergy = bassEnergy
                        )
                        ZenDeckStyle.MINIMAL_GLASS -> Box(
                            modifier = Modifier
                                .size(224.dp)
                                .shadow(20.dp, RoundedCornerShape(30.dp), spotColor = c.accent.copy(alpha = 0.28f))
                                .clip(RoundedCornerShape(30.dp))
                                .background(c.surfaceHighlight.copy(alpha = 0.6f))
                                .border(1.dp, c.glassSpecularStroke, RoundedCornerShape(30.dp))
                                .padding(10.dp)
                                .testTag("zen_minimal_glass_cover"),
                            contentAlignment = Alignment.Center
                        ) {
                            AlbumCoverArt(
                                albumArtUri = record.albumArtUri,
                                title = record.title,
                                size = 204.dp,
                                cornerRadius = 22.dp
                            )
                        }
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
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
                }

                if (!activeLyricLine.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(c.surfaceHighlight.copy(alpha = if (c.isDark) 0.56f else 0.72f))
                            .border(0.65.dp, c.glassStroke, RoundedCornerShape(16.dp))
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("zen_active_lyric"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = activeLyricLine,
                            style = StudioType.subhead.copy(
                                fontSize = (14f * custom.clampedZenLyricsScale).sp,
                                lineHeight = (20f * custom.clampedZenLyricsScale).sp
                            ),
                            fontWeight = FontWeight.Medium,
                            color = c.label,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                WaveformScrubber(
                    waveform = record.waveformList,
                    progress = playbackProgress,
                    durationMs = record.durationMs,
                    onSeek = onSeek,
                    cuePins = cuePins,
                    lyricsText = record.lyricsText,
                    transcriptText = record.transcriptText,
                    enableZoom = false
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            haptics.tick()
                            onSkipPrevious()
                        },
                        enabled = canSkipPrevious,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Previous track",
                            tint = if (canSkipPrevious) c.label else c.labelTertiary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            haptics.tick()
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
                    val playBrush = remember(c.accent) {
                        Brush.verticalGradient(
                            colors = listOf(lerp(c.accent, Color.White, 0.16f), c.accent)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .shadow(14.dp, CircleShape, spotColor = c.accent.copy(alpha = 0.45f))
                            .clip(CircleShape)
                            .background(brush = playBrush)
                            .border(0.85.dp, Color.White.copy(alpha = 0.30f), CircleShape)
                            .clickable(role = Role.Button) {
                                haptics.confirm()
                                onTogglePlay()
                            }
                            .testTag("zen_play_pause_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Studio.onAccent,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            haptics.tick()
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
                            haptics.tick()
                            onSkipNext()
                        },
                        enabled = canSkipNext,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next track",
                            tint = if (canSkipNext) c.label else c.labelTertiary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}
