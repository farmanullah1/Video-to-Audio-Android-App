package com.example.ui.components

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dsp.AudioEqualizerHelper
import com.example.dsp.EqualizerState
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EqualizerSheet(
    initialState: EqualizerState,
    onSaveState: (EqualizerState) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var enabled by remember { mutableStateOf(initialState.isEnabled) }
    var preset by remember { mutableStateOf(initialState.presetName) }
    var bands by remember { mutableStateOf(initialState.bandLevels) }
    var bassBoost by remember { mutableFloatStateOf(initialState.bassBoostStrength / 1000f) }
    var vocalEnhancer by remember { mutableStateOf(initialState.vocalEnhancer) }

    val bandFrequencies = listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surfaceElevated,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(c.separator)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Studio.screenPadding)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(text = "Studio Equalizer & DSP", style = StudioType.title, color = c.label)
                    Text(text = "Real-time 5-band frequency shaping", style = StudioType.footnote, color = c.labelSecondary)
                }
                IconButton(onClick = onDismiss) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = c.labelSecondary)
                }
            }

            // Master Enable Toggle
            GroupedCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(text = "DSP Processing Engine", style = StudioType.body, color = c.label)
                        Text(text = if (enabled) "Active on playback" else "Bypassed", style = StudioType.caption, color = c.labelSecondary)
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = c.accent)
                    )
                }
            }

            // Presets Row
            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(text = "ACOUSTIC PRESETS", style = StudioType.caption, color = c.labelSecondary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AudioEqualizerHelper.PRESETS.keys.forEach { pName ->
                            val active = pName == preset
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.6.dp, if (active) c.accent else c.separator, RoundedCornerShape(12.dp))
                                    .clickable {
                                        preset = pName
                                        AudioEqualizerHelper.PRESETS[pName]?.let { bands = it }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = pName,
                                    style = StudioType.caption,
                                    color = if (active) Color.White else c.label
                                )
                            }
                        }
                    }
                }
            }

            // 5-Band Slider Sliders
            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(text = "5-BAND FREQUENCY LEVELS (-12dB to +12dB)", style = StudioType.caption, color = c.labelSecondary)

                    bandFrequencies.forEachIndexed { i, freq ->
                        val currentVal = bands.getOrElse(i) { 0 }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(text = freq, style = StudioType.caption, color = c.label, modifier = Modifier.width(60.dp))
                            Slider(
                                value = currentVal.toFloat(),
                                onValueChange = { newVal ->
                                    val updated = bands.toMutableList()
                                    if (i in updated.indices) {
                                        updated[i] = newVal.toInt()
                                        bands = updated
                                        preset = "Custom"
                                    }
                                },
                                valueRange = -12f..12f,
                                steps = 23,
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = c.accent,
                                    activeTrackColor = c.accent,
                                    inactiveTrackColor = c.separator
                                )
                            )
                            Text(
                                text = "${if (currentVal > 0) "+" else ""}$currentVal dB",
                                style = StudioType.mono,
                                fontSize = 11.sp,
                                color = c.accent,
                                modifier = Modifier.width(44.dp)
                            )
                        }
                    }
                }
            }

            // Bass Boost & Vocal Enhancer
            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "BASS BOOST INTENSITY", style = StudioType.caption, color = c.labelSecondary)
                        Text(text = "${(bassBoost * 100).toInt()}%", style = StudioType.mono, color = c.accent)
                    }
                    Slider(
                        value = bassBoost,
                        onValueChange = { bassBoost = it },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = c.accent,
                            activeTrackColor = c.accent,
                            inactiveTrackColor = c.separator
                        )
                    )

                    Hairline()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(text = "Speech Vocal Enhancer", style = StudioType.body, color = c.label)
                            Text(text = "Suppresses rumble and boosts dialogue range", style = StudioType.caption, color = c.labelSecondary)
                        }
                        Switch(
                            checked = vocalEnhancer,
                            onCheckedChange = { vocalEnhancer = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = c.accent)
                        )
                    }
                }
            }

            PrimaryButton(
                text = "Apply Equalizer Settings",
                onClick = {
                    onSaveState(
                        EqualizerState(
                            isEnabled = enabled,
                            presetName = preset,
                            bandLevels = bands,
                            bassBoostStrength = (bassBoost * 1000).toInt(),
                            vocalEnhancer = vocalEnhancer
                        )
                    )
                    onDismiss()
                }
            )
        }
    }
}
