package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dsp.FadeCurveType
import com.example.dsp.GainEnvelopeConfig
import com.example.dsp.GainEnvelopeMath
import com.example.dsp.GainKeyframe
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import kotlin.math.roundToInt

data class StudioTooltipTopic(
    val id: String,
    val title: String,
    val body: String,
    val tip: String
)

object StudioTooltipCatalog {
    val Q_FACTOR = StudioTooltipTopic(
        id = "q_factor",
        title = "Q-Factor (Bandwidth)",
        body = "Controls how narrow or wide each EQ band affects neighboring frequencies.",
        tip = "Use lower Q (0.5–1.0) for smooth musical shaping, or higher Q (3.0–6.0) to notch out harsh hum or whistle."
    )
    val FILTER_TYPE = StudioTooltipTopic(
        id = "filter_type",
        title = "Shelf vs Peaking",
        body = "Peaking boosts or cuts around one frequency. Low Shelf tilts everything below; High Shelf tilts everything above.",
        tip = "Try Low Shelf at 60 Hz to tame rumble, or High Shelf at 14 kHz to add gentle studio air."
    )
    val LUFS_TARGET = StudioTooltipTopic(
        id = "lufs_target",
        title = "LUFS Loudness",
        body = "Perceived loudness measured over time. -16 LUFS suits mobile podcasts and voice memos; -14 LUFS matches streaming platforms.",
        tip = "Keep true peak headroom below -1.0 dB to avoid clipping on Bluetooth speakers."
    )
    val NOISE_GATE = StudioTooltipTopic(
        id = "noise_gate",
        title = "Noise Gate Threshold",
        body = "Automatically attenuates quiet background hiss, fan hum, or room noise whenever speech drops below the threshold.",
        tip = "Start near -44 dB with a -20 dB floor so breaths fade naturally instead of cutting abruptly."
    )
    val DE_ESSER = StudioTooltipTopic(
        id = "de_esser",
        title = "De-Esser Band",
        body = "Dynamically softens sharp 'S', 'T', and 'Sh' sibilance between 4 and 10 kHz only when it spikes.",
        tip = "Most vocal harshness sits between 5.5 kHz and 7.5 kHz."
    )
    val VOCAL_CLARITY = StudioTooltipTopic(
        id = "vocal_clarity",
        title = "Vocal Clarity & Warmth",
        body = "Trims boxy low-mid mud, adds articulate speech presence, and applies gentle analog-style harmonic warmth.",
        tip = "Blend 20–40% warmth for natural podcast tone without harsh distortion."
    )
}

/**
 * Accessible 48.dp info icon that opens a crisp, dismissible studio tooltip modal.
 */
@Composable
fun StudioInfoTooltipButton(
    topic: StudioTooltipTopic,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    var show by remember { mutableStateOf(false) }

    IconButton(
        onClick = { show = true },
        modifier = modifier
            .size(48.dp)
            .testTag("tooltip_btn_${topic.id}")
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
            contentDescription = "Learn about ${topic.title}",
            tint = c.labelSecondary,
            modifier = Modifier.size(18.dp)
        )
    }

    if (show) {
        AlertDialog(
            onDismissRequest = { show = false },
            containerColor = c.surfaceElevated,
            title = {
                Text(
                    text = topic.title,
                    style = StudioType.headline,
                    color = c.label
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = topic.body,
                        style = StudioType.body,
                        color = c.label
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.accent.copy(alpha = 0.12f))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "Studio tip: ${topic.tip}",
                            style = StudioType.caption,
                            color = c.accent
                        )
                    }
                }
            },
            confirmButton = {
                TextAction(text = "Got it", onClick = { show = false })
            }
        )
    }
}

/**
 * Interactive Fade-In, Fade-Out & Gain Envelope card with curve visualization and tap-to-add keyframes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GainEnvelopeEditorCard(
    durationMs: Long,
    waveform: List<Float>,
    envelope: GainEnvelopeConfig,
    onEnvelopeChange: (GainEnvelopeConfig) -> Unit,
    onResetEnvelope: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val maxFadeMs = (durationMs / 2L).coerceIn(500L, 12_000L)

    GroupedCard(modifier = modifier.testTag("gain_envelope_editor_card")) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "FADE & GAIN ENVELOPE",
                        style = StudioType.sectionLabel,
                        color = c.labelSecondary
                    )
                    Text(
                        text = "Tap waveform below to place volume keyframes",
                        style = StudioType.caption,
                        color = c.labelTertiary
                    )
                }
                if (envelope.hasActiveEnvelope) {
                    TextAction(
                        text = "Reset",
                        onClick = onResetEnvelope
                    )
                }
            }

            // Envelope preview canvas overlaid on waveform silhouette
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.surfaceHighlight)
                    .border(0.75.dp, c.glassStroke, RoundedCornerShape(14.dp))
                    .pointerInput(envelope) {
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            val yNorm = 1f - (offset.y / size.height.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            val db = (-18f + yNorm * 28f).coerceIn(GainKeyframe.MIN_GAIN_DB, GainKeyframe.MAX_GAIN_DB)
                            val existingNear = envelope.keyframes.indexOfFirst {
                                kotlin.math.abs(it.normalizedTime - frac) < 0.06f
                            }
                            val updated = if (existingNear >= 0) {
                                envelope.keyframes.toMutableList().apply {
                                    removeAt(existingNear)
                                }
                            } else {
                                (envelope.keyframes + GainKeyframe(frac, db)).sortedBy { it.normalizedTime }.take(8)
                            }
                            onEnvelopeChange(envelope.copy(keyframes = updated))
                        }
                    }
                    .testTag("gain_envelope_canvas")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val centerY = h * 0.52f

                    // Background waveform bars
                    val bars = waveform.ifEmpty { List(48) { 0.42f } }
                    val slotW = w / bars.size
                    val barW = (slotW * 0.56f).coerceAtLeast(2f)
                    bars.forEachIndexed { idx, amp ->
                        val frac = idx.toFloat() / bars.size.coerceAtLeast(1)
                        val g = GainEnvelopeMath.linearGainAt((frac * durationMs).toLong(), durationMs, envelope)
                        val bh = (amp.coerceIn(0.08f, 1f) * g.coerceIn(0.05f, 1.8f) * h * 0.72f).coerceIn(3f, h * 0.92f)
                        drawLine(
                            color = c.labelSecondary.copy(alpha = 0.28f),
                            start = Offset(idx * slotW + slotW / 2f, centerY - bh / 2f),
                            end = Offset(idx * slotW + slotW / 2f, centerY + bh / 2f),
                            strokeWidth = barW,
                            cap = StrokeCap.Round
                        )
                    }

                    // Smooth 0 dB reference line
                    val zeroDbY = h * (1f - (18f / 28f))
                    drawLine(
                        color = c.separator,
                        start = Offset(0f, zeroDbY),
                        end = Offset(w, zeroDbY),
                        strokeWidth = 1f
                    )

                    // Gain envelope stroke path
                    val samples = 64
                    val curvePath = Path()
                    val fillPath = Path()
                    for (i in 0..samples) {
                        val frac = i.toFloat() / samples
                        val lin = GainEnvelopeMath.linearGainAt((frac * durationMs).toLong(), durationMs, envelope)
                        val y = (h - (lin / 1.8f).coerceIn(0f, 1f) * (h * 0.88f) - 4f).coerceIn(4f, h - 4f)
                        val x = frac * w
                        if (i == 0) {
                            curvePath.moveTo(x, y)
                            fillPath.moveTo(x, h)
                            fillPath.lineTo(x, y)
                        } else {
                            curvePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(w, h)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(listOf(c.accent.copy(alpha = 0.24f), Color.Transparent))
                    )
                    drawPath(
                        path = curvePath,
                        color = c.accent,
                        style = Stroke(width = 3f, cap = StrokeCap.Round)
                    )

                    // Keyframe dots
                    envelope.keyframes.forEach { kf ->
                        val lin = GainEnvelopeMath.linearGainAt((kf.normalizedTime * durationMs).toLong(), durationMs, envelope)
                        val x = kf.normalizedTime * w
                        val y = (h - (lin / 1.8f).coerceIn(0f, 1f) * (h * 0.88f) - 4f).coerceIn(6f, h - 6f)
                        drawCircle(color = c.surface, radius = 8f, center = Offset(x, y))
                        drawCircle(color = c.accent, radius = 5.5f, center = Offset(x, y))
                    }
                }
            }

            // Fade In slider
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Fade In", style = StudioType.footnote, color = c.label, fontWeight = FontWeight.Medium)
                    Text(
                        "${"%.1f".format(envelope.fadeInMs / 1000f)}s",
                        style = StudioType.mono,
                        fontSize = 12.sp,
                        color = c.accent
                    )
                }
                Slider(
                    value = envelope.fadeInMs.toFloat().coerceIn(0f, maxFadeMs.toFloat()),
                    onValueChange = { onEnvelopeChange(envelope.copy(fadeInMs = it.toLong())) },
                    valueRange = 0f..maxFadeMs.toFloat(),
                    colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
                )
            }

            // Fade Out slider
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Fade Out", style = StudioType.footnote, color = c.label, fontWeight = FontWeight.Medium)
                    Text(
                        "${"%.1f".format(envelope.fadeOutMs / 1000f)}s",
                        style = StudioType.mono,
                        fontSize = 12.sp,
                        color = c.accent
                    )
                }
                Slider(
                    value = envelope.fadeOutMs.toFloat().coerceIn(0f, maxFadeMs.toFloat()),
                    onValueChange = { onEnvelopeChange(envelope.copy(fadeOutMs = it.toLong())) },
                    valueRange = 0f..maxFadeMs.toFloat(),
                    colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
                )
            }

            // Curve shape selector chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FadeCurveType.entries.forEach { curve ->
                    StudioFilterChip(
                        label = curve.label,
                        selected = envelope.fadeInCurve == curve,
                        onClick = {
                            onEnvelopeChange(envelope.copy(fadeInCurve = curve, fadeOutCurve = curve))
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            if (envelope.keyframes.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    envelope.keyframes.sortedBy { it.normalizedTime }.forEachIndexed { idx, kf ->
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.surfaceHighlight)
                                .clickable {
                                    onEnvelopeChange(
                                        envelope.copy(keyframes = envelope.keyframes.filterNot { it == kf })
                                    )
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "K${idx + 1} ${if (kf.clampedDb >= 0) "+" else ""}${kf.clampedDb.roundToInt()}dB",
                                style = StudioType.mono,
                                fontSize = 11.sp,
                                color = c.label
                            )
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Remove keyframe ${idx + 1}",
                                tint = c.labelSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
