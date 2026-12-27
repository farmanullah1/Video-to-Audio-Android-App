package com.example.ui.settings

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ErrorLogEntity
import com.example.diagnostics.ErrorCause
import com.example.diagnostics.ErrorSeverity
import com.example.diagnostics.ErrorStatus
import com.example.ui.components.GroupedCard
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.glass

@Composable
internal fun SummaryStatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    Column(
        modifier = modifier
            .glass(Studio.cardShape, accentTint = accent)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = value, style = StudioType.title, color = accent, fontWeight = FontWeight.Bold)
        Text(
            text = label,
            style = StudioType.caption,
            color = c.labelSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun FilterChipPill(
    label: String,
    active: Boolean,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(Studio.pill)
            .background(if (active) tint else c.surface)
            .border(0.75.dp, if (active) tint else c.separator, Studio.pill)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = StudioType.caption,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = if (active) Studio.onAccent else c.label
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ErrorLogListCard(
    entry: ErrorLogEntity,
    onClick: () -> Unit
) {
    val c = Studio.colors
    val severity = ErrorSeverity.fromRaw(entry.severity)
    val cause = ErrorCause.fromRaw(entry.likelyCause)
    val status = ErrorStatus.fromRaw(entry.status)

    GroupedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("error_log_item_${entry.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    DiagnosticBadgePill(severity.label.uppercase(), severityColor(severity))
                    DiagnosticBadgePill(cause.shortLabel, causeColor(cause))
                    DiagnosticBadgePill(status.label, statusColor(status))
                }
                Text(
                    text = formatDiagnosticTimestamp(entry.timestampMs),
                    style = StudioType.mono,
                    color = c.labelSecondary
                )
            }

            Text(
                text = entry.errorTitle,
                style = StudioType.headline,
                color = c.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = entry.errorMessage,
                style = StudioType.footnote,
                color = c.labelSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = entry.operationTag,
                    style = StudioType.mono,
                    color = c.accent
                )
                if (entry.stepsToReproduce.isNotBlank()) {
                    Text(
                        text = "Steps available",
                        style = StudioType.caption,
                        color = c.labelTertiary
                    )
                }
            }
        }
    }
}

@Composable
internal fun ErrorLogEmptyStateCard(
    logsEmpty: Boolean,
    hasActiveFilter: Boolean,
    onClearFilters: () -> Unit
) {
    val c = Studio.colors
    GroupedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(c.accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = c.accent,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = if (logsEmpty) "No Errors Captured" else "No Matching Logs",
                style = StudioType.title,
                color = c.label,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (logsEmpty) {
                    "Crashes and non-fatal issues are captured automatically offline with sensitive details redacted."
                } else {
                    "Adjust your search query or clear active status, severity, or cause filters."
                },
                style = StudioType.subhead,
                color = c.labelSecondary,
                textAlign = TextAlign.Center
            )
            if (hasActiveFilter) {
                SecondaryButton(
                    text = "Clear Filters",
                    onClick = onClearFilters
                )
            }
        }
    }
}

@Composable
internal fun ErrorLogClearDialog(
    totalCount: Int,
    resolvedCount: Int,
    onClearResolved: () -> Unit,
    onRequestClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = Studio.cardShape,
        containerColor = c.surfaceElevated,
        title = { Text("Clear Error Logs", style = StudioType.title, color = c.label) },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Choose whether to clear only resolved issues or wipe all $totalCount stored logs.",
                    style = StudioType.subhead,
                    color = c.labelSecondary
                )
                if (resolvedCount > 0) {
                    SecondaryButton(
                        text = "Clear Resolved ($resolvedCount)",
                        onClick = onClearResolved,
                        modifier = Modifier.testTag("clear_resolved_logs_button")
                    )
                }
                PrimaryButton(
                    text = "Clear All Logs ($totalCount)",
                    onClick = onRequestClearAll,
                    modifier = Modifier.testTag("clear_all_logs_option")
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel", color = c.labelSecondary)
            }
        }
    )
}
