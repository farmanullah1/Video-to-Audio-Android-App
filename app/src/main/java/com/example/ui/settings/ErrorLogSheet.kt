package com.example.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ErrorLogEntity
import com.example.diagnostics.ErrorCause
import com.example.diagnostics.ErrorExportFormat
import com.example.diagnostics.ErrorSeverity
import com.example.diagnostics.ErrorStatus
import com.example.ui.components.SheetDragHandle
import com.example.ui.components.StudioConfirmDialog
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.LocalReduceTransparency
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ErrorLogSheet(
    logs: List<ErrorLogEntity>,
    onUpdateStatus: (Long, ErrorStatus) -> Unit,
    onMarkAllOpenAcknowledged: () -> Unit,
    onSaveUserNote: (Long, String) -> Unit,
    onDeleteEntry: (Long) -> Unit,
    onClearResolved: () -> Unit,
    onClearAll: () -> Unit,
    onShareLogs: (List<ErrorLogEntity>, ErrorExportFormat) -> Unit,
    onSaveLogsToFile: (List<ErrorLogEntity>, ErrorExportFormat) -> Unit,
    onCopiedTrace: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var searchQuery by remember { mutableStateOf("") }
    var selectedStatus by remember { mutableStateOf<ErrorStatus?>(null) }
    var selectedSeverity by remember { mutableStateOf<ErrorSeverity?>(null) }
    var selectedCause by remember { mutableStateOf<ErrorCause?>(null) }
    var selectedEntryId by remember { mutableStateOf<Long?>(null) }

    var showExportDialog by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var confirmClearAll by remember { mutableStateOf(false) }

    val hasActiveFilter = searchQuery.isNotBlank() ||
        selectedStatus != null ||
        selectedSeverity != null ||
        selectedCause != null

    val filteredLogs = remember(logs, searchQuery, selectedStatus, selectedSeverity, selectedCause) {
        val q = searchQuery.trim().lowercase()
        logs.filter { item ->
            val matchStatus = selectedStatus == null ||
                ErrorStatus.fromRaw(item.status) == selectedStatus
            val matchSeverity = selectedSeverity == null ||
                ErrorSeverity.fromRaw(item.severity) == selectedSeverity
            val matchCause = selectedCause == null ||
                ErrorCause.fromRaw(item.likelyCause) == selectedCause
            val matchSearch = q.isEmpty() ||
                item.errorTitle.lowercase().contains(q) ||
                item.errorMessage.lowercase().contains(q) ||
                item.operationTag.lowercase().contains(q) ||
                item.contextSummary.lowercase().contains(q) ||
                item.stackTrace.lowercase().contains(q)
            matchStatus && matchSeverity && matchCause && matchSearch
        }
    }

    val openCount = remember(logs) { logs.count { ErrorStatus.fromRaw(it.status) == ErrorStatus.OPEN } }
    val resolvedCount = remember(logs) { logs.count { ErrorStatus.fromRaw(it.status) == ErrorStatus.RESOLVED } }
    val fatalOrErrorCount = remember(logs) {
        logs.count {
            val sev = ErrorSeverity.fromRaw(it.severity)
            sev == ErrorSeverity.FATAL || sev == ErrorSeverity.ERROR
        }
    }

    BackHandler(enabled = selectedEntryId != null) {
        selectedEntryId = null
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (LocalReduceTransparency.current) c.surfaceElevated else c.glassHighlight,
        shape = Studio.sheetShape,
        dragHandle = { SheetDragHandle() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .navigationBarsPadding()
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Error Log",
                            style = StudioType.largeTitle,
                            color = c.label
                        )
                        Text(
                            text = "Offline diagnostics • ${logs.size} / 200 stored",
                            style = StudioType.footnote,
                            color = c.labelSecondary
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (openCount > 0) {
                            IconButton(
                                onClick = onMarkAllOpenAcknowledged,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("error_log_ack_all_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DoneAll,
                                    contentDescription = "Acknowledge all open errors",
                                    tint = c.accent
                                )
                            }
                        }
                        IconButton(
                            onClick = { showExportDialog = true },
                            enabled = logs.isNotEmpty(),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("error_log_export_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Export or share logs",
                                tint = if (logs.isNotEmpty()) c.accent else c.labelTertiary
                            )
                        }
                        IconButton(
                            onClick = { showClearDialog = true },
                            enabled = logs.isNotEmpty(),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("error_log_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = "Clear error logs",
                                tint = if (logs.isNotEmpty()) c.danger else c.labelTertiary
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close Error Log",
                                tint = c.labelSecondary
                            )
                        }
                    }
                }

                // Summary Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SummaryStatTile("Open", openCount.toString(), if (openCount > 0) c.danger else c.success, Modifier.weight(1f))
                    SummaryStatTile("Fatal / Err", fatalOrErrorCount.toString(), c.warning, Modifier.weight(1f))
                    SummaryStatTile("Resolved", resolvedCount.toString(), c.accent, Modifier.weight(1f))
                }

                // Search Bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search messages, context, stack traces...") },
                    leadingIcon = {
                        Icon(imageVector = Icons.Default.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(imageVector = Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("error_log_search_field"),
                    colors = studioTextFieldColors()
                )

                // Filter Chips: Status + Severity + Cause
                LazyRow(
                    modifier = Modifier.testTag("error_log_filter_row"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (hasActiveFilter) {
                        item {
                            FilterChipPill(
                                label = "Reset",
                                active = false,
                                tint = c.danger,
                                onClick = {
                                    searchQuery = ""
                                    selectedStatus = null
                                    selectedSeverity = null
                                    selectedCause = null
                                },
                                modifier = Modifier.testTag("filter_reset_button")
                            )
                        }
                    }

                    items(ErrorStatus.entries) { st ->
                        val active = selectedStatus == st
                        FilterChipPill(
                            label = st.label,
                            active = active,
                            tint = statusColor(st),
                            onClick = { selectedStatus = if (active) null else st },
                            modifier = Modifier.testTag("filter_status_${st.name.lowercase()}")
                        )
                    }

                    items(ErrorSeverity.entries) { sev ->
                        val active = selectedSeverity == sev
                        FilterChipPill(
                            label = sev.label,
                            active = active,
                            tint = severityColor(sev),
                            onClick = { selectedSeverity = if (active) null else sev },
                            modifier = Modifier.testTag("filter_severity_${sev.name.lowercase()}")
                        )
                    }

                    items(ErrorCause.entries) { cause ->
                        val active = selectedCause == cause
                        FilterChipPill(
                            label = cause.shortLabel,
                            active = active,
                            tint = causeColor(cause),
                            onClick = { selectedCause = if (active) null else cause },
                            modifier = Modifier.testTag("filter_cause_${cause.name.lowercase()}")
                        )
                    }
                }

                // Log List / Empty State
                if (filteredLogs.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        ErrorLogEmptyStateCard(
                            logsEmpty = logs.isEmpty(),
                            hasActiveFilter = hasActiveFilter,
                            onClearFilters = {
                                searchQuery = ""
                                selectedStatus = null
                                selectedSeverity = null
                                selectedCause = null
                            }
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("error_log_list"),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 20.dp)
                    ) {
                        items(filteredLogs, key = { it.id }) { entry ->
                            ErrorLogListCard(
                                entry = entry,
                                onClick = { selectedEntryId = entry.id }
                            )
                        }
                    }
                }
            }
        }
    }

    val activeEntry = selectedEntryId?.let { id -> logs.firstOrNull { it.id == id } }
    if (activeEntry != null) {
        ErrorLogDetailSheet(
            entry = activeEntry,
            onStatusChange = { next -> onUpdateStatus(activeEntry.id, next) },
            onSaveUserNote = { note -> onSaveUserNote(activeEntry.id, note) },
            onShareEntry = { fmt -> onShareLogs(listOf(activeEntry), fmt) },
            onSaveEntryToFile = { fmt -> onSaveLogsToFile(listOf(activeEntry), fmt) },
            onDeleteEntry = {
                selectedEntryId = null
                onDeleteEntry(activeEntry.id)
            },
            onCopiedTrace = onCopiedTrace,
            onDismiss = { selectedEntryId = null }
        )
    }

    if (showExportDialog) {
        ErrorExportDialog(
            title = "Export & Share Error Logs",
            hasFilteredSubset = hasActiveFilter,
            filteredCount = filteredLogs.size,
            totalCount = logs.size,
            onShare = { fmt, filteredOnly ->
                showExportDialog = false
                val target = if (filteredOnly) filteredLogs else logs
                onShareLogs(target, fmt)
            },
            onSaveToFile = { fmt, filteredOnly ->
                showExportDialog = false
                val target = if (filteredOnly) filteredLogs else logs
                onSaveLogsToFile(target, fmt)
            },
            onDismiss = { showExportDialog = false }
        )
    }

    if (showClearDialog) {
        ErrorLogClearDialog(
            totalCount = logs.size,
            resolvedCount = resolvedCount,
            onClearResolved = {
                showClearDialog = false
                onClearResolved()
            },
            onRequestClearAll = {
                showClearDialog = false
                confirmClearAll = true
            },
            onDismiss = { showClearDialog = false }
        )
    }

    if (confirmClearAll) {
        StudioConfirmDialog(
            title = "Clear All Error Logs?",
            message = "All ${logs.size} locally stored diagnostic logs and crash records will be permanently removed.",
            confirmLabel = "Clear All",
            onConfirm = {
                confirmClearAll = false
                selectedEntryId = null
                onClearAll()
            },
            onDismiss = { confirmClearAll = false }
        )
    }
}
