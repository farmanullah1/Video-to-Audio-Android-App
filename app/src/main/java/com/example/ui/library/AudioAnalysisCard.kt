package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dsp.AudioKeyAndStatsAnalyzer
import com.example.dsp.FullAudioAnalysis
import com.example.ui.components.GroupedCard
import com.example.ui.components.SecondaryButton
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/**
 * Displays detected BPM, tempo feel, musical key, pitch-shift semitone guide,
 * silence percentage, and dynamic range score for the active track.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AudioAnalysisCard(
    filePath: String,
    waveform: List<Float>,
    playbackPitch: Float,
    onSnapLoopToBpm: ((bpm: Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val scope = rememberCoroutineScope()
    var analysis by remember(filePath) { mutableStateOf<FullAudioAnalysis?>(null) }
    var isScanning by remember(filePath) { mutableStateOf(false) }
    var errorMsg by remember(filePath) { mutableStateOf<String?>(null) }
    var tapTimes by remember(filePath) { mutableStateOf<List<Long>>(emptyList()) }
    val tapBpm = remember(tapTimes) { com.example.dsp.TapTempoMath.computeBpm(tapTimes) }
    val quickSilence = remember(waveform) { AudioKeyAndStatsAnalyzer.waveformSilencePercent(waveform) }

    GroupedCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TEMPO, KEY & DYNAMICS",
                    style = StudioType.sectionLabel,
                    color = c.labelSecondary
                )
                Box(
                    modifier = Modifier
                        .clip(Studio.pill)
                        .background(c.accentSoft)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    val badge = analysis?.let { "${it.bpm.bpm} BPM • ${it.key.label}" }
                        ?: "Est. ${String.format(Locale.US, "%.0f", quickSilence)}% Silence"
                    Text(
                        text = badge,
                        style = StudioType.mono,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.accent
                    )
                }
            }

            val result = analysis
            if (result != null) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricPill("BPM", "${result.bpm.bpm} (${result.bpm.energyLabel})", Modifier.testTag("analysis_bpm_pill"))
                    MetricPill("KEY", result.key.label, Modifier.testTag("analysis_key_pill"))
                    MetricPill("SILENCE", String.format(Locale.US, "%.1f%%", result.silencePercent), Modifier.testTag("analysis_silence_pill"))
                    MetricPill("RANGE", String.format(Locale.US, "%.1f dB", result.dynamicRangeDb), Modifier.testTag("analysis_dr_pill"))
                    MetricPill("PEAK", String.format(Locale.US, "%.1f dBFS", result.peakDbfs))
                    result.stereoMetrics?.let { sm ->
                        val balPct = (sm.balance * 100f).toInt()
                        val balLabel = when {
                            balPct <= -4 -> "${-balPct}% L"
                            balPct >= 4 -> "$balPct% R"
                            else -> "Center"
                        }
                        MetricPill("BALANCE", balLabel, Modifier.testTag("analysis_balance_pill"))
                        MetricPill(
                            "PHASE",
                            String.format(Locale.US, "%+.2f", sm.phaseCorrelation),
                            Modifier.testTag("analysis_phase_pill")
                        )
                    }
                }
                if (result.stereoMetrics?.hasPhaseWarning == true) {
                    Text(
                        text = "Phase warning: negative L/R correlation may cause hollow sound or cancellation on mono speakers.",
                        style = StudioType.caption,
                        color = c.warning,
                        modifier = Modifier.testTag("analysis_phase_warning")
                    )
                }
                result.stereoMetrics?.let { sm ->
                    StereoGoniometerPanel(
                        waveform = waveform,
                        balance = sm.balance,
                        phaseCorrelation = sm.phaseCorrelation
                    )
                }

                val (semitones, shiftedKey) = AudioKeyAndStatsAnalyzer.shiftedKeyLabel(
                    root = result.key.root,
                    mode = result.key.mode,
                    pitchFactor = playbackPitch
                )
                val shiftText = when {
                    semitones > 0 -> "+$semitones st → $shiftedKey"
                    semitones < 0 -> "$semitones st → $shiftedKey"
                    else -> "Original pitch (${result.key.label})"
                }
                Text(
                    text = "Pitch Guide: $shiftText",
                    style = StudioType.caption,
                    color = if (semitones != 0) c.accent else c.labelSecondary,
                    modifier = Modifier.testTag("analysis_pitch_guide")
                )
            } else {
                Text(
                    text = "Run a quick on-device scan to detect BPM, musical key, semitone shift target, silence ratio, and dynamic range score.",
                    style = StudioType.caption,
                    color = c.labelSecondary
                )
            }

            if (errorMsg != null) {
                Text(errorMsg!!, style = StudioType.caption, color = c.danger)
            }

            // Tap-Tempo calibrator + Beat-Grid A-B Loop Snap
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SecondaryButton(
                    text = if (tapBpm != null) "Tap Tempo ($tapBpm)" else "Tap Tempo",
                    onClick = {
                        val now = System.currentTimeMillis()
                        val recent = if (tapTimes.isNotEmpty() && now - tapTimes.last() > 3000L) {
                            listOf(now)
                        } else {
                            (tapTimes + now).takeLast(12)
                        }
                        tapTimes = recent
                    },
                    modifier = Modifier.weight(1f).testTag("analysis_tap_tempo_btn")
                )
                if (tapTimes.isNotEmpty()) {
                    SecondaryButton(
                        text = "Reset",
                        onClick = { tapTimes = emptyList() },
                        modifier = Modifier.testTag("analysis_tap_reset_btn")
                    )
                }
                val activeBpm = tapBpm ?: result?.bpm?.bpm?.takeIf { it > 0 }
                if (activeBpm != null && onSnapLoopToBpm != null) {
                    SecondaryButton(
                        text = "Snap Loop",
                        onClick = { onSnapLoopToBpm(activeBpm) },
                        modifier = Modifier.testTag("analysis_snap_loop_btn")
                    )
                }
            }

            SecondaryButton(
                text = when {
                    isScanning -> "Scanning Audio..."
                    result != null -> "Rescan BPM & Key"
                    else -> "Scan BPM, Key & Stats"
                },
                icon = Icons.Default.MusicNote,
                enabled = !isScanning,
                onClick = {
                    isScanning = true
                    errorMsg = null
                    scope.launch {
                        AudioKeyAndStatsAnalyzer.scanFile(File(filePath))
                            .onSuccess { analysis = it }
                            .onFailure { errorMsg = it.localizedMessage ?: "Scan failed." }
                        isScanning = false
                    }
                },
                modifier = Modifier.testTag("analysis_scan_btn")
            )
        }
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(c.surfaceElevated)
            .border(0.75.dp, c.glassStroke, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(label, style = StudioType.mono, fontSize = 9.sp, color = c.labelTertiary)
        Text(value, style = StudioType.mono, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.label)
    }
}
