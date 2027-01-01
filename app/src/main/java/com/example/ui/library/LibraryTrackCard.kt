package com.example.ui.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Queue
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.ui.components.AlbumCoverArt
import com.example.ui.components.AnimatedPlayingEqualizerBars
import com.example.ui.components.GroupedCard
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.StudioProgress
import com.example.domain.AudioQualityScorer
import com.example.domain.AudioQualityTier
import com.example.domain.LibraryDensity
import com.example.domain.TrackCardBadge
import com.example.ui.theme.LocalStudioCustomization
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun LibraryTrackCard(
    record: AudioEntity,
    isThisCurrent: Boolean,
    isThisPlaying: Boolean,
    playbackProgress: Float,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    isDetailFocused: Boolean,
    aiBusyTrackId: Long?,
    aiQueuedTrackIds: Set<Long>,
    onCardClick: () -> Unit,
    onSelectionToggle: (Boolean) -> Unit,
    onTogglePlay: () -> Unit,
    onToggleFavorite: (Boolean) -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onShare: () -> Unit,
    onExportToMusic: () -> Unit,
    onDelete: () -> Unit,
    versionTag: String = "",
    onCardDoubleClick: (() -> Unit)? = null,
    onCardLongClick: (() -> Unit)? = null
) {
    val c = Studio.colors
    val custom = LocalStudioCustomization.current
    val compact = custom.libraryDensity == LibraryDensity.COMPACT
    val badges = custom.visibleCardBadges
    var menuExpanded by remember { mutableStateOf(false) }
    val badgeShape = remember { RoundedCornerShape(6.dp) }
    val quality = remember(record.id, record.format, record.sampleRateHz, record.bitrateKbps, record.channels, record.waveformPoints) {
        AudioQualityScorer.analyzeTrack(record)
    }

    GroupedCard(
        accentTint = if (isThisCurrent) c.accent else null,
        elevated = isThisCurrent,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isDetailFocused) {
                    Modifier.border(1.5.dp, c.accent, Studio.cardShape)
                } else Modifier
            )
            .semantics {
                contentDescription = "${record.title}, ${record.format.uppercase()}, ${AudioRepository.formatDuration(record.durationMs)}"
            }
            .then(
                if (onCardDoubleClick != null || onCardLongClick != null) {
                    Modifier.combinedClickable(
                        onClick = onCardClick,
                        onDoubleClick = onCardDoubleClick,
                        onLongClick = onCardLongClick
                    )
                } else {
                    Modifier.clickable(onClick = onCardClick)
                }
            )
            .testTag("audio_card_${record.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 12.dp else 14.dp, vertical = if (compact) 8.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 12.dp)
            ) {
                if (isSelectionMode) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = onSelectionToggle,
                        colors = CheckboxDefaults.colors(
                            checkedColor = c.accent,
                            uncheckedColor = c.labelSecondary
                        )
                    )
                } else {
                    val artSize = if (compact) 42.dp else 48.dp
                    val artCorner = if (compact) 11.dp else 14.dp
                    val artShape = remember(artCorner) { RoundedCornerShape(artCorner) }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(artShape)
                            .clickable(onClick = onTogglePlay)
                            .testTag("library_play_${record.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (custom.showLibraryAlbumArt) {
                            AlbumCoverArt(
                                albumArtUri = record.albumArtUri,
                                title = record.title,
                                size = artSize,
                                cornerRadius = artCorner
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        if (isThisPlaying) c.accent.copy(alpha = 0.68f)
                                        else Color.Black.copy(alpha = 0.24f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isThisPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isThisPlaying) "Pause" else "Play",
                                    tint = if (isThisPlaying) Studio.onAccent else Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(if (compact) 38.dp else 42.dp)
                                    .clip(CircleShape)
                                    .background(if (isThisPlaying) c.accent else c.accentSoft)
                                    .border(0.75.dp, c.accent.copy(alpha = 0.35f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isThisPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isThisPlaying) "Pause" else "Play",
                                    tint = if (isThisPlaying) Studio.onAccent else c.accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isThisCurrent) {
                            AnimatedPlayingEqualizerBars(
                                isPlaying = isThisPlaying,
                                tint = c.accent,
                                modifier = Modifier
                                    .size(width = 14.dp, height = 14.dp)
                                    .testTag("library_eq_bars_${record.id}")
                            )
                        }
                        Text(
                            text = record.title,
                            style = StudioType.headline,
                            color = if (isThisCurrent) c.accent else c.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    if (custom.showLibraryArtistLine && record.artist.isNotBlank() && !record.artist.equals("Unknown Artist", ignoreCase = true)) {
                        Text(
                            text = record.artist,
                            style = StudioType.caption,
                            color = c.labelSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("track_artist_${record.id}")
                        )
                    }
                    val showFormat = TrackCardBadge.FORMAT in badges
                    val showDuration = TrackCardBadge.DURATION in badges
                    val showSize = TrackCardBadge.SIZE in badges
                    val showTags = custom.showLibraryTagPills && TrackCardBadge.TAGS in badges
                    val showTextDots = custom.showLibraryTagPills && TrackCardBadge.TEXT_DOT in badges
                    val showBitrate = TrackCardBadge.BITRATE in badges && record.bitrateKbps > 0
                    val showSampleRate = TrackCardBadge.SAMPLE_RATE in badges && record.sampleRateHz > 0
                    val showChannels = TrackCardBadge.CHANNELS in badges && record.channels > 0
                    if (showFormat || showDuration || showSize || showBitrate || showSampleRate || showChannels || (showTags && record.collectionName.isNotBlank())) {
                        FlowRow(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (showFormat) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterVertically)
                                        .clip(badgeShape)
                                        .background(c.accentSoft)
                                        .border(0.6.dp, c.accent.copy(alpha = 0.26f), badgeShape)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = record.format.uppercase(),
                                        style = StudioType.mono,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = c.accent
                                    )
                                }
                                if (!compact && (quality.tier == AudioQualityTier.HI_RES || quality.tier == AudioQualityTier.LOSSLESS)) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.CenterVertically)
                                            .clip(badgeShape)
                                            .background(c.success.copy(alpha = 0.14f))
                                            .padding(horizontal = 5.dp, vertical = 2.dp)
                                            .testTag("track_tier_${record.id}")
                                    ) {
                                        Text(
                                            text = quality.tier.label,
                                            style = StudioType.mono,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = c.success
                                        )
                                    }
                                }
                                if (!compact && quality.shortSpec.isNotBlank()) {
                                    Text(
                                        text = quality.shortSpec,
                                        style = StudioType.mono,
                                        fontSize = 10.sp,
                                        color = c.labelTertiary,
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    )
                                }
                            }
                            if (showDuration) {
                                Text(
                                    text = AudioRepository.formatDuration(record.durationMs),
                                    style = StudioType.mono,
                                    color = c.labelSecondary
                                )
                            }
                            if (showSize) {
                                Text(
                                    text = "• ${AudioRepository.formatFileSize(record.fileSizeBytes)}",
                                    style = StudioType.mono,
                                    color = c.labelSecondary
                                )
                            }
                            if (showBitrate) {
                                Text(
                                    text = "${record.bitrateKbps} kbps",
                                    style = StudioType.mono,
                                    fontSize = 10.sp,
                                    color = c.labelTertiary,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                            }
                            if (showSampleRate) {
                                val khz = record.sampleRateHz / 1000.0
                                val label = if (khz % 1.0 == 0.0) "${khz.toInt()} kHz" else String.format(java.util.Locale.US, "%.1f kHz", khz)
                                Text(
                                    text = label,
                                    style = StudioType.mono,
                                    fontSize = 10.sp,
                                    color = c.labelTertiary,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                            }
                            if (showChannels) {
                                Text(
                                    text = if (record.channels == 1) "Mono" else if (record.channels == 2) "Stereo" else "${record.channels}ch",
                                    style = StudioType.mono,
                                    fontSize = 10.sp,
                                    color = c.labelTertiary,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                            }
                            if (showTags && record.collectionName.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Folder,
                                        contentDescription = null,
                                        tint = c.accent,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = record.collectionName,
                                        style = StudioType.caption,
                                        color = c.accent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    val isAiBusy = record.id == aiBusyTrackId
                    val isAiQueued = !isAiBusy && (record.id in aiQueuedTrackIds)
                    val hasSrt = showTextDots && record.transcriptText.isNotBlank()
                    val hasLrc = showTextDots && record.lyricsText.isNotBlank()
                    val hasAiSummary = showTags && (record.aiSummary.isNotBlank() || record.smartTagList.isNotEmpty())
                    val hasVersion = versionTag.isNotBlank()
                    if (isAiBusy || isAiQueued || hasSrt || hasLrc || hasAiSummary || hasVersion) {
                        FlowRow(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isAiBusy) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(c.accentSoft)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                        .testTag("library_ai_busy_${record.id}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(10.dp),
                                        strokeWidth = 1.5.dp,
                                        color = c.accent
                                    )
                                    Text(
                                        text = "Gemini AI...",
                                        style = StudioType.mono,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = c.accent
                                    )
                                }
                            } else if (isAiQueued) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(c.surface)
                                        .border(0.75.dp, c.separator, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                        .testTag("library_ai_queued_${record.id}")
                                ) {
                                    Text(
                                        text = "AI Queued",
                                        style = StudioType.mono,
                                        fontSize = 10.sp,
                                        color = c.labelSecondary
                                    )
                                }
                            }
                            if (hasSrt) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(c.success.copy(alpha = 0.14f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "SRT",
                                        style = StudioType.mono,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = c.success
                                    )
                                }
                            }
                            if (hasLrc) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(c.success.copy(alpha = 0.14f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "LRC",
                                        style = StudioType.mono,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = c.success
                                    )
                                }
                            }
                            if (hasAiSummary) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(c.accentSoft)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = c.accent,
                                        modifier = Modifier.size(10.dp)
                                    )
                                    Text(
                                        text = "AI",
                                        style = StudioType.mono,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = c.accent
                                    )
                                }
                            }
                            if (hasVersion) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(c.accentSoft)
                                        .border(0.75.dp, c.accent.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                        .testTag("track_version_badge_${record.id}")
                                ) {
                                    Text(
                                        text = versionTag.trim(),
                                        style = StudioType.mono,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = c.accent
                                    )
                                }
                            }
                            if (quality.hasPeakWarning) {
                                Box(
                                    modifier = Modifier
                                        .clip(badgeShape)
                                        .background(c.warning.copy(alpha = 0.16f))
                                        .padding(horizontal = 5.dp, vertical = 2.dp)
                                        .testTag("track_peak_warn_${record.id}")
                                ) {
                                    Text(
                                        text = "Peak Hot",
                                        style = StudioType.mono,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = c.warning
                                    )
                                }
                            }
                        }
                    }
                }

                if (!isSelectionMode) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onToggleFavorite(!record.favorite) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (record.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = if (record.favorite) "Remove from Favorites" else "Add to Favorites",
                                tint = if (record.favorite) c.danger else c.labelTertiary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Box {
                            IconButton(
                                onClick = { menuExpanded = true },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "Track actions",
                                    tint = c.labelSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                                containerColor = c.surfaceElevated
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Play Next", style = StudioType.subhead, color = c.label) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null, tint = c.accent) },
                                    onClick = {
                                        menuExpanded = false
                                        onPlayNext()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Add to Queue", style = StudioType.subhead, color = c.label) },
                                    leadingIcon = { Icon(Icons.Default.Queue, null, tint = c.accent) },
                                    onClick = {
                                        menuExpanded = false
                                        onAddToQueue()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Share Audio", style = StudioType.subhead, color = c.label) },
                                    leadingIcon = { Icon(Icons.Default.Share, null, tint = c.accent) },
                                    onClick = {
                                        menuExpanded = false
                                        onShare()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Export to Music", style = StudioType.subhead, color = c.label) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, null, tint = c.accent) },
                                    onClick = {
                                        menuExpanded = false
                                        onExportToMusic()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete", style = StudioType.subhead, color = c.danger) },
                                    leadingIcon = { Icon(Icons.Default.DeleteOutline, null, tint = c.danger) },
                                    onClick = {
                                        menuExpanded = false
                                        onDelete()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            val waveform = record.waveformList
            if (!compact && waveform.size >= 8) {
                MiniWaveformStrip(
                    waveform = waveform,
                    progress = if (isThisCurrent) playbackProgress.coerceIn(0f, 1f) else 0f,
                    isActive = isThisCurrent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                        .testTag("library_mini_wave_${record.id}")
                )
            } else if (isThisCurrent && playbackProgress > 0f) {
                StudioProgress(fraction = playbackProgress)
            }
        }
    }
}

@Composable
private fun MiniWaveformStrip(
    waveform: List<Float>,
    progress: Float,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val activeColor = c.accent
    val inactiveColor = if (isActive) {
        c.labelTertiary.copy(alpha = 0.36f)
    } else {
        c.labelTertiary.copy(alpha = 0.24f)
    }
    val sampled = remember(waveform) {
        val targetBars = 48
        if (waveform.size <= targetBars) waveform
        else List(targetBars) { i ->
            val start = (i * waveform.size) / targetBars
            val end = (((i + 1) * waveform.size) / targetBars).coerceAtLeast(start + 1).coerceAtMost(waveform.size)
            var maxAmp = 0f
            for (j in start until end) {
                val a = kotlin.math.abs(waveform[j])
                if (a > maxAmp) maxAmp = a
            }
            maxAmp.coerceIn(0.06f, 1f)
        }
    }

    Box(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val cy = h / 2f
            val count = sampled.size.coerceAtLeast(1)
            val step = w / count.toFloat()
            val strokeW = (step * 0.56f).coerceIn(1.5.dp.toPx(), 3.dp.toPx())
            val maxHalf = (h * 0.44f).coerceAtLeast(2f)

            onDrawBehind {
                for (i in sampled.indices) {
                    val x = (i + 0.5f) * step
                    val frac = i.toFloat() / count.toFloat()
                    val amp = sampled[i].coerceIn(0.08f, 1f)
                    val half = amp * maxHalf
                    drawLine(
                        color = if (isActive && frac <= progress) activeColor else inactiveColor,
                        start = Offset(x, cy - half),
                        end = Offset(x, cy + half),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    )
}

@Composable
internal fun LibraryEmptyState(
    hasAnyRecords: Boolean,
    bottomClearance: Dp,
    onNavigateToConvert: () -> Unit,
    onResetAllFilters: () -> Unit
) {
    val c = Studio.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = bottomClearance)
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center
    ) {
        GroupedCard(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .padding(vertical = 12.dp),
            elevated = true
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                if (!hasAnyRecords) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(176.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(0.75.dp, c.glassStroke, RoundedCornerShape(16.dp))
                    ) {
                        val context = androidx.compose.ui.platform.LocalContext.current
                        val previewPainter = if (androidx.compose.ui.platform.LocalInspectionMode.current) {
                            painterResource(id = R.drawable.img_empty_library_vinyl)
                        } else {
                            null
                        }
                        val req = remember(context) {
                            coil.request.ImageRequest.Builder(context)
                                .data(R.drawable.img_empty_library_vinyl)
                                .crossfade(180)
                                .build()
                        }
                        coil.compose.AsyncImage(
                            model = req,
                            contentDescription = "Minimal smoked-glass vinyl record artwork",
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            c.background.copy(alpha = if (c.isDark) 0.36f else 0.08f)
                                        )
                                    )
                                )
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(c.accentSoft)
                            .border(0.75.dp, c.accent.copy(alpha = 0.30f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Audiotrack,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                Text(
                    text = if (!hasAnyRecords) "No Audio Tracks Yet" else "No Matching Tracks",
                    style = StudioType.title,
                    color = c.label,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (!hasAnyRecords) {
                        "Convert a video or load a sample clip in the Convert tab to build your library."
                    } else {
                        "Try clearing your search query or resetting active filter chips."
                    },
                    style = StudioType.subhead,
                    color = c.labelSecondary,
                    textAlign = TextAlign.Center
                )
                if (!hasAnyRecords) {
                    PrimaryButton(
                        text = "Go to Converter",
                        onClick = onNavigateToConvert
                    )
                } else {
                    SecondaryButton(
                        text = "Reset All Filters",
                        onClick = onResetAllFilters,
                        modifier = Modifier.testTag("library_reset_filters_button")
                    )
                }
            }
        }
    }
}
