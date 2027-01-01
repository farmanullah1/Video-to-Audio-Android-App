package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import com.example.data.AudioRepository
import com.example.domain.ScrubberPreviewHelper
import com.example.domain.WaveformBarThickness
import com.example.domain.WaveformColorTheme
import com.example.domain.WaveformCuePin
import com.example.domain.WaveformStyle
import com.example.domain.WaveformSymmetry
import com.example.ui.theme.LocalStudioCustomization
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.glass
import kotlin.math.abs
import kotlin.math.sin

internal data class WaveformViewport(
    val startFraction: Float,
    val endFraction: Float,
    val zoomScale: Float
) {
    val span: Float get() = (endFraction - startFraction).coerceAtLeast(1f / 8f)
}

internal fun computeWaveformViewport(
    zoomScale: Float,
    focusFraction: Float
): WaveformViewport {
    val clampedZoom = zoomScale.coerceIn(1f, 8f)
    val span = 1f / clampedZoom
    val halfSpan = span / 2f
    val clampedCenter = focusFraction.coerceIn(halfSpan, 1f - halfSpan)
    val start = (clampedCenter - halfSpan).coerceIn(0f, 1f - span)
    return WaveformViewport(
        startFraction = start,
        endFraction = (start + span).coerceIn(span, 1f),
        zoomScale = clampedZoom
    )
}

internal fun fractionFromCanvasX(
    x: Float,
    width: Float,
    viewport: WaveformViewport
): Float {
    if (width <= 0f) return viewport.startFraction
    val local = (x / width).coerceIn(0f, 1f)
    return (viewport.startFraction + local * viewport.span).coerceIn(0f, 1f)
}

internal fun heatmapColorForAmplitude(
    amp: Float,
    quietColor: Color,
    accentColor: Color,
    warningColor: Color,
    dangerColor: Color
): Color {
    val a = abs(amp).coerceIn(0f, 1f)
    return when {
        a < 0.48f -> lerp(quietColor, accentColor, (a / 0.48f).coerceIn(0f, 1f))
        a < 0.85f -> lerp(accentColor, warningColor, ((a - 0.48f) / 0.37f).coerceIn(0f, 1f))
        else -> lerp(warningColor, dangerColor, ((a - 0.85f) / 0.15f).coerceIn(0f, 1f))
    }
}

@Composable
fun WaveformScrubber(
    waveform: List<Float>,
    progress: Float,
    durationMs: Long,
    onSeek: (Float) -> Unit,
    trimStartFraction: Float? = null,
    trimEndFraction: Float? = null,
    loopRangeFractions: Pair<Float, Float>? = null,
    markerFractions: List<Float> = emptyList(),
    cuePins: List<WaveformCuePin> = emptyList(),
    lyricsText: String = "",
    transcriptText: String = "",
    enableZoom: Boolean = false,
    onScrubAudition: ((Float) -> Unit)? = null,
    onScrubEnd: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val custom = LocalStudioCustomization.current
    val waveStyle = custom.waveformStyle
    val waveTheme = custom.waveformColorTheme
    val barThickness = custom.waveformBarThickness
    val waveSymmetry = custom.waveformSymmetry
    val haptic = LocalHapticFeedback.current
    var lastHapticDetent by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(progress) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var viewCenterFraction by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }

    val rawProgress = if (isDragging) dragFraction else progress
    val activeProgress = if (rawProgress.isNaN()) 0f else rawProgress.coerceIn(0f, 1f)

    // Keep playhead comfortably inside zoomed viewport while playing.
    LaunchedEffect(activeProgress, zoomScale, isDragging) {
        if (zoomScale > 1.01f && !isDragging) {
            val vp = computeWaveformViewport(zoomScale, viewCenterFraction)
            if (activeProgress < vp.startFraction || activeProgress > vp.endFraction) {
                viewCenterFraction = activeProgress
            }
        }
    }

    val viewport = computeWaveformViewport(zoomScale, viewCenterFraction)
    val points = remember(waveform) {
        if (waveform.isNotEmpty()) waveform else List(64) { i ->
            (sin(i * 0.42) * 0.36 + 0.52).toFloat().coerceIn(0.16f, 0.92f)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (isDragging && durationMs > 0L) {
            val previewMs = (durationMs * activeProgress).toLong()
            val snippet = remember(previewMs / 400L, lyricsText, transcriptText) {
                ScrubberPreviewHelper.snippetAt(previewMs, lyricsText, transcriptText)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .glass(Studio.pill, accentTint = c.accent, elevated = true)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                        .testTag("waveform_scrub_bubble"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = AudioRepository.formatDuration(previewMs) +
                            if (zoomScale > 1.05f) "  ·  ${formatZoomLabel(zoomScale)}" else "",
                        style = StudioType.mono,
                        color = c.accent
                    )
                    if (!snippet.isNullOrBlank()) {
                        Text(
                            text = snippet,
                            style = StudioType.caption,
                            color = c.labelSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("waveform_scrub_snippet")
                        )
                    }
                }
            }
        }

        val currentFormatted = AudioRepository.formatDuration((durationMs * activeProgress).toLong())
        val totalFormatted = AudioRepository.formatDuration(durationMs)
        val loopSummary = if (loopRangeFractions != null && durationMs > 0L) {
            val loopStart = AudioRepository.formatDuration((durationMs * minOf(loopRangeFractions.first, loopRangeFractions.second)).toLong())
            val loopEnd = AudioRepository.formatDuration((durationMs * maxOf(loopRangeFractions.first, loopRangeFractions.second)).toLong())
            ", A-B loop $loopStart to $loopEnd"
        } else {
            ""
        }
        val markerSummary = if (markerFractions.isNotEmpty()) ", ${markerFractions.size} markers" else ""
        val zoomSummary = if (zoomScale > 1.05f) ", zoom ${formatZoomLabel(zoomScale)}" else ""

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(Studio.pill)
                .semantics(mergeDescendants = true) {
                    contentDescription = "Audio waveform scrubber"
                    stateDescription = "$currentFormatted of $totalFormatted$loopSummary$markerSummary$zoomSummary"
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = activeProgress,
                        range = 0f..1f
                    )
                    setProgress { targetValue ->
                        val clamped = targetValue.coerceIn(0f, 1f)
                        onSeek(clamped)
                        true
                    }
                }
                .pointerInput(points, durationMs, enableZoom, onScrubAudition, onScrubEnd) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        if (size.width <= 0) return@awaitEachGesture
                        var wasPinch = false
                        var moved = false
                        val startVp = computeWaveformViewport(zoomScale, viewCenterFraction)
                        val downFraction = fractionFromCanvasX(firstDown.position.x, size.width.toFloat(), startVp)
                        isDragging = true
                        dragFraction = downFraction
                        onScrubAudition?.invoke(downFraction)

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break

                            if (enableZoom && pressed.size >= 2) {
                                wasPinch = true
                                val zChange = event.calculateZoom()
                                val pan = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = false)
                                val currentVp = computeWaveformViewport(zoomScale, viewCenterFraction)
                                val centroidFrac = fractionFromCanvasX(centroid.x, size.width.toFloat(), currentVp)
                                val nextZoom = (zoomScale * zChange).coerceIn(1f, 8f)
                                val panDeltaFrac = -(pan.x / size.width.toFloat()) * currentVp.span
                                zoomScale = nextZoom
                                viewCenterFraction = (centroidFrac + panDeltaFrac).coerceIn(0f, 1f)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else if (!wasPinch) {
                                val change = pressed.first()
                                if (change.positionChanged()) {
                                    moved = true
                                    change.consume()
                                    val currentVp = computeWaveformViewport(zoomScale, viewCenterFraction)
                                    val frac = fractionFromCanvasX(change.position.x, size.width.toFloat(), currentVp)
                                    dragFraction = frac
                                    if (abs(frac - lastHapticDetent) > (0.05f / zoomScale.coerceAtLeast(1f))) {
                                        lastHapticDetent = frac
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    if (onScrubAudition != null) {
                                        onScrubAudition(frac)
                                    } else {
                                        onSeek(frac)
                                    }
                                }
                            }
                        }

                        isDragging = false
                        if (!wasPinch) {
                            if (!moved) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSeek(dragFraction)
                            onScrubEnd?.invoke()
                        } else {
                            onScrubEnd?.invoke()
                        }
                    }
                }
        ) {
            val count = points.size.coerceAtLeast(1)
            val totalWidth = size.width
            val canvasHeight = size.height
            if (totalWidth <= 0f || canvasHeight <= 0f) return@Canvas

            val vp = viewport
            fun toX(globalFrac: Float): Float = ((globalFrac - vp.startFraction) / vp.span) * totalWidth

            if (loopRangeFractions != null) {
                val rawStart = minOf(loopRangeFractions.first, loopRangeFractions.second).coerceIn(0f, 1f)
                val rawEnd = maxOf(loopRangeFractions.first, loopRangeFractions.second).coerceIn(0f, 1f)
                val loopStart = toX(rawStart).coerceIn(0f, totalWidth)
                val loopEnd = toX(rawEnd).coerceIn(0f, totalWidth)
                if (loopEnd > loopStart) {
                    drawRoundRect(
                        color = c.accent.copy(alpha = if (c.isDark) 0.22f else 0.14f),
                        topLeft = Offset(loopStart, 2f),
                        size = Size(loopEnd - loopStart, canvasHeight - 4f),
                        cornerRadius = CornerRadius(10f, 10f)
                    )
                    if (rawStart in vp.startFraction..vp.endFraction) {
                        drawLine(c.accent.copy(alpha = 0.7f), Offset(loopStart, 2f), Offset(loopStart, canvasHeight - 2f), 2f)
                    }
                    if (rawEnd in vp.startFraction..vp.endFraction) {
                        drawLine(c.accent.copy(alpha = 0.7f), Offset(loopEnd, 2f), Offset(loopEnd, canvasHeight - 2f), 2f)
                    }
                }
            }

            if (trimStartFraction != null && trimEndFraction != null) {
                val startX = toX(trimStartFraction.coerceIn(0f, 1f)).coerceIn(0f, totalWidth)
                val endX = toX(trimEndFraction.coerceIn(0f, 1f)).coerceIn(0f, totalWidth)
                if (endX > startX) {
                    drawRoundRect(
                        color = c.accentSoft,
                        topLeft = Offset(startX, 2f),
                        size = Size(endX - startX, canvasHeight - 4f),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                }
            }

            fun playedColorAt(frac: Float, amp: Float = 0.5f): Color = when (waveTheme) {
                WaveformColorTheme.ACCENT -> c.accent
                WaveformColorTheme.OCEAN -> lerp(Color(waveTheme.startArgb), Color(waveTheme.endArgb), frac.coerceIn(0f, 1f))
                WaveformColorTheme.SUNSET -> lerp(Color(waveTheme.startArgb), Color(waveTheme.endArgb), frac.coerceIn(0f, 1f))
                WaveformColorTheme.MONO -> lerp(c.labelSecondary, c.label, frac.coerceIn(0f, 1f))
                WaveformColorTheme.ADAPTIVE -> lerp(c.accent, c.thirdParty, frac.coerceIn(0f, 1f))
                WaveformColorTheme.HEATMAP -> heatmapColorForAmplitude(
                    amp = amp,
                    quietColor = c.labelTertiary,
                    accentColor = c.accent,
                    warningColor = c.warning,
                    dangerColor = c.danger
                )
            }

            val virtualWidth = totalWidth * vp.zoomScale
            val slotW = virtualWidth / count
            val barWidth = (slotW * barThickness.barFillRatio).coerceIn(1.5f, 16f)
            val cornerPx = (barThickness.cornerDp * density).coerceAtMost(barWidth / 2f)

            when (waveStyle) {
                WaveformStyle.BARS -> {
                    val midY = canvasHeight / 2f
                    points.forEachIndexed { i, amp ->
                        val barFraction = i / count.toFloat()
                        if (barFraction < vp.startFraction - (1f / count) || barFraction > vp.endFraction + (1f / count)) {
                            return@forEachIndexed
                        }
                        val isPlayed = barFraction <= activeProgress
                        val inTrimRange = if (trimStartFraction != null && trimEndFraction != null) {
                            barFraction in trimStartFraction..trimEndFraction
                        } else true
                        val clampedAmp = amp.coerceIn(0.14f, 1f)
                        val x = toX(barFraction)
                        val barColor = when {
                            isPlayed && inTrimRange -> playedColorAt(barFraction, amp)
                            inTrimRange && waveTheme == WaveformColorTheme.HEATMAP && abs(amp) >= 0.90f ->
                                c.danger.copy(alpha = if (c.isDark) 0.58f else 0.45f)
                            inTrimRange -> c.labelTertiary.copy(alpha = if (c.isDark) 0.72f else 0.55f)
                            else -> c.labelTertiary.copy(alpha = if (c.isDark) 0.30f else 0.22f)
                        }
                        when (waveSymmetry) {
                            WaveformSymmetry.CENTERED -> {
                                val barHeight = canvasHeight * 0.86f * clampedAmp
                                drawRoundRect(
                                    color = barColor,
                                    topLeft = Offset(x, (canvasHeight - barHeight) / 2f),
                                    size = Size(barWidth, barHeight),
                                    cornerRadius = CornerRadius(cornerPx, cornerPx)
                                )
                            }
                            WaveformSymmetry.TOP -> {
                                val barHeight = canvasHeight * 0.88f * clampedAmp
                                drawRoundRect(
                                    color = barColor,
                                    topLeft = Offset(x, canvasHeight - barHeight),
                                    size = Size(barWidth, barHeight),
                                    cornerRadius = CornerRadius(cornerPx, cornerPx)
                                )
                            }
                            WaveformSymmetry.MIRROR_SPLIT -> {
                                val halfH = (canvasHeight * 0.42f * clampedAmp).coerceAtLeast(2f)
                                val gapHalf = 1.5f
                                drawRoundRect(
                                    color = barColor,
                                    topLeft = Offset(x, (midY - gapHalf - halfH).coerceAtLeast(0f)),
                                    size = Size(barWidth, halfH),
                                    cornerRadius = CornerRadius(cornerPx, cornerPx)
                                )
                                val reflH = (halfH * 0.72f).coerceAtLeast(1.5f)
                                drawRoundRect(
                                    color = barColor.copy(alpha = barColor.alpha * 0.58f),
                                    topLeft = Offset(x, midY + gapHalf),
                                    size = Size(barWidth, reflH),
                                    cornerRadius = CornerRadius(cornerPx, cornerPx)
                                )
                            }
                        }
                    }
                }
                WaveformStyle.MIRROR_LINE -> {
                    val midY = canvasHeight / 2f
                    val unplayedPath = Path()
                    val playedPath = Path()
                    var firstPlayed = true
                    var firstUnplayed = true
                    points.forEachIndexed { i, amp ->
                        val frac = i / count.toFloat()
                        if (frac < vp.startFraction - (2f / count) || frac > vp.endFraction + (2f / count)) return@forEachIndexed
                        val x = toX(frac)
                        val halfH = canvasHeight * 0.42f * amp.coerceIn(0.08f, 1f)
                        if (frac <= activeProgress) {
                            if (firstPlayed) {
                                playedPath.moveTo(x, midY - halfH)
                                firstPlayed = false
                            } else playedPath.lineTo(x, midY - halfH)
                        } else {
                            if (firstUnplayed) {
                                unplayedPath.moveTo(x, midY - halfH)
                                firstUnplayed = false
                            } else unplayedPath.lineTo(x, midY - halfH)
                        }
                    }
                    // Mirror lower half symmetrically via direct line segments for crisp performance
                    points.forEachIndexed { i, amp ->
                        val frac = i / count.toFloat()
                        if (frac < vp.startFraction - (1f / count) || frac > vp.endFraction + (1f / count)) return@forEachIndexed
                        val x = toX(frac)
                        val halfH = canvasHeight * 0.40f * amp.coerceIn(0.08f, 1f)
                        val isPlayed = frac <= activeProgress
                        val col = if (isPlayed) playedColorAt(frac, amp).copy(alpha = 0.28f) else c.labelTertiary.copy(alpha = 0.16f)
                        drawLine(col, Offset(x, midY - halfH), Offset(x, midY + halfH), strokeWidth = 2.2f)
                    }
                    drawPath(unplayedPath, color = c.labelTertiary.copy(alpha = 0.65f), style = Stroke(2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(playedPath, color = playedColorAt(activeProgress, 0.7f), style = Stroke(2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                WaveformStyle.STEP -> {
                    val midY = canvasHeight / 2f
                    val stepW = (slotW * barThickness.barFillRatio.coerceAtLeast(0.55f)).coerceAtLeast(2f)
                    points.forEachIndexed { i, amp ->
                        val frac = i / count.toFloat()
                        if (frac < vp.startFraction - (1f / count) || frac > vp.endFraction + (1f / count)) return@forEachIndexed
                        val x = toX(frac)
                        val h = canvasHeight * 0.78f * amp.coerceIn(0.10f, 1f)
                        val col = if (frac <= activeProgress) playedColorAt(frac, amp) else c.labelTertiary.copy(alpha = 0.48f)
                        when (waveSymmetry) {
                            WaveformSymmetry.CENTERED -> drawRect(color = col, topLeft = Offset(x, midY - h / 2f), size = Size(stepW, h))
                            WaveformSymmetry.TOP -> drawRect(color = col, topLeft = Offset(x, canvasHeight - h), size = Size(stepW, h))
                            WaveformSymmetry.MIRROR_SPLIT -> {
                                drawRect(color = col, topLeft = Offset(x, midY - 1.5f - h * 0.52f), size = Size(stepW, h * 0.52f))
                                drawRect(color = col.copy(alpha = col.alpha * 0.58f), topLeft = Offset(x, midY + 1.5f), size = Size(stepW, h * 0.38f))
                            }
                        }
                    }
                }
                WaveformStyle.MINIMAL -> {
                    val midY = canvasHeight / 2f
                    val trackStart = toX(0f).coerceIn(0f, totalWidth)
                    val trackEnd = toX(1f).coerceIn(0f, totalWidth)
                    drawLine(c.labelTertiary.copy(alpha = 0.35f), Offset(trackStart, midY), Offset(trackEnd, midY), strokeWidth = 6f, cap = StrokeCap.Round)
                    val progX = toX(activeProgress).coerceIn(trackStart, trackEnd)
                    drawLine(playedColorAt(activeProgress, 0.6f), Offset(trackStart, midY), Offset(progX, midY), strokeWidth = 6f, cap = StrokeCap.Round)
                    // Subtle amplitude ticks along track
                    points.forEachIndexed { i, amp ->
                        if (i % 3 != 0) return@forEachIndexed
                        val frac = i / count.toFloat()
                        if (frac !in vp.startFraction..vp.endFraction) return@forEachIndexed
                        val x = toX(frac)
                        val tickH = 4f + amp * (canvasHeight * 0.30f)
                        val col = if (frac <= activeProgress) playedColorAt(frac, amp).copy(alpha = 0.75f) else c.labelTertiary.copy(alpha = 0.25f)
                        drawLine(col, Offset(x, midY - tickH / 2f), Offset(x, midY + tickH / 2f), strokeWidth = 2f, cap = StrokeCap.Round)
                    }
                }
            }

            if (cuePins.isNotEmpty()) {
                cuePins.forEach { pin ->
                    val clamped = pin.fraction.coerceIn(0f, 1f)
                    if (clamped in vp.startFraction..vp.endFraction) {
                        val mx = toX(clamped).coerceIn(5f, maxOf(5f, totalWidth - 5f))
                        val pinColor = if (pin.category.tintArgb != 0L) Color(pin.category.tintArgb) else c.accent
                        drawLine(
                            color = pinColor.copy(alpha = 0.65f),
                            start = Offset(mx, 8f),
                            end = Offset(mx, canvasHeight - 4f),
                            strokeWidth = 1.6f
                        )
                        drawCircle(
                            color = pinColor,
                            radius = 4.6f,
                            center = Offset(mx, 8f)
                        )
                        drawCircle(
                            color = c.surfaceElevated,
                            radius = 1.6f,
                            center = Offset(mx, 8f)
                        )
                    }
                }
            } else {
                markerFractions.forEach { markerFrac ->
                    val clamped = markerFrac.coerceIn(0f, 1f)
                    if (clamped in vp.startFraction..vp.endFraction) {
                        val mx = toX(clamped).coerceIn(3f, maxOf(3f, totalWidth - 3f))
                        drawCircle(color = c.warning, radius = 3.5f, center = Offset(mx, canvasHeight - 5f))
                    }
                }
            }

            if (activeProgress in vp.startFraction..vp.endFraction) {
                val safeMaxX = maxOf(4f, totalWidth - 4f)
                val cursorX = toX(activeProgress).coerceIn(4f, safeMaxX)
                drawLine(c.accent, Offset(cursorX, 4f), Offset(cursorX, canvasHeight - 4f), 3f)
                drawCircle(c.accent, radius = if (isDragging) 7.5f else 5.5f, center = Offset(cursorX, 6f))
            }
        }

        if (enableZoom) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ZOOM",
                    style = StudioType.sectionLabel,
                    color = c.labelTertiary,
                    modifier = Modifier.padding(end = 4.dp)
                )
                listOf(1f, 2f, 4f, 8f).forEach { preset ->
                    val active = abs(zoomScale - preset) < 0.35f ||
                        (preset == 8f && zoomScale >= 7.5f)
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (active) c.accentSoft else Color.Transparent)
                            .border(
                                0.75.dp,
                                if (active) c.accent else c.separator,
                                Studio.pill
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                zoomScale = preset
                                viewCenterFraction = activeProgress
                            }
                            .padding(horizontal = 12.dp)
                            .testTag("waveform_zoom_${preset.toInt()}x"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${preset.toInt()}×",
                            style = StudioType.mono,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) c.accent else c.labelSecondary
                        )
                    }
                }
            }
        }
    }
}

private fun formatZoomLabel(zoom: Float): String {
    val rounded = ((zoom * 10f).toInt()) / 10f
    return if (abs(rounded - rounded.toInt()) < 0.05f) "${rounded.toInt()}×" else "${rounded}×"
}
