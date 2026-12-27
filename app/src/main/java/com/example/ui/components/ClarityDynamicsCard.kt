package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dsp.ClarityDynamicsState
import com.example.dsp.MasteringMacro
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import kotlin.math.roundToInt

/**
 * On-device Noise Gate, De-Esser & Vocal Clarity DSP panel with 1-tap studio macros and guided tooltips.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClarityDynamicsCard(
    state: ClarityDynamicsState,
    onStateChange: (ClarityDynamicsState) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.surfaceElevated)
            .border(0.75.dp, c.glassStroke, RoundedCornerShape(16.dp))
            .padding(14.dp)
            .testTag("clarity_dynamics_card"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "NOISE GATE, DE-ESSER & CLARITY",
                    style = StudioType.sectionLabel,
                    color = c.labelSecondary
                )
                Text(
                    text = if (state.hasActiveProcessing) state.activeMacro.description else "On-device offline mastering DSP",
                    style = StudioType.caption,
                    color = c.labelTertiary
                )
            }
            StudioInfoTooltipButton(topic = StudioTooltipCatalog.NOISE_GATE)
        }

        // 1-Tap Mastering Macros
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MasteringMacro.entries.forEach { macro ->
                StudioFilterChip(
                    label = macro.label,
                    selected = state.activeMacro == macro && (macro == MasteringMacro.BYPASS || state.hasActiveProcessing),
                    onClick = {
                        onStateChange(
                            ClarityDynamicsState(
                                noiseGate = macro.gate,
                                deEsser = macro.deEsser,
                                vocalClarity = macro.clarity,
                                activeMacro = macro
                            )
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        Hairline()

        // Noise Gate
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Noise Gate", style = StudioType.footnote, color = c.label, fontWeight = FontWeight.SemiBold)
                StudioInfoTooltipButton(topic = StudioTooltipCatalog.NOISE_GATE)
            }
            StudioSwitch(
                checked = state.noiseGate.enabled,
                onCheckedChange = {
                    onStateChange(state.copy(noiseGate = state.noiseGate.copy(enabled = it)))
                }
            )
        }
        if (state.noiseGate.enabled) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Threshold", style = StudioType.caption, color = c.labelSecondary)
                    Text("${state.noiseGate.clampedThresholdDb.roundToInt()} dB", style = StudioType.mono, fontSize = 11.sp, color = c.accent)
                }
                Slider(
                    value = state.noiseGate.clampedThresholdDb,
                    onValueChange = {
                        onStateChange(state.copy(noiseGate = state.noiseGate.copy(thresholdDb = it)))
                    },
                    valueRange = -68f..-10f,
                    colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Floor Reduction", style = StudioType.caption, color = c.labelSecondary)
                    Text("${state.noiseGate.clampedFloorDb.roundToInt()} dB", style = StudioType.mono, fontSize = 11.sp, color = c.accent)
                }
                Slider(
                    value = state.noiseGate.clampedFloorDb,
                    onValueChange = {
                        onStateChange(state.copy(noiseGate = state.noiseGate.copy(floorDb = it)))
                    },
                    valueRange = -60f..-3f,
                    colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
                )
            }
        }

        Hairline()

        // De-Esser
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("De-Esser", style = StudioType.footnote, color = c.label, fontWeight = FontWeight.SemiBold)
                StudioInfoTooltipButton(topic = StudioTooltipCatalog.DE_ESSER)
            }
            StudioSwitch(
                checked = state.deEsser.enabled,
                onCheckedChange = {
                    onStateChange(state.copy(deEsser = state.deEsser.copy(enabled = it)))
                }
            )
        }
        if (state.deEsser.enabled) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Sibilance Freq", style = StudioType.caption, color = c.labelSecondary)
                    Text("${"%.1f".format(state.deEsser.clampedFreqHz / 1000f)} kHz", style = StudioType.mono, fontSize = 11.sp, color = c.accent)
                }
                Slider(
                    value = state.deEsser.clampedFreqHz,
                    onValueChange = {
                        onStateChange(state.copy(deEsser = state.deEsser.copy(centerFreqHz = it)))
                    },
                    valueRange = 4000f..10000f,
                    colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Max Reduction", style = StudioType.caption, color = c.labelSecondary)
                    Text("-${state.deEsser.clampedMaxReductionDb.roundToInt()} dB", style = StudioType.mono, fontSize = 11.sp, color = c.accent)
                }
                Slider(
                    value = state.deEsser.clampedMaxReductionDb,
                    onValueChange = {
                        onStateChange(state.copy(deEsser = state.deEsser.copy(maxReductionDb = it)))
                    },
                    valueRange = 1f..16f,
                    colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
                )
            }
        }

        Hairline()

        // Vocal Clarity
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Vocal Clarity & Warmth", style = StudioType.footnote, color = c.label, fontWeight = FontWeight.SemiBold)
                StudioInfoTooltipButton(topic = StudioTooltipCatalog.VOCAL_CLARITY)
            }
            StudioSwitch(
                checked = state.vocalClarity.enabled,
                onCheckedChange = {
                    onStateChange(state.copy(vocalClarity = state.vocalClarity.copy(enabled = it)))
                }
            )
        }
        if (state.vocalClarity.enabled) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Presence Sheen", style = StudioType.caption, color = c.labelSecondary)
                    Text("${(state.vocalClarity.clampedPresence * 100f).roundToInt()}%", style = StudioType.mono, fontSize = 11.sp, color = c.accent)
                }
                Slider(
                    value = state.vocalClarity.clampedPresence,
                    onValueChange = {
                        onStateChange(state.copy(vocalClarity = state.vocalClarity.copy(presenceAmount = it)))
                    },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Analog Warmth", style = StudioType.caption, color = c.labelSecondary)
                    Text("${(state.vocalClarity.clampedWarmth * 100f).roundToInt()}%", style = StudioType.mono, fontSize = 11.sp, color = c.accent)
                }
                Slider(
                    value = state.vocalClarity.clampedWarmth,
                    onValueChange = {
                        onStateChange(state.copy(vocalClarity = state.vocalClarity.copy(warmthAmount = it)))
                    },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
                )
            }
        }
    }
}
