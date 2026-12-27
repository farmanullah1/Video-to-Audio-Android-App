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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioRepository
import com.example.data.BookmarkEntity
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailBookmarksSection(
    durationMs: Long,
    currentPositionMs: Long,
    bookmarks: List<BookmarkEntity>,
    onSeekFraction: (Float) -> Unit,
    onAddBookmark: (String) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    trackTitle: String = "",
    onExportMessage: (String) -> Unit = {}
) {
    val c = Studio.colors
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val safeTrackName = remember(trackTitle) {
        trackTitle.replace(Regex("""[^\w.-]"""), "_").ifBlank { "bookmarks" }
    }
    val saveCsvLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            val content = com.example.export.BookmarkExporter.toCsv(trackTitle.ifBlank { "Track" }, bookmarks)
            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val ok = runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) } != null
                }.getOrDefault(false)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    onExportMessage(if (ok) "Saved ${bookmarks.size} bookmarks to CSV file." else "Could not save CSV file.")
                }
            }
        }
    }
    val saveMdLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) {
            val content = com.example.export.BookmarkExporter.toMarkdown(trackTitle.ifBlank { "Track" }, bookmarks)
            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val ok = runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) } != null
                }.getOrDefault(false)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    onExportMessage(if (ok) "Saved ${bookmarks.size} bookmarks to Markdown file." else "Could not save Markdown file.")
                }
            }
        }
    }
    var showBookmarkNoteDialog by remember { mutableStateOf(false) }
    var bookmarkNoteInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (bookmarks.isEmpty()) "BOOKMARKS" else "BOOKMARKS (${bookmarks.size})",
                style = StudioType.sectionLabel,
                color = c.labelSecondary,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.align(Alignment.CenterVertically)
            ) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .background(c.surfaceElevated)
                        .border(0.75.dp, c.separator, Studio.pill)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            bookmarkNoteInput = ""
                            showBookmarkNoteDialog = true
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("add_bookmark_note_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Add bookmark with note",
                        tint = c.labelSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Note",
                        style = StudioType.caption,
                        color = c.label,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .background(c.accentSoft)
                        .border(0.75.dp, c.accent.copy(alpha = 0.3f), Studio.pill)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onAddBookmark("")
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("add_bookmark_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Bookmark,
                        contentDescription = "Pin timestamp bookmark",
                        tint = c.accent,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Pin @ ${AudioRepository.formatDuration(currentPositionMs)}",
                        style = StudioType.caption,
                        color = c.accent,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (bookmarks.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(bookmarks, key = { it.id }) { bm ->
                    val timeText = AudioRepository.formatDuration(bm.positionMs)
                    val chipLabel = if (bm.label.isNotBlank() && !bm.label.startsWith("Pin @")) {
                        "$timeText · ${bm.label}"
                    } else {
                        timeText
                    }
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(c.surfaceElevated)
                            .border(0.75.dp, c.separator, Studio.pill)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val frac = if (durationMs > 0L) {
                                    (bm.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                                } else 0f
                                onSeekFraction(frac)
                            }
                            .padding(start = 10.dp, top = 4.dp, end = 4.dp, bottom = 4.dp)
                            .testTag("bookmark_chip_${bm.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bookmark,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = chipLabel,
                            style = StudioType.mono,
                            color = c.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDeleteBookmark(bm.id)
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("delete_bookmark_${bm.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Delete bookmark",
                                tint = c.labelSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .background(c.surfaceElevated)
                        .border(0.75.dp, c.separator, Studio.pill)
                        .clickable {
                            val csv = com.example.export.BookmarkExporter.toCsv(trackTitle.ifBlank { "Track" }, bookmarks)
                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(csv))
                            onExportMessage("Copied ${bookmarks.size} bookmarks as CSV.")
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("export_bookmarks_csv_btn"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Copy CSV",
                        style = StudioType.caption,
                        color = c.accent,
                        fontWeight = FontWeight.Medium
                    )
                }
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .background(c.surfaceElevated)
                        .border(0.75.dp, c.separator, Studio.pill)
                        .clickable {
                            val md = com.example.export.BookmarkExporter.toMarkdown(trackTitle.ifBlank { "Track" }, bookmarks)
                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(md))
                            onExportMessage("Copied ${bookmarks.size} bookmarks as Markdown.")
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("export_bookmarks_md_btn"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Copy MD",
                        style = StudioType.caption,
                        color = c.accent,
                        fontWeight = FontWeight.Medium
                    )
                }
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .background(c.accentSoft)
                        .border(0.75.dp, c.accent.copy(alpha = 0.25f), Studio.pill)
                        .clickable { saveCsvLauncher.launch("${safeTrackName}_bookmarks.csv") }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("save_bookmarks_csv_btn"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Save .CSV",
                        style = StudioType.caption,
                        color = c.accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .background(c.accentSoft)
                        .border(0.75.dp, c.accent.copy(alpha = 0.25f), Studio.pill)
                        .clickable { saveMdLauncher.launch("${safeTrackName}_bookmarks.md") }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("save_bookmarks_md_btn"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Save .MD",
                        style = StudioType.caption,
                        color = c.accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    if (showBookmarkNoteDialog) {
        AlertDialog(
            onDismissRequest = { showBookmarkNoteDialog = false },
            containerColor = c.surfaceElevated,
            shape = Studio.cardShape,
            title = {
                Text(
                    text = "Pin Bookmark @ ${AudioRepository.formatDuration(currentPositionMs)}",
                    style = StudioType.title,
                    color = c.label
                )
            },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .imePadding()
                ) {
                    OutlinedTextField(
                        value = bookmarkNoteInput,
                        onValueChange = { if (it.length <= 40) bookmarkNoteInput = it },
                        label = { Text("Optional Note") },
                        placeholder = { Text("e.g. Intro hook, Key quote") },
                        singleLine = true,
                        colors = studioTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bookmark_note_input")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onAddBookmark(bookmarkNoteInput.trim())
                        showBookmarkNoteDialog = false
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_bookmark_note_button")
                ) {
                    Text("Pin Bookmark", color = c.accent)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showBookmarkNoteDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = c.labelSecondary)
                }
            }
        )
    }
}
