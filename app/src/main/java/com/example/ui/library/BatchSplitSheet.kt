package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AudioEntity
import com.example.dsp.SilenceDetector
import com.example.ui.components.Hairline
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SheetDragHandle
import com.example.ui.components.StudioProgress
import com.example.ui.theme.LocalReduceTransparency
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import kotlinx.coroutines.delay
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BatchSplitSheet(
    targets: List<AudioEntity>,
    isBusy: Boolean,
    onRunBatchSplit: (thresholdDb: Double, minSilenceMs: Long) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    var thresholdDb by remember { mutableFloatStateOf(-34f) }
    var minPauseMs by remember { mutableFloatStateOf(800f) }
    var isScanning by remember { mutableStateOf(false) }
    val previewCounts = remember(targets) { mutableStateMapOf<Long, Int>() }

    LaunchedEffect(targets, thresholdDb, minPauseMs) {
        isScanning = true
        delay(220)
        targets.forEach { rec ->
            val file = File(rec.filePath)
            val count = if (file.exists()) {
                SilenceDetector.detectSilenceChapters(
                    file = file,
                    totalDurationMs = rec.durationMs,
                    thresholdDb = thresholdDb.toDouble(),
                    minSilenceMs = minPauseMs.toLong()
                ).count { it.endMs - it.startMs >= 500L }
            } else 0
            previewCounts[rec.id] = count
        }
        isScanning = false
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Studio.screenPadding)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Batch Silence-Split", style = StudioType.title, color = c.label)
                    Text("${targets.size} selected track(s) · Preview & split sequentially", style = StudioType.caption, color = c.labelSecondary)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = c.labelSecondary)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.surfaceElevated)
                    .border(0.75.dp, c.glassStroke, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Silence Threshold", style = StudioType.subhead, color = c.label)
                    Text("${thresholdDb.toInt()} dB", style = StudioType.mono, fontSize = 11.sp, color = c.accent)
                }
                Slider(
                    value = thresholdDb,
                    onValueChange = { thresholdDb = it },
                    valueRange = -50f..-20f,
                    colors = SliderDefaults.colors(
                        thumbColor = c.accent,
                        activeTrackColor = c.accent,
                        inactiveTrackColor = c.separator
                    )
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Minimum Pause", style = StudioType.subhead, color = c.label)
                    Text("${minPauseMs.toInt()} ms", style = StudioType.mono, fontSize = 11.sp, color = c.accent)
                }
                Slider(
                    value = minPauseMs,
                    onValueChange = { minPauseMs = it },
                    valueRange = 400f..3000f,
                    colors = SliderDefaults.colors(
                        thumbColor = c.accent,
                        activeTrackColor = c.accent,
                        inactiveTrackColor = c.separator
                    )
                )
            }

            if (isScanning) {
                StudioProgress(fraction = null)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.surfaceElevated)
                    .border(0.75.dp, c.glassStroke, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("PREVIEW", style = StudioType.sectionLabel, color = c.labelSecondary)
                targets.forEachIndexed { idx, rec ->
                    if (idx > 0) Hairline()
                    val count = previewCounts[rec.id]
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = rec.title,
                            style = StudioType.footnote,
                            color = c.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 10.dp)
                        )
                        Text(
                            text = when {
                                count == null -> "Scanning…"
                                count >= 2 -> "$count parts"
                                else -> "1 part (skip)"
                            },
                            style = StudioType.mono,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if ((count ?: 0) >= 2) c.accent else c.labelSecondary
                        )
                    }
                }
            }

            val totalParts = previewCounts.values.filter { it >= 2 }.sum()
            PrimaryButton(
                text = if (totalParts > 0) "Split into $totalParts Segment(s)" else "Run Batch Silence-Split",
                icon = Icons.Default.ContentCut,
                enabled = !isBusy && !isScanning,
                onClick = { onRunBatchSplit(thresholdDb.toDouble(), minPauseMs.toLong()) },
                modifier = Modifier.testTag("confirm_batch_split_button")
            )
        }
    }
}
