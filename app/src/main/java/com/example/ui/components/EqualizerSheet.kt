package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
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
import com.example.domain.CustomEqPreset
import com.example.dsp.AudioEqualizerHelper
import com.example.dsp.EqFilterType
import com.example.dsp.EqualizerState
import com.example.dsp.FftCalibration
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EqualizerSheet(
    initialState: EqualizerState,
    isPlaying: Boolean = false,
    spectrumBands: List<Float> = emptyList(),
    compressDynamics: Boolean = false,
    initialFftCalibration: FftCalibration = FftCalibration(),
    customEqPresets: List<CustomEqPreset> = emptyList(),
    onSaveCustomEqPreset: (name: String, state: EqualizerState) -> Unit = { _, _ -> },
    onDeleteCustomEqPreset: (String) -> Unit = {},
    onSaveFftCalibration: (FftCalibration) -> Unit = {},
    onSaveState: (EqualizerState) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var enabled by remember { mutableStateOf(initialState.isEnabled) }
    var preset by remember { mutableStateOf(initialState.presetName) }
    var bands by remember { mutableStateOf(initialState.bandLevels) }
    var qFactors by remember { mutableStateOf(initialState.bandQFactors.let { if (it.size == 5) it else List(5) { EqualizerState.DEFAULT_Q_FACTOR } }) }
    var filterTypes by remember { mutableStateOf(initialState.bandFilterTypes.let { if (it.size == 5) it else List(5) { EqFilterType.PEAKING } }) }
    var selectedBandIndex by remember { mutableStateOf(0) }
    var bassBoost by remember { mutableFloatStateOf(initialState.bassBoostStrength / 1000f) }
    var vocalEnhancer by remember { mutableStateOf(initialState.vocalEnhancer) }
    var showFftCalibration by remember { mutableStateOf(false) }
    var fftGain by remember { mutableFloatStateOf(initialFftCalibration.gain) }
    var fftNoiseFloor by remember { mutableFloatStateOf(initialFftCalibration.noiseFloor) }
    var fftSmoothing by remember { mutableFloatStateOf(initialFftCalibration.smoothing) }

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
                    Text(text = "Parametric 5-band shaping, LUFS & calibration", style = StudioType.footnote, color = c.labelSecondary)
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
                    Hairline()
                    SavedTemplateStrip(
                        sectionTitle = "YOUR EQ PRESETS",
                        saveButtonLabel = "Save Curve",
                        dialogTitle = "Save Custom EQ Preset",
                        dialogHint = "Preset name (e.g. Warm Studio)",
                        emptyHint = "Save your 5-band parametric Q, filter, and boost curve.",
                        items = customEqPresets.map { SavedTemplateChip(it.id, it.name) },
                        testTagPrefix = "eq_tpl",
                        onSave = { name ->
                            onSaveCustomEqPreset(
                                name,
                                EqualizerState(
                                    isEnabled = enabled,
                                    presetName = name,
                                    bandLevels = bands,
                                    bassBoostStrength = (bassBoost * 1000).toInt(),
                                    vocalEnhancer = vocalEnhancer,
                                    bandQFactors = qFactors,
                                    bandFilterTypes = filterTypes
                                )
                            )
                            preset = name
                        },
                        onApply = { id ->
                            customEqPresets.firstOrNull { it.id == id }?.let { saved ->
                                enabled = true
                                preset = saved.name
                                bands = saved.bandLevels
                                qFactors = saved.bandQFactors
                                filterTypes = saved.bandFilterTypes
                                bassBoost = (saved.bassBoostStrength / 1000f).coerceIn(0f, 1f)
                                vocalEnhancer = saved.vocalEnhancer
                            }
                        },
                        onDelete = onDeleteCustomEqPreset
                    )
                }
            }

            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    VisualEqCurveEditor(
                        bands = bands,
                        bassBoostStrength = (bassBoost * 1000).toInt(),
                        vocalEnhancer = vocalEnhancer,
                        enabled = enabled,
                        qFactors = qFactors,
                        filterTypes = filterTypes,
                        selectedBandIndex = selectedBandIndex,
                        onSelectBand = { selectedBandIndex = it },
                        onBandChange = { bandIndex, newDb ->
                            selectedBandIndex = bandIndex
                            val updated = bands.toMutableList()
                            if (bandIndex in updated.indices) {
                                updated[bandIndex] = newDb
                                bands = updated
                                preset = "Custom"
                            }
                        }
                    )

                    // Parametric Band Inspector (Filter Type + Q Factor)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.surfaceElevated)
                            .border(0.75.dp, c.glassStroke, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val activeQ = qFactors.getOrElse(selectedBandIndex) { EqualizerState.DEFAULT_Q_FACTOR }
                        val activeType = filterTypes.getOrElse(selectedBandIndex) { EqFilterType.PEAKING }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "PARAMETRIC BAND · ${bandFrequencies.getOrElse(selectedBandIndex) { "60 Hz" }}",
                                style = StudioType.sectionLabel,
                                color = c.labelSecondary
                            )
                            Text(
                                text = "Q ${"%.2f".format(activeQ)}",
                                style = StudioType.mono,
                                fontSize = 11.sp,
                                color = c.accent
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            EqFilterType.entries.forEach { ft ->
                                val isSel = ft == activeType
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(Studio.pill)
                                        .background(if (isSel) c.accent else c.background)
                                        .border(0.75.dp, if (isSel) c.accent else c.separator, Studio.pill)
                                        .clickable {
                                            val updated = filterTypes.toMutableList()
                                            if (selectedBandIndex in updated.indices) {
                                                updated[selectedBandIndex] = ft
                                                filterTypes = updated
                                                preset = "Custom"
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = ft.label,
                                        style = StudioType.caption,
                                        color = if (isSel) Color.White else c.label
                                    )
                                }
                            }
                        }
                        Slider(
                            value = activeQ,
                            onValueChange = { newQ ->
                                val updated = qFactors.toMutableList()
                                if (selectedBandIndex in updated.indices) {
                                    updated[selectedBandIndex] = newQ
                                    qFactors = updated
                                    preset = "Custom"
                                }
                            },
                            valueRange = EqualizerState.MIN_Q_FACTOR..EqualizerState.MAX_Q_FACTOR,
                            modifier = Modifier.semantics {
                                contentDescription = "Band Q factor ${"%.2f".format(activeQ)}"
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = c.accent,
                                activeTrackColor = c.accent,
                                inactiveTrackColor = c.separator
                            )
                        )
                    }

                    LiveDynamicsMeter(
                        spectrumBands = spectrumBands,
                        isPlaying = isPlaying,
                        compressDynamics = compressDynamics,
                        equalizerState = EqualizerState(
                            isEnabled = enabled,
                            presetName = preset,
                            bandLevels = bands,
                            bassBoostStrength = (bassBoost * 1000).toInt(),
                            vocalEnhancer = vocalEnhancer,
                            bandQFactors = qFactors,
                            bandFilterTypes = filterTypes
                        )
                    )

                    Text(text = "5-BAND FREQUENCY LEVELS (-12dB TO +12dB)", style = StudioType.sectionLabel, color = c.labelSecondary)

                    bandFrequencies.forEachIndexed { i, freq ->
                        val currentVal = bands.getOrElse(i) { 0 }
                        val isBandSelected = i == selectedBandIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isBandSelected) c.accent.copy(alpha = 0.08f) else Color.Transparent)
                                .clickable { selectedBandIndex = i }
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = freq,
                                style = StudioType.caption,
                                fontWeight = if (isBandSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isBandSelected) c.accent else c.label,
                                modifier = Modifier.width(56.dp)
                            )
                            Slider(
                                value = currentVal.toFloat(),
                                onValueChange = { newVal ->
                                    selectedBandIndex = i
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

            // Collapsible Live FFT Calibration Drawer
            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showFftCalibration = !showFftCalibration }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "Visualizer Calibration", style = StudioType.body, color = c.label)
                            Text(
                                text = "Gain ${"%.1f".format(fftGain)}× · Floor ${(fftNoiseFloor * 100).toInt()}% · Smooth ${(fftSmoothing * 100).toInt()}%",
                                style = StudioType.caption,
                                color = c.labelSecondary
                            )
                        }
                        Icon(
                            imageVector = if (showFftCalibration) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (showFftCalibration) "Collapse calibration" else "Expand calibration",
                            tint = c.labelSecondary
                        )
                    }
                    AnimatedVisibility(visible = showFftCalibration) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CalibrationSliderRow(
                                label = "Input Gain",
                                valueText = "${"%.2f".format(fftGain)}×",
                                value = fftGain,
                                range = FftCalibration.MIN_GAIN..FftCalibration.MAX_GAIN,
                                onChange = {
                                    fftGain = it
                                    onSaveFftCalibration(FftCalibration(fftGain, fftNoiseFloor, fftSmoothing))
                                }
                            )
                            CalibrationSliderRow(
                                label = "Noise Floor",
                                valueText = "${(fftNoiseFloor * 100).toInt()}%",
                                value = fftNoiseFloor,
                                range = FftCalibration.MIN_FLOOR..FftCalibration.MAX_FLOOR,
                                onChange = {
                                    fftNoiseFloor = it
                                    onSaveFftCalibration(FftCalibration(fftGain, fftNoiseFloor, fftSmoothing))
                                }
                            )
                            CalibrationSliderRow(
                                label = "Smoothing",
                                valueText = "${(fftSmoothing * 100).toInt()}%",
                                value = fftSmoothing,
                                range = FftCalibration.MIN_SMOOTHING..FftCalibration.MAX_SMOOTHING,
                                onChange = {
                                    fftSmoothing = it
                                    onSaveFftCalibration(FftCalibration(fftGain, fftNoiseFloor, fftSmoothing))
                                }
                            )
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(c.surfaceElevated)
                                    .border(0.75.dp, c.separator, Studio.pill)
                                    .clickable {
                                        fftGain = FftCalibration.DEFAULT_GAIN
                                        fftNoiseFloor = FftCalibration.DEFAULT_NOISE_FLOOR
                                        fftSmoothing = FftCalibration.DEFAULT_SMOOTHING
                                        onSaveFftCalibration(FftCalibration())
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Reset Calibration", style = StudioType.caption, color = c.label)
                            }
                        }
                    }
                }
            }

            PrimaryButton(
                text = "Apply Equalizer Settings",
                onClick = {
                    onSaveFftCalibration(FftCalibration(fftGain, fftNoiseFloor, fftSmoothing))
                    onSaveState(
                        EqualizerState(
                            isEnabled = enabled,
                            presetName = preset,
                            bandLevels = bands,
                            bassBoostStrength = (bassBoost * 1000).toInt(),
                            vocalEnhancer = vocalEnhancer,
                            bandQFactors = qFactors,
                            bandFilterTypes = filterTypes
                        )
                    )
                    onDismiss()
                }
            )
        }
    }
}

@Composable
private fun CalibrationSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    val c = Studio.colors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = StudioType.caption, color = c.label)
            Text(text = valueText, style = StudioType.mono, fontSize = 11.sp, color = c.accent)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = c.accent,
                activeTrackColor = c.accent,
                inactiveTrackColor = c.separator
            )
        )
    }
}
