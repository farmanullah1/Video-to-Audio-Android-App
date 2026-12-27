package com.example.ui.convert

import android.net.Uri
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioRepository
import com.example.domain.ConversionEstimator
import com.example.domain.OutputFormat
import com.example.engine.CapabilityProber
import com.example.engine.EngineRouter
import com.example.ui.components.AlbumCoverArt
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SheetDragHandle
import com.example.ui.components.StudioSwitch
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.LocalReduceTransparency
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

data class MergeCandidateItem(
    val key: String,
    val uri: Uri,
    val title: String,
    val durationMs: Long,
    val albumArtUri: String? = null,
    val artist: String = "Video to Audio Tool",
    val trimStartMs: Long = 0L,
    val trimEndMs: Long? = null
)

private data class MergeTransitionPreset(
    val label: String,
    val gapMs: Long,
    val crossfadeMs: Long
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MergeSheet(
    initialItems: List<MergeCandidateItem>,
    defaultFormat: OutputFormat,
    defaultSampleRateHz: Int,
    defaultChannels: Int,
    onConfirmMerge: (
        orderedItems: List<MergeCandidateItem>,
        outputTitle: String,
        format: OutputFormat,
        gapMs: Long,
        crossfadeMs: Long,
        compressDynamics: Boolean,
        vocalRemover: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val caps = remember { CapabilityProber.probe() }

    var orderedItems by remember(initialItems) { mutableStateOf(initialItems) }
    var outputTitle by remember {
        mutableStateOf(
            if (initialItems.isNotEmpty()) "${initialItems.first().title} (Merged)" else "Merged Audio Mix"
        )
    }
    var selectedFormat by remember {
        mutableStateOf(
            if (defaultFormat == OutputFormat.ORIGINAL) OutputFormat.M4A else defaultFormat
        )
    }
    var gapMs by remember { mutableLongStateOf(0L) }
    var crossfadeMs by remember { mutableLongStateOf(0L) }
    var compressDynamics by remember { mutableStateOf(false) }
    var vocalRemover by remember { mutableStateOf(false) }

    val mergeFormats = remember {
        listOf(OutputFormat.M4A, OutputFormat.WAV, OutputFormat.FLAC, OutputFormat.OGG, OutputFormat.MP3)
    }
    val transitions = remember {
        listOf(
            MergeTransitionPreset("Seamless", gapMs = 0L, crossfadeMs = 0L),
            MergeTransitionPreset("500ms Pause", gapMs = 500L, crossfadeMs = 0L),
            MergeTransitionPreset("0.5s Fade", gapMs = 0L, crossfadeMs = 500L),
            MergeTransitionPreset("1s Fade", gapMs = 0L, crossfadeMs = 1000L),
            MergeTransitionPreset("2s Fade", gapMs = 0L, crossfadeMs = 2000L),
            MergeTransitionPreset("3s Fade", gapMs = 0L, crossfadeMs = 3000L),
            MergeTransitionPreset("5s Fade", gapMs = 0L, crossfadeMs = 5000L)
        )
    }

    val transitionsCount = (orderedItems.size - 1).coerceAtLeast(0)
    val totalDurationMs = (orderedItems.sumOf { item ->
        val effectiveEnd = item.trimEndMs ?: item.durationMs
        (effectiveEnd - item.trimStartMs).coerceAtLeast(0L)
    } + (gapMs * transitionsCount) - (crossfadeMs * transitionsCount)).coerceAtLeast(500L)

    val estBytes = remember(totalDurationMs, selectedFormat, defaultSampleRateHz, defaultChannels) {
        ConversionEstimator.estimateMergeBytes(
            totalDurationMs = totalDurationMs,
            format = selectedFormat,
            bitrateKbps = 192,
            sampleRateHz = if (defaultSampleRateHz > 0) defaultSampleRateHz else 44100,
            channels = defaultChannels
        )
    }

    fun moveItem(from: Int, to: Int) {
        if (from !in orderedItems.indices || to !in orderedItems.indices) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val mutable = orderedItems.toMutableList()
        val moved = mutable.removeAt(from)
        mutable.add(to, moved)
        orderedItems = mutable
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (LocalReduceTransparency.current) c.surfaceElevated else c.glassHighlight,
        shape = Studio.sheetShape,
        dragHandle = { SheetDragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = Studio.screenPadding)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Merge Tracks", style = StudioType.title, color = c.label)
                    Text(
                        text = "${orderedItems.size} items • ${AudioRepository.formatDuration(totalDurationMs)} • ~${AudioRepository.formatFileSize(estBytes)}",
                        style = StudioType.footnote,
                        color = c.labelSecondary
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = c.labelSecondary)
                }
            }

            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(text = "MERGED OUTPUT TITLE", style = StudioType.sectionLabel, color = c.labelSecondary)
                    OutlinedTextField(
                        value = outputTitle,
                        onValueChange = { outputTitle = it },
                        label = { Text("Track Title") },
                        singleLine = true,
                        colors = studioTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("merge_title_input")
                    )
                }
            }

            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(text = "TRACK ORDER (${orderedItems.size})", style = StudioType.sectionLabel, color = c.labelSecondary)
                    orderedItems.forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.surface)
                                .border(0.75.dp, c.separator, RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = StudioType.mono,
                                fontWeight = FontWeight.Bold,
                                color = c.accent
                            )
                            AlbumCoverArt(
                                albumArtUri = item.albumArtUri,
                                title = item.title,
                                size = 34.dp,
                                cornerRadius = 8.dp
                            )
                            Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
                                Text(
                                    text = item.title,
                                    style = StudioType.subhead,
                                    color = c.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = AudioRepository.formatDuration(item.durationMs),
                                    style = StudioType.mono,
                                    color = c.labelSecondary
                                )
                            }
                            IconButton(
                                onClick = { moveItem(idx, idx - 1) },
                                enabled = idx > 0,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ArrowUpward,
                                    contentDescription = "Move Up",
                                    tint = if (idx > 0) c.labelSecondary else c.labelTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { moveItem(idx, idx + 1) },
                                enabled = idx < orderedItems.lastIndex,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ArrowDownward,
                                    contentDescription = "Move Down",
                                    tint = if (idx < orderedItems.lastIndex) c.labelSecondary else c.labelTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            if (orderedItems.size > 2) {
                                IconButton(
                                    onClick = { orderedItems = orderedItems.filterNot { it.key == item.key } },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove from merge",
                                        tint = c.labelTertiary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(text = "FORMAT & CROSSFADE TRANSITION", style = StudioType.sectionLabel, color = c.labelSecondary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        mergeFormats.forEach { fmt ->
                            val active = fmt == selectedFormat
                            val isFallback = EngineRouter.isFallbackToM4a(fmt, caps)
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedFormat = fmt
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isFallback) "${fmt.label}*" else fmt.label,
                                    style = StudioType.caption,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) Studio.onAccent else c.label
                                )
                            }
                        }
                    }
                    if (EngineRouter.isFallbackToM4a(selectedFormat, caps)) {
                        Text(
                            text = "*Device lacks native ${selectedFormat.name} encoder — outputs M4A (AAC).",
                            style = StudioType.caption,
                            color = c.warning
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        transitions.forEach { preset ->
                            val active = preset.gapMs == gapMs && preset.crossfadeMs == crossfadeMs
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        gapMs = preset.gapMs
                                        crossfadeMs = preset.crossfadeMs
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("merge_transition_${preset.crossfadeMs}_${preset.gapMs}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = preset.label,
                                    style = StudioType.caption,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) Studio.onAccent else c.label
                                )
                            }
                        }
                    }

                    Hairline()

                    Text(text = "MASTERING DSP", style = StudioType.sectionLabel, color = c.labelSecondary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                compressDynamics = !compressDynamics
                            }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(text = "Dynamic Range Compressor", style = StudioType.body, color = c.label)
                            Text(
                                text = "Even out loud and quiet sections across tracks",
                                style = StudioType.caption,
                                color = c.labelSecondary
                            )
                        }
                        StudioSwitch(
                            checked = compressDynamics,
                            onCheckedChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                compressDynamics = it
                            },
                            modifier = Modifier.testTag("merge_compressor_switch")
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vocalRemover = !vocalRemover
                            }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(text = "Stereo Vocal Remover (Karaoke)", style = StudioType.body, color = c.label)
                            Text(
                                text = "Attenuate centered vocals while keeping bass",
                                style = StudioType.caption,
                                color = c.labelSecondary
                            )
                        }
                        StudioSwitch(
                            checked = vocalRemover,
                            onCheckedChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vocalRemover = it
                            },
                            modifier = Modifier.testTag("merge_vocal_remover_switch")
                        )
                    }
                }
            }

            PrimaryButton(
                text = "Merge ${orderedItems.size} Tracks & Save",
                enabled = orderedItems.size >= 2,
                onClick = {
                    val safeTitle = outputTitle.trim().ifBlank { "Merged Audio Mix" }
                    onConfirmMerge(orderedItems, safeTitle, selectedFormat, gapMs, crossfadeMs, compressDynamics, vocalRemover)
                    onDismiss()
                },
                modifier = Modifier.testTag("confirm_merge_button")
            )
        }
    }
}
