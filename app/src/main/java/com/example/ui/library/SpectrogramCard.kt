package com.example.ui.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dsp.AudioInsightsMath
import com.example.dsp.SpectrogramAnalyzer
import com.example.dsp.SpectrogramData
import com.example.ui.components.GroupedCard
import com.example.ui.components.SecondaryButton
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import kotlinx.coroutines.launch
import java.io.File

/**
 * On-device time-frequency spectrogram heatmap viewer with energy/peak summary.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SpectrogramCard(
    filePath: String,
    waveform: List<Float>,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val scope = rememberCoroutineScope()
    var spectrogram by remember(filePath) { mutableStateOf<SpectrogramData?>(null) }
    var isScanning by remember(filePath) { mutableStateOf(false) }
    var errorMsg by remember(filePath) { mutableStateOf<String?>(null) }
    val energyLabel = remember(waveform) { AudioInsightsMath.classifyWaveformEnergy(waveform) }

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
                    text = "SPECTROGRAM & ENERGY",
                    style = StudioType.sectionLabel,
                    color = c.labelSecondary
                )
                Box(
                    modifier = Modifier
                        .clip(Studio.pill)
                        .background(c.accentSoft)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = energyLabel,
                        style = StudioType.mono,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.accent
                    )
                }
            }

            val data = spectrogram
            if (data != null && data.columns.isNotEmpty()) {
                val baseBg = c.surfaceHighlight
                val midColor = c.accent
                val hotColor = c.warning
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(128.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(baseBg)
                        .border(0.75.dp, c.glassStroke, RoundedCornerShape(12.dp))
                        .testTag("spectrogram_canvas")
                ) {
                    val cols = data.columns.size
                    val rows = data.frequencyBands
                    val cellW = size.width / cols
                    val cellH = size.height / rows
                    for (x in 0 until cols) {
                        val col = data.columns[x]
                        for (y in 0 until rows) {
                            val v = col[y].coerceIn(0f, 1f)
                            val color = when {
                                v < 0.5f -> lerp(baseBg, midColor, v * 2f)
                                else -> lerp(midColor, hotColor, (v - 0.5f) * 2f)
                            }
                            drawRect(
                                color = color,
                                topLeft = Offset(x * cellW, (rows - 1 - y) * cellH),
                                size = Size(cellW + 0.5f, cellH + 0.5f)
                            )
                        }
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Peak: ${data.peakFrequencyHz} Hz",
                        style = StudioType.mono,
                        fontSize = 11.sp,
                        color = c.label
                    )
                    Text(
                        text = "Rate: ${data.sampleRateHz} Hz",
                        style = StudioType.mono,
                        fontSize = 11.sp,
                        color = c.labelSecondary
                    )
                    Text(
                        text = "Bands: ${data.frequencyBands}",
                        style = StudioType.mono,
                        fontSize = 11.sp,
                        color = c.labelSecondary
                    )
                }
            } else {
                Text(
                    text = "Generate an on-device frequency heatmap (low bass at bottom, bright highs at top) to spot hum, harsh sibilance, or clipping bands.",
                    style = StudioType.caption,
                    color = c.labelSecondary
                )
            }

            if (errorMsg != null) {
                Text(
                    text = errorMsg!!,
                    style = StudioType.caption,
                    color = c.danger
                )
            }

            SecondaryButton(
                text = when {
                    isScanning -> "Analyzing Spectrum..."
                    data != null -> "Rescan Spectrogram"
                    else -> "Analyze Spectrogram"
                },
                icon = Icons.Default.GraphicEq,
                enabled = !isScanning,
                onClick = {
                    isScanning = true
                    errorMsg = null
                    scope.launch {
                        val res = SpectrogramAnalyzer.scanFile(File(filePath))
                        res.onSuccess { spectrogram = it }
                            .onFailure { errorMsg = it.localizedMessage ?: "Unable to decode spectrogram." }
                        isScanning = false
                    }
                },
                modifier = Modifier.testTag("spectrogram_scan_btn")
            )
        }
    }
}
