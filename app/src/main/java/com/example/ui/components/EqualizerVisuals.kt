package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dsp.AudioEqualizerHelper
import com.example.dsp.DynamicsMeterSample
import com.example.dsp.EqCurveMath
import com.example.dsp.EqFilterType
import com.example.dsp.EqualizerState
import com.example.dsp.HeadroomStatus
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun VisualEqCurveEditor(
    bands: List<Int>,
    bassBoostStrength: Int,
    vocalEnhancer: Boolean,
    enabled: Boolean,
    qFactors: List<Float> = List(5) { EqualizerState.DEFAULT_Q_FACTOR },
    filterTypes: List<EqFilterType> = List(5) { EqFilterType.PEAKING },
    selectedBandIndex: Int = -1,
    onSelectBand: (Int) -> Unit = {},
    onBandChange: (bandIndex: Int, newDb: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    var activeBandIndex by remember { mutableIntStateOf(-1) }

    val curveDb = remember(bands, bassBoostStrength, vocalEnhancer, enabled, qFactors, filterTypes) {
        EqCurveMath.evaluateResponseCurveDb(
            bandLevelsDb = bands,
            bassBoostStrength = bassBoostStrength,
            vocalEnhancer = vocalEnhancer,
            enabled = enabled,
            qFactors = qFactors,
            filterTypes = filterTypes
        )
    }

    val bandFractions = remember {
        EqCurveMath.CENTER_FREQUENCIES_HZ.map { EqCurveMath.frequencyToLogFraction(it) }
    }
    val bandLabels = remember { listOf("60", "230", "910", "3.6k", "14k") }

    val accentColor = if (enabled) c.accent else c.labelTertiary
    val gridColor = c.separator.copy(alpha = 0.7f)
    val zeroLineColor = c.labelTertiary.copy(alpha = 0.55f)
    val surfaceBg = c.surfaceElevated

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(surfaceBg)
            .border(0.75.dp, c.glassStroke, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "FREQUENCY RESPONSE CURVE",
                style = StudioType.sectionLabel,
                color = c.labelSecondary
            )
            val focusedIdx = if (activeBandIndex in 0..4) activeBandIndex else selectedBandIndex
            val readout = if (focusedIdx in 0..4) {
                val valDb = bands.getOrElse(focusedIdx) { 0 }
                val qVal = qFactors.getOrElse(focusedIdx) { EqualizerState.DEFAULT_Q_FACTOR }
                "${bandLabels[focusedIdx]} Hz: ${if (valDb > 0) "+" else ""}$valDb dB · Q${"%.1f".format(qVal)}"
            } else if (!enabled) {
                "Bypassed"
            } else {
                "Tap or drag nodes"
            }
            Text(
                text = readout,
                style = StudioType.mono,
                fontSize = 11.sp,
                color = accentColor
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(c.background.copy(alpha = if (c.isDark) 0.55f else 0.35f))
                .semantics {
                    contentDescription = "Interactive 5-band equalizer frequency response curve"
                }
                .testTag("visual_eq_curve_canvas")
                .pointerInput(enabled, bands) {
                    fun updateAt(offset: Offset) {
                        val padX = 14.dp.toPx()
                        val padY = 14.dp.toPx()
                        val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                        val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
                        val xNorm = ((offset.x - padX) / usableW).coerceIn(0f, 1f)
                        var nearestIdx = 0
                        var bestDist = Float.MAX_VALUE
                        bandFractions.forEachIndexed { idx, frac ->
                            val d = abs(frac - xNorm)
                            if (d < bestDist) {
                                bestDist = d
                                nearestIdx = idx
                            }
                        }
                        activeBandIndex = nearestIdx
                        onSelectBand(nearestIdx)
                        val yNorm = ((offset.y - padY) / usableH).coerceIn(0f, 1f)
                        val targetDb = ((0.5f - yNorm) * 24f).roundToInt().coerceIn(-12, 12)
                        if (bands.getOrElse(nearestIdx) { 0 } != targetDb) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBandChange(nearestIdx, targetDb)
                        }
                    }

                    detectTapGestures { offset ->
                        updateAt(offset)
                    }
                }
                .pointerInput(enabled, bands) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            val padX = 14.dp.toPx()
                            val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                            val xNorm = ((offset.x - padX) / usableW).coerceIn(0f, 1f)
                            var nearestIdx = 0
                            var bestDist = Float.MAX_VALUE
                            bandFractions.forEachIndexed { idx, frac ->
                                val d = abs(frac - xNorm)
                                if (d < bestDist) {
                                    bestDist = d
                                    nearestIdx = idx
                                }
                            }
                            activeBandIndex = nearestIdx
                            onSelectBand(nearestIdx)
                        },
                        onDragEnd = { activeBandIndex = -1 },
                        onDragCancel = { activeBandIndex = -1 },
                        onDrag = { change, _ ->
                            change.consume()
                            val idx = activeBandIndex
                            if (idx in 0..4) {
                                val padY = 14.dp.toPx()
                                val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
                                val yNorm = ((change.position.y - padY) / usableH).coerceIn(0f, 1f)
                                val targetDb = ((0.5f - yNorm) * 24f).roundToInt().coerceIn(-12, 12)
                                if (bands.getOrElse(idx) { 0 } != targetDb) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onBandChange(idx, targetDb)
                                }
                            }
                        }
                    )
                }
        ) {
            val padX = 14.dp.toPx()
            val padY = 14.dp.toPx()
            val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
            val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
            val zeroY = padY + usableH * 0.5f

            fun dbToY(db: Float): Float {
                val clamped = db.coerceIn(-15f, 15f)
                return zeroY - (clamped / 15f) * (usableH * 0.5f)
            }

            // Horizontal dB grid (+12, +6, 0, -6, -12)
            for (dbStep in listOf(-12f, -6f, 6f, 12f)) {
                val y = dbToY(dbStep)
                drawLine(
                    color = gridColor.copy(alpha = 0.35f),
                    start = Offset(padX, y),
                    end = Offset(size.width - padX, y),
                    strokeWidth = 1.dp.toPx()
                )
            }
            drawLine(
                color = zeroLineColor,
                start = Offset(padX, zeroY),
                end = Offset(size.width - padX, zeroY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            )

            // Vertical frequency lines
            bandFractions.forEach { frac ->
                val x = padX + frac * usableW
                drawLine(
                    color = gridColor.copy(alpha = 0.3f),
                    start = Offset(x, padY),
                    end = Offset(x, size.height - padY),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Curve path + gradient fill back to 0 dB line
            val strokePath = Path()
            val fillPath = Path()
            val stepCount = (curveDb.size - 1).coerceAtLeast(1)
            curveDb.forEachIndexed { i, db ->
                val x = padX + (i.toFloat() / stepCount.toFloat()) * usableW
                val y = dbToY(db)
                if (i == 0) {
                    strokePath.moveTo(x, y)
                    fillPath.moveTo(x, zeroY)
                    fillPath.lineTo(x, y)
                } else {
                    strokePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(padX + usableW, zeroY)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = if (enabled) 0.28f else 0.10f),
                        accentColor.copy(alpha = 0.03f),
                        accentColor.copy(alpha = if (enabled) 0.22f else 0.08f)
                    )
                )
            )

            drawPath(
                path = strokePath,
                color = accentColor,
                style = Stroke(
                    width = if (reduceMotion) 2.2.dp.toPx() else 2.6.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // Interactive Band Nodes
            bandFractions.forEachIndexed { idx, frac ->
                val x = padX + frac * usableW
                val bandDb = if (enabled) bands.getOrElse(idx) { 0 }.toFloat() else 0f
                val y = dbToY(bandDb)
                val isActive = idx == activeBandIndex || idx == selectedBandIndex
                if (isActive) {
                    drawCircle(
                        color = accentColor.copy(alpha = 0.28f),
                        radius = 13.dp.toPx(),
                        center = Offset(x, y)
                    )
                }
                drawCircle(
                    color = accentColor,
                    radius = if (isActive) 7.dp.toPx() else 5.5.dp.toPx(),
                    center = Offset(x, y)
                )
                drawCircle(
                    color = c.surfaceElevated,
                    radius = if (isActive) 3.dp.toPx() else 2.2.dp.toPx(),
                    center = Offset(x, y)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            bandLabels.forEach { hz ->
                Text(
                    text = hz,
                    style = StudioType.mono,
                    fontSize = 10.sp,
                    color = c.labelTertiary
                )
            }
        }
    }
}

@Composable
fun LiveDynamicsMeter(
    spectrumBands: List<Float>,
    isPlaying: Boolean,
    compressDynamics: Boolean,
    equalizerState: EqualizerState,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val reduceMotion = LocalReduceMotion.current
    var prevShortTermLufs by remember { mutableFloatStateOf(-60f) }
    val sample: DynamicsMeterSample = remember(spectrumBands, isPlaying, compressDynamics, equalizerState) {
        EqCurveMath.computeDynamicsMeterSample(
            spectrumBands = spectrumBands,
            isPlaying = isPlaying,
            compressDynamics = compressDynamics,
            equalizerState = equalizerState,
            prevShortTermLufs = prevShortTermLufs
        )
    }
    LaunchedEffect(sample.shortTermLufs, isPlaying) {
        prevShortTermLufs = if (isPlaying) sample.shortTermLufs else -60f
    }

    val pulseAlpha = if (sample.headroomStatus == HeadroomStatus.CLIP && !reduceMotion && isPlaying) {
        val transition = rememberInfiniteTransition(label = "clip_pulse")
        transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.52f,
            animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
            label = "clip_pulse_alpha"
        ).value
    } else 1f

    val targetOut by animateFloatAsState(
        targetValue = sample.outputLevelFraction,
        animationSpec = tween(if (reduceMotion) 0 else 90),
        label = "dyn_out_meter"
    )
    val targetGrFraction by animateFloatAsState(
        targetValue = (sample.gainReductionDb / 12f).coerceIn(0f, 1f),
        animationSpec = tween(if (reduceMotion) 0 else 90),
        label = "dyn_gr_meter"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(c.surfaceElevated)
            .border(0.75.dp, c.glassStroke, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("live_dynamics_meter"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (compressDynamics) "LIVE COMPRESSOR & LUFS METER" else "LUFS & PEAK HEADROOM",
                style = StudioType.sectionLabel,
                color = c.labelSecondary
            )
            val statusText = when {
                !isPlaying -> "Idle"
                compressDynamics && !AudioEqualizerHelper.supportsRealtimeDynamics ->
                    "Bake · -${"%.1f".format(sample.gainReductionDb)} dB GR"
                compressDynamics ->
                    "-${"%.1f".format(sample.gainReductionDb)} dB GR"
                else ->
                    "${(targetOut * 100).roundToInt()}% RMS"
            }
            Text(
                text = statusText,
                style = StudioType.mono,
                fontSize = 11.sp,
                color = if (compressDynamics && sample.gainReductionDb > 0.5f) c.warning else c.accent
            )
        }

        // Momentary / Short-Term LUFS + Peak Headroom Warning Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val lufsText = if (isPlaying) {
                "M ${"%.1f".format(sample.momentaryLufs)} · S ${"%.1f".format(sample.shortTermLufs)} LUFS"
            } else {
                "M --.- · S --.- LUFS"
            }
            Text(
                text = lufsText,
                style = StudioType.mono,
                fontSize = 10.5.sp,
                color = c.labelSecondary
            )
            val badgeColor = when (sample.headroomStatus) {
                HeadroomStatus.CLIP -> c.danger
                HeadroomStatus.WARN -> c.warning
                HeadroomStatus.OK -> c.success
            }
            val peakLabel = if (isPlaying) {
                "${"%.1f".format(sample.peakDbFs)} dBFS · ${sample.headroomStatus.label}"
            } else {
                "Peak --.-"
            }
            Box(
                modifier = Modifier
                    .alpha(pulseAlpha)
                    .clip(Studio.pill)
                    .background(badgeColor.copy(alpha = 0.14f))
                    .border(0.75.dp, badgeColor.copy(alpha = 0.4f), Studio.pill)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .testTag("peak_headroom_badge")
            ) {
                Text(
                    text = peakLabel,
                    style = StudioType.mono,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = badgeColor
                )
            }
        }

        val trackBg = c.separator.copy(alpha = 0.5f)
        val outAccent = c.accent
        val warnColor = c.warning
        val okColor = c.success

        // Output Level Bar
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
        ) {
            drawRoundRect(
                color = trackBg,
                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                size = size
            )
            val fillW = (size.width * targetOut).coerceAtLeast(if (isPlaying) 4.dp.toPx() else 0f)
            if (fillW > 0f) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(okColor, outAccent, warnColor)),
                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                    size = Size(fillW, size.height)
                )
            }
        }

        if (compressDynamics) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "GR",
                    style = StudioType.mono,
                    fontSize = 10.sp,
                    color = c.labelTertiary
                )
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(7.dp)
                ) {
                    drawRoundRect(
                        color = trackBg,
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                        size = size
                    )
                    val grW = size.width * targetGrFraction
                    if (grW > 0f) {
                        val startX = size.width - grW
                        drawRoundRect(
                            color = warnColor,
                            topLeft = Offset(startX, 0f),
                            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                            size = Size(grW, size.height)
                        )
                    }
                }
            }
        }
    }
}
