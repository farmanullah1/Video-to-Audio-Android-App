package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.StorageBreakdown
import com.example.data.StorageCategory
import com.example.data.StorageInspector
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.SecondaryButton
import com.example.ui.components.TextAction
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import kotlinx.coroutines.launch

private enum class PendingCleanupAction(val label: String, val message: String) {
    TEMP_CACHE("Clear Temp Cache", "Removes temporary preview and conversion scratch files. Your library tracks stay safe."),
    AUDIOGRAMS("Clear Audiograms", "Deletes cached MP4 audiogram preview exports inside the app cache."),
    COVER_HISTORY("Prune Cover History", "Keeps the 2 newest cover variations per track and removes older unused snapshots."),
    ALL_SAFE("Clean All Safe Cache", "Clears temp cache, cached audiogram previews, and older cover variations in one step. Your library tracks stay safe.")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsStorageDashboardCard(
    onToastMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var breakdown by remember { mutableStateOf<StorageBreakdown?>(null) }
    var pendingAction by remember { mutableStateOf<PendingCleanupAction?>(null) }

    fun refresh() {
        scope.launch {
            breakdown = StorageInspector.inspect(context)
        }
    }

    LaunchedEffect(Unit) { refresh() }

    val colorFor: (StorageCategory) -> androidx.compose.ui.graphics.Color = { cat ->
        when (cat) {
            StorageCategory.EXTRACTED_AUDIO -> c.accent
            StorageCategory.COVER_ART -> c.thirdParty
            StorageCategory.AUDIOGRAM_EXPORTS -> c.success
            StorageCategory.TEMP_CACHE -> c.warning
            StorageCategory.DIAGNOSTICS -> c.danger
        }
    }

    GroupedCard(modifier = modifier.testTag("storage_dashboard_card")) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(Studio.formatSectionLabel("STORAGE BREAKDOWN"), style = Studio.type.sectionLabel, color = c.labelSecondary)
                    val snap = breakdown
                    Text(
                        text = if (snap != null) {
                            "${StorageInspector.formatBytes(snap.totalAppBytes)} used • ${StorageInspector.formatBytes(snap.deviceFreeBytes)} free"
                        } else {
                            "Scanning app storage…"
                        },
                        style = StudioType.footnote,
                        color = c.label,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(onClick = { refresh() }, modifier = Modifier.size(48.dp).testTag("storage_refresh_btn")) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh storage breakdown", tint = c.labelSecondary, modifier = Modifier.size(18.dp))
                }
            }

            val snap = breakdown
            if (snap != null) {
                val safeTotal = snap.totalAppBytes.coerceAtLeast(1L).toFloat()
                // Segmented usage bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(c.surfaceHighlight)
                ) {
                    snap.categories.filter { it.bytes > 0L }.forEach { stat ->
                        val frac = (stat.bytes / safeTotal).coerceAtLeast(0.02f)
                        Box(
                            modifier = Modifier
                                .weight(frac)
                                .height(10.dp)
                                .background(colorFor(stat.category))
                        )
                    }
                }

                // Category rows
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    snap.categories.forEach { stat ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(colorFor(stat.category)))
                                Text(stat.category.label, style = StudioType.caption, color = c.label)
                                Text("(${stat.fileCount})", style = StudioType.mono, fontSize = 10.sp, color = c.labelTertiary)
                            }
                            Text(
                                text = StorageInspector.formatBytes(stat.bytes),
                                style = StudioType.mono,
                                fontSize = 11.sp,
                                color = c.labelSecondary
                            )
                        }
                    }
                }

                Hairline()

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SecondaryButton(
                        text = "Clean All Safe",
                        icon = Icons.Default.CleaningServices,
                        onClick = { pendingAction = PendingCleanupAction.ALL_SAFE },
                        modifier = Modifier.testTag("storage_clean_all_btn")
                    )
                    SecondaryButton(
                        text = "Clear Temp Cache",
                        onClick = { pendingAction = PendingCleanupAction.TEMP_CACHE }
                    )
                    SecondaryButton(
                        text = "Clear Audiograms",
                        onClick = { pendingAction = PendingCleanupAction.AUDIOGRAMS }
                    )
                    SecondaryButton(
                        text = "Prune Covers",
                        onClick = { pendingAction = PendingCleanupAction.COVER_HISTORY }
                    )
                }
            }
        }
    }

    pendingAction?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingAction = null },
            containerColor = c.surfaceElevated,
            title = { Text(action.label, style = StudioType.headline, color = c.label) },
            text = { Text(action.message, style = StudioType.body, color = c.labelSecondary) },
            dismissButton = {
                TextAction(text = "Cancel", onClick = { pendingAction = null })
            },
            confirmButton = {
                TextAction(
                    text = "Clean Now",
                    onClick = {
                        pendingAction = null
                        scope.launch {
                            val freed = when (action) {
                                PendingCleanupAction.TEMP_CACHE -> StorageInspector.clearTempCache(context)
                                PendingCleanupAction.AUDIOGRAMS -> StorageInspector.clearAudiogramExports(context)
                                PendingCleanupAction.COVER_HISTORY -> StorageInspector.pruneCoverHistory(context)
                                PendingCleanupAction.ALL_SAFE -> {
                                    StorageInspector.clearTempCache(context) +
                                        StorageInspector.clearAudiogramExports(context) +
                                        StorageInspector.pruneCoverHistory(context)
                                }
                            }
                            refresh()
                            onToastMessage("Freed ${StorageInspector.formatBytes(freed)}")
                        }
                    }
                )
            }
        )
    }
}
