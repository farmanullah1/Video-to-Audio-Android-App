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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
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
import com.example.dsp.LoudnessPcmScanner
import com.example.dsp.LoudnessReport
import com.example.dsp.LoudnessReportAnalyzer
import com.example.ui.components.GroupedCard
import com.example.ui.components.SecondaryButton
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LoudnessReportCard(
    waveform: List<Float>,
    filePath: String? = null,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val scope = rememberCoroutineScope()
    val estimated = remember(waveform) { LoudnessReportAnalyzer.estimateFromWaveform(waveform) }
    var scannedReport by remember(filePath) { mutableStateOf<LoudnessReport?>(null) }
    var isScanning by remember(filePath) { mutableStateOf(false) }
    var scanError by remember(filePath) { mutableStateOf<String?>(null) }
    val report = scannedReport ?: estimated

    GroupedCard(modifier = modifier.testTag("loudness_report_card")) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.GraphicEq, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Text(
                        text = "LOUDNESS & PEAK REPORT",
                        style = StudioType.sectionLabel,
                        color = c.labelSecondary
                    )
                }
                Text(
                    text = if (scannedReport != null) "PCM Verified" else "Estimate",
                    style = StudioType.mono,
                    fontSize = 10.sp,
                    color = if (scannedReport != null) c.success else c.labelTertiary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile(
                    label = "Integrated",
                    value = String.format(Locale.US, "%.1f LUFS", report.integratedLufs),
                    accent = true,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Peak",
                    value = String.format(Locale.US, "%.1f dB", report.peakDbfs),
                    warning = report.isClipping,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Dynamics",
                    value = String.format(Locale.US, "%.1f dB", report.crestFactorDb),
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = "Estimated silence: ${report.silencePercent.toInt()}% • ${
                    if (report.isClipping) "Clipping risk detected" else "Headroom healthy"
                }",
                style = StudioType.caption,
                color = if (report.isClipping) c.warning else c.labelSecondary
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                report.platformReadiness.forEach { item ->
                    val tint = if (item.ready) c.success else c.warning
                    Row(
                        modifier = Modifier
                            .clip(Studio.pill)
                            .background(tint.copy(alpha = 0.14f))
                            .border(0.75.dp, tint.copy(alpha = 0.40f), Studio.pill)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (item.ready) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "${item.platform}: ${item.note}",
                            style = StudioType.mono,
                            fontSize = 10.sp,
                            color = c.label
                        )
                    }
                }
            }

            if (!filePath.isNullOrBlank()) {
                scanError?.let { err ->
                    Text(text = err, style = StudioType.caption, color = c.danger)
                }
                SecondaryButton(
                    text = when {
                        isScanning -> "Scanning Audio PCM..."
                        scannedReport != null -> "Re-Scan Full PCM"
                        else -> "Run Full PCM Loudness Scan"
                    },
                    icon = Icons.Default.Search,
                    enabled = !isScanning,
                    onClick = {
                        scanError = null
                        isScanning = true
                        scope.launch {
                            val res = LoudnessPcmScanner.scanFile(File(filePath))
                            isScanning = false
                            res.onSuccess { scannedReport = it }
                                .onFailure { scanError = it.message ?: "PCM scan unavailable." }
                        }
                    },
                    modifier = Modifier.testTag("loudness_pcm_scan_btn")
                )
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accent: Boolean = false,
    warning: Boolean = false,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(c.surfaceElevated)
            .border(0.75.dp, c.glassStroke, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(text = label, style = StudioType.caption, color = c.labelSecondary)
        Text(
            text = value,
            style = StudioType.mono,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = when {
                warning -> c.warning
                accent -> c.accent
                else -> c.label
            }
        )
    }
}
