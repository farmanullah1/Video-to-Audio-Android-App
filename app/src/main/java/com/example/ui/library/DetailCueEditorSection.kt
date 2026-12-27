package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import com.example.data.AudioEntity
import com.example.data.BookmarkEntity
import com.example.dsp.ChapterMarker
import com.example.export.CaptionAndCueExporter
import com.example.text.CueTimingMath
import com.example.text.ShowNotesBuilder
import com.example.text.SrtCodec
import com.example.text.TranscriptSegment
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.StudioSwitch
import com.example.ui.components.TextAction
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@Composable
internal fun DetailCueEditorSection(
    record: AudioEntity,
    bookmarks: List<BookmarkEntity>,
    chapters: List<ChapterMarker>,
    isBusy: Boolean,
    onSeekToMs: (Long) -> Unit,
    onExportClipSegment: (startMs: Long, endMs: Long) -> Unit,
    onUpdateTranscript: (String) -> Unit,
    onExportSrtContent: (String) -> Unit
) {
    val c = Studio.colors
    var segments by remember(record.id, record.transcriptText) {
        mutableStateOf(SrtCodec.parse(record.transcriptText))
    }
    var undoSnapshot by remember(record.id) { mutableStateOf<String?>(null) }
    var editingCue by remember { mutableStateOf<TranscriptSegment?>(null) }
    var showTranslationDraft by remember { mutableStateOf(false) }
    var includeOriginalInExport by remember { mutableStateOf(true) }
    val translations = remember(record.id) { mutableStateMapOf<Int, String>() }
    var showShowNotesSheet by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val vttLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/vtt")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(CaptionAndCueExporter.toWebVtt(segments).toByteArray(Charsets.UTF_8))
                }
            }
        }
    }
    val cueLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-cue")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    val cue = CaptionAndCueExporter.toCueSheet(
                        title = record.title,
                        artist = record.artist,
                        fileName = record.outputFileName,
                        format = record.format,
                        chapters = chapters
                    )
                    out.write(cue.toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Offline Local Show Notes Card
        GroupedCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable { showShowNotesSheet = true }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("build_show_notes_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Description,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Offline Show Notes Builder",
                            style = StudioType.body,
                            fontWeight = FontWeight.Medium,
                            color = c.label
                        )
                        Text(
                            text = "Generate Markdown or plain-text notes locally",
                            style = StudioType.caption,
                            color = c.labelSecondary
                        )
                    }
                }
                Text(
                    text = "Build",
                    style = StudioType.subhead,
                    fontWeight = FontWeight.SemiBold,
                    color = c.accent
                )
            }
        }

        if (segments.isNotEmpty() || chapters.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (segments.isNotEmpty()) {
                    DetailToolPillButton(
                        icon = Icons.Default.Download,
                        label = "Save .VTT",
                        enabled = true,
                        onClick = {
                            val safe = CueTimingMath.sanitizeExportFileName(record.title, "captions")
                            vttLauncher.launch("$safe.vtt")
                        },
                        modifier = Modifier.weight(1f).testTag("export_vtt_btn")
                    )
                }
                if (chapters.isNotEmpty()) {
                    DetailToolPillButton(
                        icon = Icons.Default.Download,
                        label = "Save .CUE",
                        enabled = true,
                        onClick = {
                            val safe = CueTimingMath.sanitizeExportFileName(record.title, "chapters")
                            cueLauncher.launch("$safe.cue")
                        },
                        modifier = Modifier.weight(1f).testTag("export_cue_btn")
                    )
                }
            }
        }

        if (segments.isNotEmpty()) {
            GroupedCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "TIMED CUES (${segments.size})",
                                style = StudioType.sectionLabel,
                                color = c.labelSecondary
                            )
                            Text(
                                text = "Tap timestamp to jump, edit, or clip",
                                style = StudioType.caption,
                                color = c.labelSecondary
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (undoSnapshot != null) {
                                IconButton(
                                    onClick = {
                                        val prev = undoSnapshot ?: return@IconButton
                                        undoSnapshot = null
                                        segments = SrtCodec.parse(prev)
                                        onUpdateTranscript(prev)
                                    },
                                    modifier = Modifier.size(48.dp).testTag("cue_undo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Undo,
                                        contentDescription = "Undo last cue edit",
                                        tint = c.accent
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showTranslationDraft = !showTranslationDraft },
                                modifier = Modifier.size(48.dp).testTag("toggle_translation_draft_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Translate,
                                    contentDescription = "Toggle local translation draft editor",
                                    tint = if (showTranslationDraft) c.accent else c.labelSecondary
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DetailToolPillButton(
                            icon = Icons.AutoMirrored.Filled.Undo,
                            label = "−0.5s All",
                            enabled = !isBusy,
                            onClick = {
                                undoSnapshot = record.transcriptText
                                val maxDur = record.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                                val shifted = CueTimingMath.shiftSegments(segments, -500L, maxDur)
                                segments = shifted
                                onUpdateTranscript(SrtCodec.formatSrt(shifted).trim())
                            },
                            modifier = Modifier.weight(1f).testTag("cue_shift_minus_btn")
                        )
                        DetailToolPillButton(
                            icon = Icons.Default.PlayArrow,
                            label = "+0.5s All",
                            enabled = !isBusy,
                            onClick = {
                                undoSnapshot = record.transcriptText
                                val maxDur = record.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                                val shifted = CueTimingMath.shiftSegments(segments, 500L, maxDur)
                                segments = shifted
                                onUpdateTranscript(SrtCodec.formatSrt(shifted).trim())
                            },
                            modifier = Modifier.weight(1f).testTag("cue_shift_plus_btn")
                        )
                        DetailToolPillButton(
                            icon = Icons.Default.ContentCut,
                            label = "Merge Short",
                            enabled = !isBusy && segments.size > 1,
                            onClick = {
                                val merged = CueTimingMath.mergeShortCues(segments)
                                if (merged.size != segments.size) {
                                    undoSnapshot = record.transcriptText
                                    segments = merged
                                    onUpdateTranscript(SrtCodec.formatSrt(merged).trim())
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("cue_merge_short_btn")
                        )
                    }

                    if (showTranslationDraft) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.surfaceElevated)
                                .border(0.75.dp, c.glassStroke, RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Local Translation Draft",
                                    style = StudioType.subhead,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.label
                                )
                                StudioSwitch(
                                    checked = includeOriginalInExport,
                                    onCheckedChange = { includeOriginalInExport = it }
                                )
                            }
                            Text(
                                text = if (includeOriginalInExport) {
                                    "Exports bilingual .SRT (original + draft)"
                                } else {
                                    "Exports translated draft lines only"
                                },
                                style = StudioType.caption,
                                color = c.labelSecondary
                            )
                            DetailToolPillButton(
                                icon = Icons.Default.Download,
                                label = "Export Draft .SRT",
                                enabled = translations.values.any { it.isNotBlank() },
                                onClick = {
                                    val srt = ShowNotesBuilder.buildBilingualSrt(
                                        segments = segments,
                                        translations = translations,
                                        includeOriginal = includeOriginalInExport
                                    )
                                    onExportSrtContent(srt)
                                },
                                modifier = Modifier.fillMaxWidth().testTag("export_bilingual_srt_button")
                            )
                        }
                    }

                    segments.take(60).forEachIndexed { idx, seg ->
                        if (idx > 0) Hairline()
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(Studio.pill)
                                        .background(c.accent.copy(alpha = 0.12f))
                                        .clickable { onSeekToMs(seg.startMs) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                        .testTag("cue_jump_chip_$idx"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Jump to cue",
                                        tint = c.accent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "${ShowNotesBuilder.formatTime(seg.startMs)} → ${ShowNotesBuilder.formatTime(seg.endMs)}",
                                        style = StudioType.mono,
                                        fontSize = 10.5.sp,
                                        color = c.accent
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { editingCue = seg },
                                        modifier = Modifier.size(48.dp).testTag("cue_edit_button_$idx")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Edit cue",
                                            tint = c.labelSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onExportClipSegment(seg.startMs, seg.endMs) },
                                        enabled = !isBusy && seg.endMs > seg.startMs + 200L,
                                        modifier = Modifier.size(48.dp).testTag("cue_clip_button_$idx")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCut,
                                            contentDescription = "Export segment as clip",
                                            tint = if (!isBusy) c.accent else c.labelTertiary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            Text(
                                text = seg.text,
                                style = StudioType.footnote,
                                color = c.label,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )

                            if (showTranslationDraft) {
                                OutlinedTextField(
                                    value = translations[seg.id].orEmpty(),
                                    onValueChange = { translations[seg.id] = it },
                                    placeholder = { Text("Type translation draft…") },
                                    singleLine = false,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = studioTextFieldColors()
                                )
                            }
                        }
                    }
                    if (segments.size > 60) {
                        Text(
                            text = "Showing first 60 of ${segments.size} cues. Full text stays editable above.",
                            style = StudioType.caption,
                            color = c.labelSecondary
                        )
                    }
                }
            }
        }
    }

    editingCue?.let { cue ->
        CueQuickEditDialog(
            cue = cue,
            maxDurationMs = record.durationMs.coerceAtLeast(cue.endMs + 5000L),
            onSave = { updated ->
                undoSnapshot = record.transcriptText
                val nextList = segments.map { if (it.id == cue.id) updated else it }
                    .sortedBy { it.startMs }
                    .mapIndexed { idx, s -> s.copy(id = idx + 1) }
                segments = nextList
                onUpdateTranscript(SrtCodec.formatSrt(nextList).trim())
                editingCue = null
            },
            onDismiss = { editingCue = null }
        )
    }

    if (showShowNotesSheet) {
        DetailShowNotesSheet(
            record = record,
            chapters = chapters,
            bookmarks = bookmarks,
            onDismiss = { showShowNotesSheet = false }
        )
    }
}

@Composable
private fun CueQuickEditDialog(
    cue: TranscriptSegment,
    maxDurationMs: Long,
    onSave: (TranscriptSegment) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    var text by remember(cue) { mutableStateOf(cue.text) }
    var startMs by remember(cue) { mutableStateOf(cue.startMs) }
    var endMs by remember(cue) { mutableStateOf(cue.endMs) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceElevated,
        shape = Studio.cardShape,
        title = { Text("Edit Cue #${cue.id}", style = StudioType.title, color = c.label) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Start: ${ShowNotesBuilder.formatTime(startMs)}", style = StudioType.mono, color = c.accent)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextAction(text = "-0.5s", onClick = { startMs = (startMs - 500L).coerceAtLeast(0L) })
                        TextAction(text = "+0.5s", onClick = { startMs = (startMs + 500L).coerceAtMost((endMs - 200L).coerceAtLeast(0L)) })
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("End: ${ShowNotesBuilder.formatTime(endMs)}", style = StudioType.mono, color = c.accent)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextAction(text = "-0.5s", onClick = { endMs = (endMs - 500L).coerceAtLeast(startMs + 200L) })
                        TextAction(text = "+0.5s", onClick = { endMs = (endMs + 500L).coerceAtMost(maxDurationMs) })
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Cue Text") },
                    modifier = Modifier.fillMaxWidth().testTag("cue_edit_text_input"),
                    colors = studioTextFieldColors()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val safeText = text.trim()
                    if (safeText.isNotEmpty() && endMs > startMs) {
                        onSave(cue.copy(startMs = startMs, endMs = endMs, text = safeText))
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Save", color = c.accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel", color = c.labelSecondary)
            }
        }
    )
}
