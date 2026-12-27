package com.example.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dsp.SpatialReverbState
import com.example.ui.components.GroupedCard
import com.example.ui.components.StudioFilterChip
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import kotlin.math.abs
import kotlin.math.roundToInt

private val REVERB_PRESETS = listOf(
    "Dry" to 0f,
    "Booth" to 0.08f,
    "Studio" to 0.16f,
    "Room" to 0.26f,
    "Hall" to 0.40f
)

/**
 * Compact DSP controls for Mid/Side stereo width, L/R balance, mono-check, and room reverb presets.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SpatialReverbCard(
    state: SpatialReverbState,
    isStereo: Boolean,
    onStateChange: (SpatialReverbState) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    var savedStereoWidth by remember { mutableFloatStateOf(1.0f) }
    val isMonoCheck = isStereo && state.stereoWidth <= 0.02f

    GroupedCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "STEREO & ROOM AMBIENCE",
                    style = StudioType.sectionLabel,
                    color = c.labelSecondary
                )
                if (state.isActive) {
                    TextButton(
                        onClick = {
                            savedStereoWidth = 1.0f
                            onStateChange(SpatialReverbState())
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("spatial_reset_btn")
                    ) {
                        Text("Reset", color = c.accent)
                    }
                }
            }

            if (isStereo) {
                StudioFilterChip(
                    label = if (isMonoCheck) "Mono Check: ON (Tap to Restore)" else "Mono Check",
                    selected = isMonoCheck,
                    onClick = {
                        if (isMonoCheck) {
                            onStateChange(state.copy(stereoWidth = savedStereoWidth.coerceAtLeast(0.5f)).clamped())
                        } else {
                            savedStereoWidth = state.stereoWidth.coerceAtLeast(0.5f)
                            onStateChange(state.copy(stereoWidth = 0f).clamped())
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("spatial_mono_check_btn")
                )
            }

            Text("ROOM PRESETS", style = StudioType.caption, color = c.labelSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                REVERB_PRESETS.forEach { (label, wet) ->
                    StudioFilterChip(
                        label = label,
                        selected = abs(state.reverbMix - wet) < 0.025f,
                        onClick = { onStateChange(state.copy(reverbMix = wet).clamped()) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("reverb_preset_${label.lowercase()}")
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = if (isStereo) "Stereo Width" else "Stereo Width (Mono Track)",
                    style = StudioType.caption,
                    color = if (isStereo) c.label else c.labelTertiary
                )
                Text(
                    text = "${(state.stereoWidth * 100f).roundToInt()}%",
                    style = StudioType.mono,
                    fontSize = 11.sp,
                    color = if (isStereo) c.accent else c.labelTertiary
                )
            }
            Slider(
                value = state.stereoWidth,
                onValueChange = { onStateChange(state.copy(stereoWidth = it).clamped()) },
                valueRange = 0f..1.8f,
                enabled = isStereo,
                colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent),
                modifier = Modifier.testTag("spatial_width_slider")
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "L/R Balance",
                    style = StudioType.caption,
                    color = if (isStereo) c.label else c.labelTertiary
                )
                Text(
                    text = when {
                        state.balance < -0.04f -> "L ${(-state.balance * 100f).roundToInt()}%"
                        state.balance > 0.04f -> "R ${(state.balance * 100f).roundToInt()}%"
                        else -> "Center"
                    },
                    style = StudioType.mono,
                    fontSize = 11.sp,
                    color = if (isStereo) c.accent else c.labelTertiary
                )
            }
            Slider(
                value = state.balance,
                onValueChange = { onStateChange(state.copy(balance = it).clamped()) },
                valueRange = -1f..1f,
                enabled = isStereo,
                colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent),
                modifier = Modifier.testTag("spatial_balance_slider")
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Subtle Room Reverb", style = StudioType.caption, color = c.label)
                Text(
                    text = "${(state.reverbMix * 100f).roundToInt()}%",
                    style = StudioType.mono,
                    fontSize = 11.sp,
                    color = c.accent
                )
            }
            Slider(
                value = state.reverbMix,
                onValueChange = { onStateChange(state.copy(reverbMix = it).clamped()) },
                valueRange = 0f..0.45f,
                colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent),
                modifier = Modifier.testTag("spatial_reverb_slider")
            )

            Text(
                text = "Applied offline when you bake mastering & FX into a new copy.",
                style = StudioType.caption,
                color = c.labelSecondary
            )
        }
    }
}
