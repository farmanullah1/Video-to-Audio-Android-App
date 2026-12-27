package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.BookmarkEntity
import com.example.dsp.AutoFadeAndTrimMath
import com.example.dsp.ChapterMarker
import com.example.dsp.SilenceDetector
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.TextAction
import com.example.ui.components.WaveformScrubber
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailTrimChaptersSection(
    record: AudioEntity,
    isBusy: Boolean,
    playbackProgress: Float,
    currentPositionMs: Long,
    isTrimPreviewPlaying: Boolean,
    manualSplitMarkersMs: List<Long>,
    bookmarks: List<BookmarkEntity>,
    onSeek: (Float) -> Unit,
    onToggleTrimPreview: (startMs: Long, endMs: Long) -> Unit,
    onTrimAndSave: (startMs: Long, endMs: Long) -> Unit,
    onAddSplitMarker: (Long) -> Unit,
    onRemoveSplitMarker: (Long) -> Unit,
    onClearSplitMarkers: () -> Unit,
    onSplitChapters: (List<ChapterMarker>) -> Unit,
    onExportChaptersCue: (List<ChapterMarker>) -> Unit,
    onExportChaptersSrt: (List<ChapterMarker>) -> Unit,
    gainEnvelope: com.example.dsp.GainEnvelopeConfig = com.example.dsp.GainEnvelopeConfig(),
    onGainEnvelopeChange: (com.example.dsp.GainEnvelopeConfig) -> Unit = {},
    trimStartMs: Long = 0L,
    trimEndMs: Long = record.durationMs,
    onTrimRangeChange: (startMs: Long, endMs: Long) -> Unit = { _, _ -> },
    chapterTitles: Map<Long, String> = emptyMap(),
    onRenameChapter: (markerMs: Long, title: String) -> Unit = { _, _ -> }
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    val maxDuration = record.durationMs.toFloat().coerceAtLeast(1000f)
    val safeSliderRange = remember(trimStartMs, trimEndMs, maxDuration) {
        val s = trimStartMs.toFloat().coerceIn(0f, maxDuration)
        val e = trimEndMs.toFloat().coerceIn(s, maxDuration)
        s..e
    }
    var renamingChapter by remember { mutableStateOf<ChapterMarker?>(null) }
    var renameDraft by remember { mutableStateOf("") }

    var detectedChapters by remember(record.id, record.durationMs) {
        mutableStateOf(SilenceDetector.detectChapters(File(record.filePath), record.durationMs))
    }
    var isScanningSilence by remember(record.id) { mutableStateOf(false) }

    LaunchedEffect(record.id, record.filePath, record.durationMs) {
        isScanningSilence = true
        detectedChapters = SilenceDetector.detectSilenceChapters(File(record.filePath), record.durationMs)
        isScanningSilence = false
    }

    val effectiveChapters = remember(detectedChapters, manualSplitMarkersMs, record.durationMs, chapterTitles) {
        val base = if (manualSplitMarkersMs.isNotEmpty() && record.durationMs > 0L) {
            val points = (listOf(0L) + manualSplitMarkersMs.filter { it in 1L until record.durationMs }.sorted() + listOf(record.durationMs)).distinct()
            points.zipWithNext().mapIndexed { idx, (start, end) ->
                ChapterMarker(
                    index = idx + 1,
                    startMs = start,
                    endMs = end,
                    title = "Part ${idx + 1}"
                )
            }
        } else {
            detectedChapters
        }
        base.map { ch ->
            val custom = chapterTitles[ch.startMs]
            if (!custom.isNullOrBlank()) ch.copy(title = custom) else ch
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        GroupedCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(text = "PRECISION AUDIO CUTTER", style = StudioType.sectionLabel, color = c.labelSecondary)

                WaveformScrubber(
                    waveform = record.waveformList,
                    progress = playbackProgress,
                    durationMs = record.durationMs,
                    trimStartFraction = safeSliderRange.start / maxDuration,
                    trimEndFraction = safeSliderRange.endInclusive / maxDuration,
                    onSeek = onSeek
                )

                RangeSlider(
                    value = safeSliderRange,
                    onValueChange = { onTrimRangeChange(it.start.toLong(), it.endInclusive.toLong()) },
                    valueRange = 0f..maxDuration,
                    colors = SliderDefaults.colors(
                        thumbColor = c.accent,
                        activeTrackColor = c.accent,
                        inactiveTrackColor = c.separator
                    )
                )

                // Precision ±100ms nudge controls for start/end trim handles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val durMs = maxDuration.toLong()
                    DetailToolPillButton(
                        icon = Icons.Default.ContentCut,
                        label = "S −.1s",
                        enabled = !isBusy && safeSliderRange.start >= 100f,
                        onClick = {
                            onTrimRangeChange((safeSliderRange.start.toLong() - 100L).coerceAtLeast(0L), safeSliderRange.endInclusive.toLong())
                        },
                        modifier = Modifier.weight(1f).testTag("trim_start_minus_100")
                    )
                    DetailToolPillButton(
                        icon = Icons.Default.ContentCut,
                        label = "S +.1s",
                        enabled = !isBusy && (safeSliderRange.endInclusive - safeSliderRange.start) >= 600f,
                        onClick = {
                            onTrimRangeChange((safeSliderRange.start.toLong() + 100L).coerceAtMost(safeSliderRange.endInclusive.toLong() - 500L), safeSliderRange.endInclusive.toLong())
                        },
                        modifier = Modifier.weight(1f).testTag("trim_start_plus_100")
                    )
                    DetailToolPillButton(
                        icon = Icons.Default.ContentCut,
                        label = "E −.1s",
                        enabled = !isBusy && (safeSliderRange.endInclusive - safeSliderRange.start) >= 600f,
                        onClick = {
                            onTrimRangeChange(safeSliderRange.start.toLong(), (safeSliderRange.endInclusive.toLong() - 100L).coerceAtLeast(safeSliderRange.start.toLong() + 500L))
                        },
                        modifier = Modifier.weight(1f).testTag("trim_end_minus_100")
                    )
                    DetailToolPillButton(
                        icon = Icons.Default.ContentCut,
                        label = "E +.1s",
                        enabled = !isBusy && safeSliderRange.endInclusive <= (durMs - 100L),
                        onClick = {
                            onTrimRangeChange(safeSliderRange.start.toLong(), (safeSliderRange.endInclusive.toLong() + 100L).coerceAtMost(durMs))
                        },
                        modifier = Modifier.weight(1f).testTag("trim_end_plus_100")
                    )
                }

                SecondaryButton(
                    text = "Snap to Non-Silent Bounds",
                    icon = Icons.Default.AutoAwesome,
                    enabled = !isBusy && record.waveformList.isNotEmpty(),
                    onClick = {
                        val bounds = AutoFadeAndTrimMath.findActiveContentBounds(
                            waveform = record.waveformList,
                            durationMs = record.durationMs.coerceAtLeast(1000L),
                            threshold = 0.055f,
                            padMs = 150L
                        )
                        if (bounds != null) {
                            onTrimRangeChange(bounds.first, bounds.second)
                        }
                    },
                    modifier = Modifier.testTag("trim_silence_bounds_btn")
                )

                SecondaryButton(
                    text = "Clip Peak 30s Ringtone",
                    icon = Icons.Default.AutoAwesome,
                    enabled = !isBusy && record.durationMs >= 1000L && record.waveformList.isNotEmpty(),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val peak = com.example.dsp.AudioInsightsMath.findPeakWindowFromWaveform(
                            waveform = record.waveformList,
                            durationMs = record.durationMs,
                            windowMs = 30_000L
                        )
                        onTrimRangeChange(peak.startMs, peak.endMs)
                        onTrimAndSave(peak.startMs, peak.endMs)
                    },
                    modifier = Modifier.testTag("clip_peak_ringtone_btn")
                )

                val silentRegions = remember(record.waveformList, record.durationMs) {
                    com.example.dsp.AudioKeyAndStatsAnalyzer.findSilentRegionsFromWaveform(
                        waveform = record.waveformList,
                        durationMs = record.durationMs
                    )
                }
                if (silentRegions.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "JUMP TO SILENCE (${silentRegions.size})",
                            style = StudioType.caption,
                            color = c.labelSecondary
                        )
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(silentRegions.indices.toList()) { idx ->
                                val region = silentRegions[idx]
                                Row(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(Studio.pill)
                                        .background(c.surfaceElevated)
                                        .border(0.75.dp, c.separator, Studio.pill)
                                        .clickable {
                                            val frac = if (record.durationMs > 0L) {
                                                (region.startMs.toFloat() / record.durationMs.toFloat()).coerceIn(0f, 1f)
                                            } else 0f
                                            onSeek(frac)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                        .testTag("trim_silence_jump_$idx"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = AudioRepository.formatDuration(region.startMs),
                                        style = StudioType.mono,
                                        color = c.labelSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                if (bookmarks.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(bookmarks, key = { it.id }) { bm ->
                            val timeStr = AudioRepository.formatDuration(bm.positionMs)
                            val label = if (bm.label.isNotBlank() && !bm.label.startsWith("Pin @")) {
                                "$timeStr · ${bm.label}"
                            } else {
                                timeStr
                            }
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(c.accentSoft)
                                    .border(0.75.dp, c.accent.copy(alpha = 0.25f), Studio.pill)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val frac = if (record.durationMs > 0L) {
                                            (bm.positionMs.toFloat() / record.durationMs.toFloat()).coerceIn(0f, 1f)
                                        } else 0f
                                        onSeek(frac)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("trim_bookmark_chip_${bm.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Bookmark,
                                    contentDescription = "Seek to bookmark",
                                    tint = c.accent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = label,
                                    style = StudioType.mono,
                                    color = c.accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(text = "Start", style = StudioType.caption, color = c.labelSecondary)
                        Text(text = AudioRepository.formatDuration(safeSliderRange.start.toLong()), style = StudioType.mono, color = c.label)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = "Length", style = StudioType.caption, color = c.labelSecondary)
                        Text(
                            text = AudioRepository.formatDuration((safeSliderRange.endInclusive - safeSliderRange.start).toLong()),
                            style = StudioType.mono,
                            color = c.accent
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(text = "End", style = StudioType.caption, color = c.labelSecondary)
                        Text(text = AudioRepository.formatDuration(safeSliderRange.endInclusive.toLong()), style = StudioType.mono, color = c.label)
                    }
                }

                SecondaryButton(
                    text = if (isTrimPreviewPlaying) "Stop Range Preview" else "Preview Selection Loop",
                    icon = if (isTrimPreviewPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                    enabled = !isBusy && (safeSliderRange.endInclusive - safeSliderRange.start >= 500f),
                    onClick = {
                        onToggleTrimPreview(safeSliderRange.start.toLong(), safeSliderRange.endInclusive.toLong())
                    },
                    modifier = Modifier.testTag("trim_preview_button")
                )

                PrimaryButton(
                    text = if (isBusy) "Saving Trimmed Clip..." else "Save Trimmed Clip",
                    enabled = !isBusy && (safeSliderRange.endInclusive - safeSliderRange.start >= 500f),
                    onClick = {
                        onTrimAndSave(safeSliderRange.start.toLong(), safeSliderRange.endInclusive.toLong())
                    }
                )
            }
        }

        GroupedCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (manualSplitMarkersMs.isNotEmpty()) {
                            "MANUAL SPLIT SEGMENTS (${effectiveChapters.size})"
                        } else {
                            "CHAPTER MILESTONES (${effectiveChapters.size})"
                        },
                        style = StudioType.sectionLabel,
                        color = c.labelSecondary
                    )
                    if (isScanningSilence) {
                        Text(
                            text = "Scanning pauses...",
                            style = StudioType.caption,
                            color = c.accent
                        )
                    } else if (manualSplitMarkersMs.isNotEmpty()) {
                        TextAction(text = "Clear Markers", onClick = onClearSplitMarkers)
                    }
                }

                val targetPosForMarker = if (currentPositionMs in 500L..(record.durationMs - 500L)) {
                    currentPositionMs
                } else {
                    (playbackProgress * record.durationMs).toLong().coerceIn(0L, record.durationMs)
                }

                DetailToolPillButton(
                    icon = Icons.Default.Add,
                    label = "Split Marker @ ${AudioRepository.formatDuration(targetPosForMarker)}",
                    enabled = !isBusy && record.durationMs >= 1500L,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onAddSplitMarker(targetPosForMarker)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_split_marker_button")
                )

                if (manualSplitMarkersMs.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        manualSplitMarkersMs.forEach { markerMs ->
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(c.accentSoft)
                                    .clickable { onRemoveSplitMarker(markerMs) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = AudioRepository.formatDuration(markerMs),
                                    style = StudioType.mono,
                                    color = c.accent
                                )
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove marker",
                                    tint = c.accent,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }

                effectiveChapters.forEachIndexed { i, chapter ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                val fraction = if (record.durationMs > 0) {
                                    (chapter.startMs.toFloat() / record.durationMs.toFloat()).coerceIn(0f, 1f)
                                } else 0f
                                onSeek(fraction)
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Bookmark, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                            Text(
                                text = chapter.title,
                                style = StudioType.body,
                                color = c.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "${AudioRepository.formatDuration(chapter.startMs)} – ${AudioRepository.formatDuration(chapter.endMs)}",
                            style = StudioType.mono,
                            color = c.labelSecondary,
                            maxLines = 1
                        )
                        IconButton(
                            onClick = {
                                renamingChapter = chapter
                                renameDraft = chapter.title
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("rename_chapter_btn_${chapter.index}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Rename chapter ${chapter.title}",
                                tint = c.accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (i < effectiveChapters.lastIndex) Hairline()
                }

                if (effectiveChapters.size >= 2) {
                    PrimaryButton(
                        text = if (isBusy) "Splitting Chapters..." else "Split into ${effectiveChapters.size} Tracks",
                        icon = Icons.Default.ContentCut,
                        enabled = !isBusy,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSplitChapters(effectiveChapters)
                        },
                        modifier = Modifier.testTag("split_tracks_button")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DetailToolPillButton(
                        icon = Icons.Default.Download,
                        label = "Export .CUE",
                        enabled = effectiveChapters.isNotEmpty(),
                        onClick = { onExportChaptersCue(effectiveChapters) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_chapters_cue_button")
                    )
                    DetailToolPillButton(
                        icon = Icons.Default.Download,
                        label = "Export .SRT",
                        enabled = effectiveChapters.isNotEmpty(),
                        onClick = { onExportChaptersSrt(effectiveChapters) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_chapters_srt_button")
                    )
                }
            }
        }

        com.example.ui.components.GainEnvelopeEditorCard(
            durationMs = record.durationMs.coerceAtLeast(1000L),
            waveform = record.waveformList,
            envelope = gainEnvelope,
            onEnvelopeChange = onGainEnvelopeChange,
            onResetEnvelope = { onGainEnvelopeChange(com.example.dsp.GainEnvelopeConfig()) }
        )
    }

    renamingChapter?.let { ch ->
        AlertDialog(
            onDismissRequest = { renamingChapter = null },
            containerColor = c.surfaceElevated,
            title = { Text("Rename Chapter", style = StudioType.title, color = c.label) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    label = { Text("Chapter Title") },
                    singleLine = true,
                    colors = com.example.ui.components.studioTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("chapter_rename_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameChapter(ch.startMs, renameDraft.trim())
                        renamingChapter = null
                    }
                ) {
                    Text("Save", color = c.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingChapter = null }) {
                    Text("Cancel", color = c.labelSecondary)
                }
            }
        )
    }
}
