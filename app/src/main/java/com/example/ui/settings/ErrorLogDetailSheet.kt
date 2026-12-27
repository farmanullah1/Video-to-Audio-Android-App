package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ErrorLogEntity
import com.example.diagnostics.ErrorCause
import com.example.diagnostics.ErrorExportFormat
import com.example.diagnostics.ErrorLogExporter
import com.example.diagnostics.ErrorSeverity
import com.example.diagnostics.ErrorStatus
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.StudioConfirmDialog
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ErrorLogDetailSheet(
    entry: ErrorLogEntity,
    onStatusChange: (ErrorStatus) -> Unit,
    onSaveUserNote: (String) -> Unit,
    onShareEntry: (ErrorExportFormat) -> Unit,
    onSaveEntryToFile: (ErrorExportFormat) -> Unit,
    onDeleteEntry: () -> Unit,
    onCopiedTrace: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    val clipboard = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val severity = ErrorSeverity.fromRaw(entry.severity)
    val cause = ErrorCause.fromRaw(entry.likelyCause)
    val status = ErrorStatus.fromRaw(entry.status)
    val contextPairs = remember(entry.contextSummary) {
        ErrorLogExporter.formatContextPairs(entry.contextSummary)
    }

    var noteText by remember(entry.id, entry.userNote) { mutableStateOf(entry.userNote) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (com.example.ui.theme.LocalReduceTransparency.current) c.surfaceElevated else c.glassHighlight,
        shape = Studio.sheetShape,
        dragHandle = { com.example.ui.components.SheetDragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DiagnosticBadgePill(severity.label.uppercase(), severityColor(severity))
                        DiagnosticBadgePill(cause.label, causeColor(cause))
                        DiagnosticBadgePill(status.label, statusColor(status))
                    }
                    Text(
                        text = entry.errorTitle,
                        style = StudioType.title,
                        color = c.label
                    )
                    Text(
                        text = "${formatDiagnosticTimestamp(entry.timestampMs)} • ${ErrorLogExporter.formatIsoTimestamp(entry.timestampMs)}",
                        style = StudioType.mono,
                        color = c.labelSecondary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Error Details",
                        tint = c.labelSecondary
                    )
                }
            }

            // Status Switcher
            GroupedCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = "TRIAGE STATUS", style = StudioType.sectionLabel, color = c.labelSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ErrorStatus.entries.forEach { option ->
                            val active = option == status
                            val tint = statusColor(option)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(if (active) tint else c.surface)
                                    .border(0.75.dp, if (active) tint else c.separator, Studio.pill)
                                    .clickable(role = Role.RadioButton) { onStatusChange(option) }
                                    .padding(horizontal = 8.dp, vertical = 10.dp)
                                    .testTag("error_status_${option.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = option.label,
                                    style = StudioType.caption,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) Studio.onAccent else c.label
                                )
                            }
                        }
                    }
                }
            }

            // Message & Likely Cause
            GroupedCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = "ERROR MESSAGE", style = StudioType.sectionLabel, color = c.labelSecondary)
                    Text(
                        text = entry.errorMessage.ifBlank { "No message recorded." },
                        style = StudioType.body,
                        color = c.label
                    )
                    Hairline()
                    Text(text = "LIKELY CAUSE: ${cause.label.uppercase()}", style = StudioType.sectionLabel, color = causeColor(cause))
                    Text(
                        text = entry.causeReason.ifBlank { "Classified heuristically from error details." },
                        style = StudioType.footnote,
                        color = c.labelSecondary
                    )
                }
            }

            // Metadata Grid
            GroupedCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = "ENVIRONMENT & APP DETAILS", style = StudioType.sectionLabel, color = c.labelSecondary)
                    DetailMetaRow("App Version", entry.appVersion)
                    Hairline()
                    DetailMetaRow("Device Model", entry.deviceModel)
                    Hairline()
                    DetailMetaRow("OS Version", entry.osVersion)
                    Hairline()
                    DetailMetaRow("Operation", entry.operationTag)
                }
            }

            // Steps to Reproduce & User Notes
            GroupedCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(text = "STEPS TO REPRODUCE", style = StudioType.sectionLabel, color = c.labelSecondary)
                    if (entry.stepsToReproduce.isNotBlank()) {
                        Text(
                            text = entry.stepsToReproduce,
                            style = StudioType.mono,
                            color = c.label
                        )
                    } else {
                        Text(
                            text = "No UI breadcrumbs were recorded prior to this event.",
                            style = StudioType.footnote,
                            color = c.labelSecondary
                        )
                    }

                    Hairline()

                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("Add optional reproduction note") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("error_detail_note_input"),
                        colors = studioTextFieldColors()
                    )
                    if (noteText != entry.userNote) {
                        SecondaryButton(
                            text = "Save Note",
                            onClick = { onSaveUserNote(noteText) },
                            modifier = Modifier.testTag("error_detail_save_note_button")
                        )
                    }
                }
            }

            // Useful Context
            if (contextPairs.isNotEmpty()) {
                GroupedCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(text = "USEFUL CONTEXT", style = StudioType.sectionLabel, color = c.labelSecondary)
                        contextPairs.forEachIndexed { idx, (key, value) ->
                            if (idx > 0) Hairline()
                            DetailMetaRow(key, value)
                        }
                    }
                }
            }

            // Stack Trace
            GroupedCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "STACK TRACE (REDACTED)",
                            style = StudioType.sectionLabel,
                            color = c.labelSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        if (entry.stackTrace.isNotBlank()) {
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(c.accentSoft)
                                    .clickable {
                                        clipboard.setText(AnnotatedString(entry.stackTrace))
                                        onCopiedTrace()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("copy_stack_trace_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy redacted stack trace",
                                    tint = c.accent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(text = "Copy", style = StudioType.caption, color = c.accent, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(Studio.cardShape)
                            .background(c.surface)
                            .border(0.75.dp, c.separator, Studio.cardShape)
                            .padding(12.dp)
                            .horizontalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = entry.stackTrace.ifBlank { "No stack trace captured for this diagnostic message." },
                            style = StudioType.mono,
                            color = c.label
                        )
                    }
                }
            }

            // Actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SecondaryButton(
                    text = "Delete",
                    icon = Icons.Default.DeleteOutline,
                    danger = true,
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("error_detail_delete_button")
                )
                PrimaryButton(
                    text = "Export / Share",
                    icon = Icons.Default.Share,
                    onClick = { showExportDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("error_detail_export_button")
                )
            }
        }
    }

    if (showExportDialog) {
        ErrorExportDialog(
            title = "Export Single Error Entry",
            hasFilteredSubset = false,
            filteredCount = 1,
            totalCount = 1,
            onShare = { fmt, _ ->
                showExportDialog = false
                onShareEntry(fmt)
            },
            onSaveToFile = { fmt, _ ->
                showExportDialog = false
                onSaveEntryToFile(fmt)
            },
            onDismiss = { showExportDialog = false }
        )
    }

    if (showDeleteConfirm) {
        StudioConfirmDialog(
            title = "Delete Error Entry?",
            message = "This removes this diagnostic entry permanently from your local device.",
            confirmLabel = "Delete",
            onConfirm = {
                showDeleteConfirm = false
                onDeleteEntry()
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}

@Composable
private fun DetailMetaRow(label: String, value: String) {
    val c = Studio.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = StudioType.caption,
            color = c.labelSecondary,
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = value.ifBlank { "-" },
            style = StudioType.mono,
            color = c.label,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}
