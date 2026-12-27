package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.diagnostics.ErrorCause
import com.example.diagnostics.ErrorExportFormat
import com.example.diagnostics.ErrorSeverity
import com.example.diagnostics.ErrorStatus
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun severityColor(severity: ErrorSeverity): Color {
    val c = Studio.colors
    return when (severity) {
        ErrorSeverity.FATAL -> c.danger
        ErrorSeverity.ERROR -> c.danger
        ErrorSeverity.WARNING -> c.warning
        ErrorSeverity.INFO -> c.accent
    }
}

@Composable
fun statusColor(status: ErrorStatus): Color {
    val c = Studio.colors
    return when (status) {
        ErrorStatus.OPEN -> c.danger
        ErrorStatus.ACKNOWLEDGED -> c.warning
        ErrorStatus.RESOLVED -> c.success
    }
}

@Composable
fun causeColor(cause: ErrorCause): Color {
    val c = Studio.colors
    return when (cause) {
        ErrorCause.APP -> c.accent
        ErrorCause.DEVICE -> c.warning
        ErrorCause.NETWORK -> c.labelSecondary
        ErrorCause.THIRD_PARTY_SERVICE -> c.thirdParty
        ErrorCause.UNKNOWN -> c.labelTertiary
    }
}

@Composable
fun DiagnosticBadgePill(
    text: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(Studio.pill)
            .background(tint.copy(alpha = 0.14f))
            .border(0.75.dp, tint.copy(alpha = 0.35f), Studio.pill)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = StudioType.caption,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            maxLines = 1
        )
    }
}

fun formatDiagnosticTimestamp(timestampMs: Long): String {
    val sdf = SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault())
    return sdf.format(Date(timestampMs))
}

@Composable
fun ErrorExportDialog(
    title: String,
    hasFilteredSubset: Boolean,
    filteredCount: Int,
    totalCount: Int,
    onShare: (format: ErrorExportFormat, useFilteredOnly: Boolean) -> Unit,
    onSaveToFile: (format: ErrorExportFormat, useFilteredOnly: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    var selectedFormat by remember { mutableStateOf(ErrorExportFormat.JSON) }
    var useFilteredOnly by remember(hasFilteredSubset) { mutableStateOf(hasFilteredSubset) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = Studio.cardShape,
        containerColor = c.surfaceElevated,
        title = {
            Text(text = title, style = StudioType.title, color = c.label)
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Sensitive tokens, emails, IPs, and media file paths remain redacted in every export format.",
                    style = StudioType.caption,
                    color = c.labelSecondary
                )

                if (hasFilteredSubset && filteredCount != totalCount) {
                    Text(
                        text = "EXPORT SCOPE",
                        style = StudioType.sectionLabel,
                        color = c.labelSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            true to "Filtered ($filteredCount)",
                            false to "All ($totalCount)"
                        ).forEach { (filteredFlag, label) ->
                            val active = useFilteredOnly == filteredFlag
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(if (active) c.accent else c.surface)
                                    .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                    .clickable(role = Role.RadioButton) { useFilteredOnly = filteredFlag }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = StudioType.caption,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) Studio.onAccent else c.label,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "FORMAT",
                    style = StudioType.sectionLabel,
                    color = c.labelSecondary
                )

                ErrorExportFormat.entries.forEach { fmt ->
                    val selected = fmt == selectedFormat
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(Studio.cardShape)
                            .background(if (selected) c.accentSoft else c.surface)
                            .border(0.75.dp, if (selected) c.accent else c.separator, Studio.cardShape)
                            .clickable(role = Role.RadioButton) { selectedFormat = fmt }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("export_format_${fmt.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = null,
                            colors = RadioButtonDefaults.colors(selectedColor = c.accent, unselectedColor = c.labelSecondary)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = fmt.label, style = StudioType.subhead, fontWeight = FontWeight.SemiBold, color = c.label)
                            Text(text = fmt.description, style = StudioType.caption, color = c.labelSecondary)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                PrimaryButton(
                    text = "Share Securely",
                    icon = Icons.Default.Share,
                    modifier = Modifier.testTag("export_share_button")
                ) {
                    onShare(selectedFormat, useFilteredOnly)
                }

                SecondaryButton(
                    text = "Save to Device",
                    icon = Icons.Default.Download,
                    modifier = Modifier.testTag("export_save_button")
                ) {
                    onSaveToFile(selectedFormat, useFilteredOnly)
                }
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
