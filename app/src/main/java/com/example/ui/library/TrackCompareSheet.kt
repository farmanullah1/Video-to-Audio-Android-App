package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.dsp.AudioKeyAndStatsAnalyzer
import com.example.dsp.LoudnessReportAnalyzer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.example.dsp.FullAudioAnalysis
import com.example.ui.components.Hairline
import com.example.ui.components.SecondaryButton
import com.example.ui.components.SheetDragHandle
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/**
 * Side-by-side comparison sheet for two library tracks (specs, loudness, silence, and size).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackCompareSheet(
    trackA: AudioEntity,
    trackB: AudioEntity,
    onOpenCrossfadeDeck: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var scanA by remember(trackA.id) { mutableStateOf<FullAudioAnalysis?>(null) }
    var scanB by remember(trackB.id) { mutableStateOf<FullAudioAnalysis?>(null) }
    var isScanning by remember(trackA.id, trackB.id) { mutableStateOf(false) }
    val reportA = LoudnessReportAnalyzer.estimateFromWaveform(trackA.waveformList)
    val reportB = LoudnessReportAnalyzer.estimateFromWaveform(trackB.waveformList)
    val silenceA = AudioKeyAndStatsAnalyzer.waveformSilencePercent(trackA.waveformList)
    val silenceB = AudioKeyAndStatsAnalyzer.waveformSilencePercent(trackB.waveformList)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surface,
        dragHandle = { SheetDragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = Studio.screenPadding)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Compare Tracks", style = StudioType.title, color = c.label)
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close compare", tint = c.labelSecondary)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TrackHeaderCard("A", trackA.title, Modifier.weight(1f))
                TrackHeaderCard("B", trackB.title, Modifier.weight(1f))
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surfaceElevated)
                    .border(0.75.dp, c.glassStroke, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompareRow("Format", trackA.format.uppercase(), trackB.format.uppercase())
                Hairline()
                CompareRow("Bitrate", "${trackA.bitrateKbps} kbps", "${trackB.bitrateKbps} kbps")
                Hairline()
                CompareRow("Sample Rate", "${trackA.sampleRateHz} Hz", "${trackB.sampleRateHz} Hz")
                Hairline()
                CompareRow("Channels", if (trackA.channels >= 2) "Stereo" else "Mono", if (trackB.channels >= 2) "Stereo" else "Mono")
                Hairline()
                CompareRow("Duration", AudioRepository.formatDuration(trackA.durationMs), AudioRepository.formatDuration(trackB.durationMs))
                Hairline()
                CompareRow("File Size", AudioRepository.formatFileSize(trackA.fileSizeBytes), AudioRepository.formatFileSize(trackB.fileSizeBytes))
                Hairline()
                CompareRow(
                    "Est. LUFS",
                    String.format(Locale.US, "%.1f", reportA.integratedLufs),
                    String.format(Locale.US, "%.1f", reportB.integratedLufs)
                )
                Hairline()
                CompareRow(
                    "Peak dBFS",
                    String.format(Locale.US, "%.1f", reportA.peakDbfs),
                    String.format(Locale.US, "%.1f", reportB.peakDbfs)
                )
                Hairline()
                CompareRow(
                    "Silence",
                    String.format(Locale.US, "%.0f%%", silenceA),
                    String.format(Locale.US, "%.0f%%", silenceB)
                )
                if (scanA != null || scanB != null) {
                    Hairline()
                    CompareRow(
                        "BPM",
                        scanA?.bpm?.let { if (it.bpm > 0) "${it.bpm} BPM" else "—" } ?: "—",
                        scanB?.bpm?.let { if (it.bpm > 0) "${it.bpm} BPM" else "—" } ?: "—"
                    )
                    Hairline()
                    CompareRow(
                        "Key",
                        scanA?.key?.label ?: "—",
                        scanB?.key?.label ?: "—"
                    )
                }
            }
            SecondaryButton(
                text = when {
                    isScanning -> "Scanning BPM & Key..."
                    scanA != null || scanB != null -> "Rescan BPM & Key"
                    else -> "Scan BPM & Key"
                },
                enabled = !isScanning,
                onClick = {
                    isScanning = true
                    scope.launch {
                        scanA = AudioKeyAndStatsAnalyzer.scanFile(File(trackA.filePath)).getOrNull()
                        scanB = AudioKeyAndStatsAnalyzer.scanFile(File(trackB.filePath)).getOrNull()
                        isScanning = false
                    }
                },
                modifier = Modifier.testTag("compare_scan_bpm_key_btn")
            )
            if (onOpenCrossfadeDeck != null) {
                SecondaryButton(
                    text = "Open Live A/B Crossfader Deck",
                    onClick = onOpenCrossfadeDeck,
                    modifier = Modifier.testTag("compare_open_crossfade_deck_btn")
                )
            }
        }
    }
}

@Composable
private fun TrackHeaderCard(badge: String, title: String, modifier: Modifier = Modifier) {
    val c = Studio.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(c.accentSoft)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text("TRACK $badge", style = StudioType.mono, fontSize = 10.sp, color = c.accent, fontWeight = FontWeight.Bold)
        Text(title, style = StudioType.subhead, color = c.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CompareRow(label: String, valueA: String, valueB: String) {
    val c = Studio.colors
    val differs = valueA != valueB
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("compare_row_${label.lowercase().replace(" ", "_")}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = StudioType.caption, color = c.labelSecondary, modifier = Modifier.weight(1.1f))
        Text(
            valueA,
            style = StudioType.mono,
            fontSize = 11.sp,
            color = if (differs) c.accent else c.label,
            fontWeight = if (differs) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        Text(
            valueB,
            style = StudioType.mono,
            fontSize = 11.sp,
            color = if (differs) c.accent else c.label,
            fontWeight = if (differs) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
    }
}
