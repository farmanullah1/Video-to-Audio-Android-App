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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
    val haptic = LocalHapticFeedback.current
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
        containerColor = if (com.example.ui.theme.LocalReduceTransparency.current) c.surfaceElevated else c.glassHighlight,
        shape = Studio.sheetShape,
        dragHandle = { SheetDragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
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
                    Text(text = "Studio Equalizer & DSP", style = StudioType.title, color = c.label)
                    Text(text = "Real-time 5-band frequency shaping", style = StudioType.footnote, color = c.labelSecondary)
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = c.labelSecondary)
                }
            }

            GroupedCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(Studio.cardShape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            enabled = !enabled
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(text = "DSP Processing Engine", style = StudioType.body, color = c.label)
                        Text(
                            text = if (enabled) "Active during playback" else "Bypassed",
                            style = StudioType.caption,
                            color = c.labelSecondary
                        )
                    }
                    StudioSwitch(
                        checked = enabled,
                        onCheckedChange = { enabled = it }
                    )
                }
            }

            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(text = "ACOUSTIC PRESETS", style = StudioType.sectionLabel, color = c.labelSecondary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AudioEqualizerHelper.PRESETS.keys.forEach { pName ->
                            val active = pName == preset
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                    .semantics {
                                        role = Role.RadioButton
                                        stateDescription = if (active) "Selected" else "Not selected"
                                    }
                                    .clickable {
                                        preset = pName
                                        AudioEqualizerHelper.PRESETS[pName]?.let { bands = it }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = pName,
                                    style = StudioType.caption,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) Color.White else c.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(text = "5-BAND FREQUENCY LEVELS (-12dB TO +12dB)", style = StudioType.sectionLabel, color = c.labelSecondary)

                    bandFrequencies.forEachIndexed { i, freq ->
                        val currentVal = bands.getOrElse(i) { 0 }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(text = freq, style = StudioType.caption, color = c.label, modifier = Modifier.width(56.dp))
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
                                modifier = Modifier
                                    .weight(1f)
                                    .semantics {
                                        contentDescription = "$freq equalizer band, ${if (currentVal > 0) "+" else ""}$currentVal decibels"
                                    },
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
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(46.dp)
                            )
                        }
                    }
                }
            }

            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "BASS BOOST INTENSITY", style = StudioType.sectionLabel, color = c.labelSecondary)
                        Text(text = "${(bassBoost * 100).toInt()}%", style = StudioType.mono, color = c.accent)
                    }
                    Slider(
                        value = bassBoost,
                        onValueChange = { bassBoost = it },
                        valueRange = 0f..1f,
                        modifier = Modifier.semantics {
                            contentDescription = "Bass boost intensity ${(bassBoost * 100).toInt()} percent"
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = c.accent,
                            activeTrackColor = c.accent,
                            inactiveTrackColor = c.separator
                        )
                    )

                    Hairline()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vocalEnhancer = !vocalEnhancer
                            }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(text = "Speech Vocal Enhancer", style = StudioType.body, color = c.label)
                            Text(
                                text = "Reduces rumble & boosts speech presence live & when baking FX",
                                style = StudioType.caption,
                                color = c.labelSecondary
                            )
                        }
                        StudioSwitch(
                            checked = vocalEnhancer,
                            onCheckedChange = { vocalEnhancer = it }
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
