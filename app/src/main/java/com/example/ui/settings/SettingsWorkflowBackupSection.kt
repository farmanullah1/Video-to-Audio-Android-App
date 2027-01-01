package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioRepository
import com.example.data.CaptureWorkflowMode
import com.example.data.ShareWorkflowMode
import com.example.domain.StorageStats
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.StudioProgress
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@Composable
internal fun SettingsWorkflowCard(
    captureWorkflowMode: CaptureWorkflowMode,
    shareWorkflowMode: ShareWorkflowMode,
    haptic: HapticFeedback,
    onCaptureWorkflowChange: (CaptureWorkflowMode) -> Unit,
    onShareWorkflowChange: (ShareWorkflowMode) -> Unit
) {
    val c = Studio.colors
    GroupedCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(imageVector = Icons.AutoMirrored.Filled.AltRoute, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                Text(text = Studio.formatSectionLabel("WORKFLOW ROUTING"), style = Studio.type.sectionLabel, color = c.labelSecondary)
            }

            Text(text = "After Voice Recording", style = StudioType.subhead, fontWeight = FontWeight.SemiBold, color = c.label)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CaptureWorkflowMode.entries.forEach { mode ->
                    val active = mode == captureWorkflowMode
                    val shortLabel = when (mode) {
                        CaptureWorkflowMode.SAVE_TO_LIBRARY -> "Save"
                        CaptureWorkflowMode.OPEN_EDITOR -> "Edit"
                        CaptureWorkflowMode.ASK_EACH_TIME -> "Ask"
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (active) c.accent else c.surfaceElevated)
                            .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCaptureWorkflowChange(mode)
                            }
                            .padding(horizontal = 6.dp, vertical = 10.dp)
                            .testTag("capture_workflow_${mode.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = shortLabel,
                            style = StudioType.caption,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) Studio.onAccent else c.label,
                            maxLines = 2,
                            textAlign = TextAlign.Center,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Text(
                text = captureWorkflowMode.subtitle,
                style = StudioType.caption,
                color = c.labelSecondary
            )

            Hairline()

            Text(text = "On Shared Media from Other Apps", style = StudioType.subhead, fontWeight = FontWeight.SemiBold, color = c.label)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShareWorkflowMode.entries.forEach { mode ->
                    val active = mode == shareWorkflowMode
                    val shortLabel = when (mode) {
                        ShareWorkflowMode.ADD_TO_QUEUE -> "Queue"
                        ShareWorkflowMode.AUTO_OPEN_AUDIO -> "Auto-Open"
                        ShareWorkflowMode.ASK_EACH_TIME -> "Ask"
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (active) c.accent else c.surfaceElevated)
                            .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onShareWorkflowChange(mode)
                            }
                            .padding(horizontal = 6.dp, vertical = 10.dp)
                            .testTag("share_workflow_${mode.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = shortLabel,
                            style = StudioType.caption,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) Studio.onAccent else c.label,
                            maxLines = 2,
                            textAlign = TextAlign.Center,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Text(
                text = shareWorkflowMode.subtitle,
                style = StudioType.caption,
                color = c.labelSecondary
            )
        }
    }
}

@Composable
internal fun SettingsStorageCard(
    storageStats: StorageStats,
    onClearTempCache: () -> Unit
) {
    val c = Studio.colors
    val combinedAppBytes = storageStats.libraryBytes + storageStats.cacheBytes
    val totalAppBytes = combinedAppBytes.coerceAtLeast(1L)
    val libraryShare = (storageStats.libraryBytes.toFloat() / totalAppBytes.toFloat()).coerceIn(0f, 1f)

    GroupedCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(imageVector = Icons.Default.Storage, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Text(text = Studio.formatSectionLabel("STORAGE BREAKDOWN"), style = Studio.type.sectionLabel, color = c.labelSecondary)
                }
                Box(
                    modifier = Modifier
                        .clip(Studio.pill)
                        .background(c.accentSoft)
                        .border(0.75.dp, c.accent.copy(alpha = 0.25f), Studio.pill)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${AudioRepository.formatFileSize(combinedAppBytes)} used",
                        style = StudioType.mono,
                        color = c.accent,
                        maxLines = 1
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(Studio.pill)
                    .background(c.surfaceHighlight)
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (storageStats.libraryBytes > 0L) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(libraryShare.coerceAtLeast(0.05f))
                                .background(c.accent)
                        )
                    }
                    if (storageStats.cacheBytes > 0L) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight((1f - libraryShare).coerceAtLeast(0.05f))
                                .background(c.warning)
                        )
                    }
                }
            }

            StorageMetricRow(
                label = "Audio Library (${storageStats.trackCount} tracks)",
                value = AudioRepository.formatFileSize(storageStats.libraryBytes),
                accent = c.accent
            )
            Hairline()
            StorageMetricRow(
                label = "Temporary Cache & Samples",
                value = AudioRepository.formatFileSize(storageStats.cacheBytes),
                accent = c.warning
            )
            Hairline()
            StorageMetricRow(
                label = "Device Free Space",
                value = AudioRepository.formatFileSize(storageStats.availableBytes),
                accent = c.labelSecondary
            )

            SecondaryButton(
                text = "Clear Temporary Cache",
                icon = Icons.Default.DeleteSweep,
                danger = true,
                onClick = onClearTempCache,
                modifier = Modifier.testTag("clear_cache_button")
            )
        }
    }
}

@Composable
internal fun SettingsBackupCard(
    backupProgress: Float?,
    onExportFullBackup: () -> Unit,
    onRestoreFullBackup: () -> Unit
) {
    val c = Studio.colors
    val isBackingUp = backupProgress != null
    GroupedCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(imageVector = Icons.Default.Archive, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                Text(text = Studio.formatSectionLabel("FULL STUDIO BACKUP (.ZIP)"), style = Studio.type.sectionLabel, color = c.labelSecondary)
            }
            Text(
                text = "Export all extracted audio files, cover art, transcripts, bookmarks, playlists, and settings into one portable ZIP archive.",
                style = StudioType.footnote,
                color = c.labelSecondary
            )
            if (isBackingUp) {
                StudioProgress(fraction = backupProgress)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrimaryButton(
                    text = if (isBackingUp) "Working..." else "Export Backup",
                    icon = Icons.Default.Archive,
                    enabled = !isBackingUp,
                    onClick = onExportFullBackup,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_full_backup_button")
                )
                SecondaryButton(
                    text = "Restore ZIP",
                    icon = Icons.Default.Restore,
                    enabled = !isBackingUp,
                    onClick = onRestoreFullBackup,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("restore_full_backup_button")
                )
            }
        }
    }
}

@Composable
private fun StorageMetricRow(label: String, value: String, accent: Color) {
    val c = Studio.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = StudioType.body,
            color = c.label,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        Text(
            text = value,
            style = StudioType.mono,
            color = accent,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End
        )
    }
}
