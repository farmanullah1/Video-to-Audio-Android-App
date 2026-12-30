package com.example.ui.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.GainEnvelopePreset
import com.example.domain.GainEnvelopePresets
import com.example.dsp.GainEnvelopeConfig
import com.example.dsp.GainEnvelopeMath
import com.example.dsp.GainKeyframe
import com.example.ui.components.GroupedCard
import com.example.ui.components.SecondaryButton
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.rememberStudioHaptics
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.log10

/**
 * Interactive draggable fade & mid-track dip gain envelope graph backed by the track waveform.
 */
@Composable
internal fun InteractiveGainEnvelopeCard(
    waveform: List<Float>,
    durationMs: Long,
    envelope: GainEnvelopeConfig,
    onEnvelopeChange: (GainEnvelopeConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val haptics = rememberStudioHaptics()
    var draggedIndex by remember { mutableIntStateOf(-1) }
    val safeDuration = durationMs.coerceAtLeast(1_000L)

    GroupedCard(modifier = modifier.testTag("interactive_gain_envelope_card")) {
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "GAIN ENVELOPE & FADES",
                        style = StudioType.sectionLabel,
                        color = c.labelSecondary
                    )
                }
                Text(
                    text = if (envelope.hasActiveEnvelope) "${envelope.keyframes.size} pts" else "Flat",
                    style = StudioType.mono,
                    fontSize = 10.sp,
                    color = if (envelope.hasActiveEnvelope) c.accent else c.labelTertiary
                )
            }

            // Preset curve chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GainEnvelopePreset.entries.forEach { preset ->
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(c.surfaceHighlight.copy(alpha = 0.65f))
                            .border(0.75.dp, c.glassStroke, Studio.pill)
                            .clickable(role = Role.Button) {
                                haptics.tick()
                                onEnvelopeChange(GainEnvelopePresets.build(preset, safeDuration))
                            }
                            .padding(horizontal = 12.dp)
                            .testTag("envelope_preset_${preset.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = preset.label,
                            style = StudioType.caption,
                            fontWeight = FontWeight.Medium,
                            color = c.label
                        )
                    }
                }
            }

            // Interactive waveform + draggable keyframe Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (c.isDark) Color(0xFF0E0D0B) else Color(0xFFF6F2E9))
                    .border(0.75.dp, c.glassStroke, RoundedCornerShape(16.dp))
                    .padding(horizontal = 10.dp, vertical = 10.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                        .pointerInput(envelope.keyframes) {
                            detectDragGestures(
                                onDragStart = { startOffset ->
                                    val pts = envelope.keyframes
                                    val bestIdx = pts.withIndex().minByOrNull { (_, kf) ->
                                        val px = kf.normalizedTime * size.width
                                        val py = dbToY(kf.clampedDb, size.height.toFloat())
                                        hypot(px - startOffset.x, py - startOffset.y)
                                    }?.takeIf { (_, kf) ->
                                        val px = kf.normalizedTime * size.width
                                        val py = dbToY(kf.clampedDb, size.height.toFloat())
                                        hypot(px - startOffset.x, py - startOffset.y) <= 58f
                                    }?.index ?: -1
                                    draggedIndex = bestIdx
                                    if (bestIdx >= 0) haptics.tick()
                                },
                                onDragEnd = { draggedIndex = -1 },
                                onDragCancel = { draggedIndex = -1 },
                                onDrag = { change, _ ->
                                    val idx = draggedIndex
                                    if (idx in envelope.keyframes.indices && size.width > 0 && size.height > 0) {
                                        change.consume()
                                        val t = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                        val db = yToDb(change.position.y, size.height.toFloat())
                                        val updated = envelope.keyframes.toMutableList()
                                        updated[idx] = GainKeyframe(t, db)
                                        onEnvelopeChange(envelope.copy(keyframes = updated.sortedBy { it.normalizedTime }))
                                    }
                                }
                            )
                        }
                        .testTag("gain_envelope_canvas")
                ) {
                    val w = size.width
                    val h = size.height
                    val zeroY = dbToY(0f, h)

                    // 0 dB reference line
                    drawLine(
                        color = c.separator.copy(alpha = 0.7f),
                        start = Offset(0f, zeroY),
                        end = Offset(w, zeroY),
                        strokeWidth = 1.2f
                    )

                    // Subtle background waveform bars
                    val bars = if (waveform.isNotEmpty()) waveform else List(40) { 0.45f }
                    val barStep = w / bars.size.coerceAtLeast(1)
                    bars.forEachIndexed { idx, amp ->
                        val bx = idx * barStep + barStep * 0.5f
                        val halfH = (abs(amp).coerceIn(0.05f, 1f) * h * 0.34f)
                        drawLine(
                            color = c.labelTertiary.copy(alpha = 0.28f),
                            start = Offset(bx, h * 0.5f - halfH),
                            end = Offset(bx, h * 0.5f + halfH),
                            strokeWidth = (barStep * 0.55f).coerceIn(1.5f, 4f),
                            cap = StrokeCap.Round
                        )
                    }

                    // Combined envelope curve path (fade-in, keyframes, fade-out)
                    val samples = 72
                    val linePath = Path()
                    val fillPath = Path()
                    for (s in 0..samples) {
                        val frac = s.toFloat() / samples.toFloat()
                        val posMs = (safeDuration * frac).toLong()
                        val linGain = GainEnvelopeMath.linearGainAt(posMs, safeDuration, envelope).coerceIn(0.001f, 4f)
                        val db = (20.0 * log10(linGain.toDouble())).toFloat().coerceIn(-24f, 6f)
                        val x = frac * w
                        val y = dbToY(db, h)
                        if (s == 0) {
                            linePath.moveTo(x, y)
                            fillPath.moveTo(x, h)
                            fillPath.lineTo(x, y)
                        } else {
                            linePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(w, h)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(listOf(c.accent.copy(alpha = 0.26f), Color.Transparent))
                    )
                    drawPath(
                        path = linePath,
                        color = c.accent,
                        style = Stroke(width = 3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    // Draggable keyframe handles
                    envelope.keyframes.forEachIndexed { idx, kf ->
                        val hx = kf.normalizedTime * w
                        val hy = dbToY(kf.clampedDb, h)
                        val active = idx == draggedIndex
                        drawCircle(color = c.accent.copy(alpha = 0.24f), radius = if (active) 13f else 10f, center = Offset(hx, hy))
                        drawCircle(color = c.accent, radius = if (active) 7f else 5.5f, center = Offset(hx, hy))
                        drawCircle(color = c.surfaceElevated, radius = 2.5f, center = Offset(hx, hy))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SecondaryButton(
                    text = "Add Dip Point",
                    icon = Icons.Default.Add,
                    onClick = {
                        haptics.confirm()
                        val existing = envelope.keyframes.toMutableList()
                        if (existing.isEmpty()) {
                            existing += GainKeyframe(0f, 0f)
                            existing += GainKeyframe(1f, 0f)
                        }
                        val nextFrac = ((existing.size * 0.23f) % 0.72f + 0.14f).coerceIn(0.12f, 0.88f)
                        existing += GainKeyframe(nextFrac, -6f)
                        onEnvelopeChange(envelope.copy(keyframes = existing.sortedBy { it.normalizedTime }))
                    },
                    modifier = Modifier.weight(1f).testTag("envelope_add_dip_btn")
                )
                Text(
                    text = "In ${envelope.fadeInMs / 1000f}s · Out ${envelope.fadeOutMs / 1000f}s",
                    style = StudioType.mono,
                    fontSize = 10.sp,
                    color = c.labelSecondary
                )
            }
        }
    }
}

private fun dbToY(db: Float, height: Float): Float {
    val clamped = db.coerceIn(-24f, 6f)
    // +6 dB near top (0.08), -24 dB near bottom (0.94)
    val norm = (6f - clamped) / 30f
    return (0.08f + norm * 0.86f) * height
}

private fun yToDb(y: Float, height: Float): Float {
    val norm = ((y / height.coerceAtLeast(1f)) - 0.08f) / 0.86f
    return (6f - norm * 30f).coerceIn(-24f, 6f)
}
