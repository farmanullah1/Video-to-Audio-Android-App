package com.example.ui.library

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AudioEntity
import com.example.data.BookmarkEntity
import com.example.data.SettingsRepository
import com.example.dsp.ChapterMarker
import com.example.text.ShowNotesBuilder
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.SheetDragHandle
import com.example.ui.theme.LocalReduceTransparency
import com.example.ui.theme.LocalStudioCustomization
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun DetailShowNotesSheet(
    record: AudioEntity,
    chapters: List<ChapterMarker>,
    bookmarks: List<BookmarkEntity>,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val settingsRepo = remember(context) { SettingsRepository(context.applicationContext) }
    val savedTemplate = LocalStudioCustomization.current.showNotesTemplate
    // 0 = Markdown, 1 = Plain Text, 2 = Template
    var selectedMode by remember { mutableIntStateOf(0) }
    var draftTemplate by remember(savedTemplate) {
        mutableStateOf(savedTemplate.ifBlank { ShowNotesBuilder.DEFAULT_MARKDOWN_TEMPLATE })
    }

    val isMarkdown = selectedMode != 1
    val notesText = remember(record, chapters, bookmarks, selectedMode, draftTemplate, savedTemplate) {
        when (selectedMode) {
            1 -> ShowNotesBuilder.buildPlainText(record, chapters, bookmarks)
            2 -> ShowNotesBuilder.buildFromTemplate(draftTemplate, record, chapters, bookmarks)
            else -> if (savedTemplate.isNotBlank()) {
                ShowNotesBuilder.buildFromTemplate(savedTemplate, record, chapters, bookmarks)
            } else {
                ShowNotesBuilder.buildMarkdown(record, chapters, bookmarks)
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(if (isMarkdown) "text/markdown" else "text/plain")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(notesText.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                Toast.makeText(context, "Show notes saved.", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Could not save show notes.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (LocalReduceTransparency.current) c.surfaceElevated else c.glassHighlight,
        shape = Studio.sheetShape,
        dragHandle = { SheetDragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Studio.screenPadding)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Local Show Notes", style = StudioType.title, color = c.label)
                    Text("Generated on-device from metadata, cues & custom template", style = StudioType.caption, color = c.labelSecondary)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = c.labelSecondary)
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(0 to "Markdown (.md)", 1 to "Plain Text", 2 to "Edit Template").forEach { (idx, label) ->
                    val sel = selectedMode == idx
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (sel) c.accent else c.surfaceElevated)
                            .border(0.75.dp, if (sel) c.accent else c.separator, Studio.pill)
                            .clickable { selectedMode = idx }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("show_notes_mode_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = StudioType.caption,
                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (sel) Studio.onAccent else c.label
                        )
                    }
                }
            }

            if (selectedMode == 2) {
                Text("TAP TOKEN TO INSERT", style = StudioType.sectionLabel, color = c.labelSecondary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ShowNotesBuilder.AVAILABLE_TOKENS.forEach { (token, _) ->
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(Studio.pill)
                                .background(c.accentSoft)
                                .border(0.75.dp, c.accent.copy(alpha = 0.35f), Studio.pill)
                                .clickable { draftTemplate = "$draftTemplate $token" }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(token, style = StudioType.mono, fontSize = 11.sp, color = c.accent)
                        }
                    }
                }
                OutlinedTextField(
                    value = draftTemplate,
                    onValueChange = { draftTemplate = it },
                    label = { Text("Markdown Template") },
                    textStyle = StudioType.mono.copy(fontSize = 11.5.sp),
                    minLines = 5,
                    maxLines = 9,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("show_notes_template_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SecondaryButton(
                        text = "Reset Default",
                        icon = Icons.Default.Refresh,
                        onClick = {
                            draftTemplate = ShowNotesBuilder.DEFAULT_MARKDOWN_TEMPLATE
                            scope.launch { settingsRepo.updateCustomization { it.copy(showNotesTemplate = "") } }
                            Toast.makeText(context, "Template reset to default.", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f).testTag("show_notes_reset_template")
                    )
                    PrimaryButton(
                        text = "Save Template",
                        icon = Icons.Default.Save,
                        onClick = {
                            scope.launch { settingsRepo.updateCustomization { it.copy(showNotesTemplate = draftTemplate) } }
                            Toast.makeText(context, "Show Notes template saved.", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f).testTag("show_notes_save_template")
                    )
                }
                Text("LIVE PREVIEW", style = StudioType.sectionLabel, color = c.labelSecondary)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 280.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.surfaceElevated)
                    .border(0.75.dp, c.glassStroke, RoundedCornerShape(14.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                Text(
                    text = notesText,
                    style = StudioType.mono,
                    fontSize = 11.5.sp,
                    color = c.label
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SecondaryButton(
                    text = "Copy",
                    icon = Icons.Default.ContentCopy,
                    onClick = {
                        clipboard.setText(AnnotatedString(notesText))
                        Toast.makeText(context, "Copied show notes.", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f).testTag("copy_show_notes_button")
                )
                PrimaryButton(
                    text = if (isMarkdown) "Export .md" else "Export .txt",
                    icon = Icons.Default.Download,
                    onClick = {
                        val safeName = record.title.replace(Regex("[^A-Za-z0-9_-]+"), "_").take(36).ifBlank { "show_notes" }
                        exportLauncher.launch("${safeName}_notes.${if (isMarkdown) "md" else "txt"}")
                    },
                    modifier = Modifier.weight(1f).testTag("export_show_notes_button")
                )
            }
        }
    }
}

