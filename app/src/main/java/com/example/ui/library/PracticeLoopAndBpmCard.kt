package com.example.ui.library

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AudioRepository
import com.example.domain.BpmStability
import com.example.domain.PhraseLoopStateMachine
import com.example.domain.SavedPhraseLoop
import com.example.domain.TapBpmEstimator
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.SecondaryButton
import com.example.ui.components.StudioSwitch
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.rememberStudioHaptics
import kotlinx.coroutines.delay
import java.util.Locale
import java.util.UUID

/**
 * Practice Loop Library with Shadowing Mode (auto-pause + tempo ramp) and Tap BPM Trainer.
 */
@Composable
internal fun PracticeLoopAndBpmCard(
    recordId: Long,
    durationMs: Long,
    currentPositionMs: Long,
    isPlaying: Boolean,
    abLoopStartMs: Long?,
    abLoopEndMs: Long?,
    savedLoops: List<SavedPhraseLoop>,
    onSaveLoop: (SavedPhraseLoop) -> Unit,
    onDeleteLoop: (String) -> Unit,
    onApplyLoop: (startMs: Long, endMs: Long, speed: Float) -> Unit,
    onClearLoop: () -> Unit,
    onPausePlayback: () -> Unit,
    onResumePlayback: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val haptics = rememberStudioHaptics()
    val reduceMotion = LocalReduceMotion.current

    var shadowPauseSec by remember(recordId) { mutableFloatStateOf(1.5f) }
    var rampTempo by remember(recordId) { mutableStateOf(false) }
    var activeLoopId by remember(recordId) { mutableStateOf<String?>(null) }
    var cycleCount by remember(recordId) { mutableIntStateOf(0) }
    var isShadowPausing by remember(recordId) { mutableStateOf(false) }

    var tapTimes by remember(recordId) { mutableStateOf<List<Long>>(emptyList()) }
    val tapSnap = remember(tapTimes) { TapBpmEstimator.analyze(tapTimes) }
    var pulseLit by remember { mutableStateOf(false) }
    val pulseScale by animateFloatAsState(
        targetValue = if (pulseLit && !reduceMotion) 1.24f else 1f,
        animationSpec = tween(durationMillis = if (pulseLit) 70 else 160),
        label = "bpm_pulse"
    )

    // Visual metronome pulse when a BPM has been tapped
    LaunchedEffect(tapSnap.beatIntervalMs, isPlaying) {
        val interval = tapSnap.beatIntervalMs ?: return@LaunchedEffect
        if (!isPlaying) return@LaunchedEffect
        while (true) {
            pulseLit = true
            delay(90L)
            pulseLit = false
            delay((interval - 90L).coerceAtLeast(110L))
        }
    }

    val activeLoop = remember(activeLoopId, savedLoops) {
        savedLoops.firstOrNull { it.id == activeLoopId }
    }

    // Shadowing Mode watcher: pauses briefly at loop end then ramps speed & restarts
    LaunchedEffect(activeLoop, currentPositionMs, isPlaying, isShadowPausing) {
        val loop = activeLoop ?: return@LaunchedEffect
        if (!isPlaying || isShadowPausing) return@LaunchedEffect
        if (PhraseLoopStateMachine.shouldTriggerLoopEnd(currentPositionMs, loop)) {
            val pauseMs = PhraseLoopStateMachine.shadowPauseDurationMs(loop)
            val nextCycles = cycleCount + 1
            val nextSpeed = PhraseLoopStateMachine.speedForCycle(loop, nextCycles)
            cycleCount = nextCycles
            if (pauseMs > 0L) {
                isShadowPausing = true
                onPausePlayback()
                delay(pauseMs)
                isShadowPausing = false
                onApplyLoop(loop.safeStartMs, loop.safeEndMs, nextSpeed)
                onResumePlayback()
            } else {
                onApplyLoop(loop.safeStartMs, loop.safeEndMs, nextSpeed)
            }
        }
    }

    GroupedCard(modifier = modifier.testTag("practice_loop_bpm_card")) {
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Loop,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "PRACTICE LOOPS & TEMPO",
                        style = StudioType.sectionLabel,
                        color = c.labelSecondary
                    )
                }
                if (activeLoop != null) {
                    Box(
                        modifier = Modifier
                            .clip(Studio.pill)
                            .background(c.accentSoft)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .testTag("practice_cycle_badge")
                    ) {
                        Text(
                            text = if (isShadowPausing) "Shadow pause…" else "Rep #$cycleCount",
                            style = StudioType.mono,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.accent
                        )
                    }
                }
            }

            // Capture current A-B region or sensible 8s passage
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SecondaryButton(
                    text = "Save A–B Loop",
                    icon = Icons.Default.Add,
                    onClick = {
                        haptics.confirm()
                        val start = abLoopStartMs ?: currentPositionMs.coerceIn(0L, (durationMs - 2_000L).coerceAtLeast(0L))
                        val end = abLoopEndMs ?: (start + 8_000L).coerceAtMost(durationMs.coerceAtLeast(start + 1_000L))
                        val loop = SavedPhraseLoop(
                            id = "lp_${UUID.randomUUID().toString().take(8)}",
                            recordId = recordId,
                            label = "Loop ${savedLoops.size + 1}",
                            startMs = start,
                            endMs = end,
                            shadowPauseSec = shadowPauseSec,
                            rampTempo = rampTempo,
                            startSpeed = 0.75f,
                            targetSpeed = 1.0f
                        )
                        onSaveLoop(loop)
                    },
                    modifier = Modifier.weight(1f).testTag("practice_save_loop_btn")
                )
                if (activeLoop != null) {
                    SecondaryButton(
                        text = "Stop",
                        icon = Icons.Default.Stop,
                        onClick = {
                            haptics.tick()
                            activeLoopId = null
                            isShadowPausing = false
                            cycleCount = 0
                            onClearLoop()
                        },
                        modifier = Modifier.testTag("practice_stop_loop_btn")
                    )
                }
            }

            // Shadowing gap & tempo ramp controls
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Shadowing Pause Gap",
                        style = StudioType.caption,
                        color = c.labelSecondary
                    )
                    Text(
                        text = if (shadowPauseSec < 0.1f) "Off" else String.format(Locale.US, "%.1fs", shadowPauseSec),
                        style = StudioType.mono,
                        color = c.accent
                    )
                }
                Slider(
                    value = shadowPauseSec,
                    onValueChange = { shadowPauseSec = (it * 2f).toInt() / 2f },
                    valueRange = 0f..5f,
                    colors = SliderDefaults.colors(
                        thumbColor = c.accent,
                        activeTrackColor = c.accent,
                        inactiveTrackColor = c.separator
                    ),
                    modifier = Modifier.testTag("practice_shadow_pause_slider")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Tempo Ramp Trainer", style = StudioType.body, color = c.label)
                        Text(
                            "Gradually steps 0.75× up to 1.0× across 4 reps",
                            style = StudioType.caption,
                            color = c.labelSecondary
                        )
                    }
                    StudioSwitch(
                        checked = rampTempo,
                        onCheckedChange = {
                            haptics.tick()
                            rampTempo = it
                        },
                        modifier = Modifier.testTag("practice_ramp_tempo_switch")
                    )
                }
            }

            if (savedLoops.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    savedLoops.forEach { loop ->
                        val isActive = loop.id == activeLoopId
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isActive) c.accentSoft else c.surfaceHighlight.copy(alpha = 0.7f))
                                .border(0.75.dp, if (isActive) c.accent else c.glassStroke, RoundedCornerShape(14.dp))
                                .clickable(role = Role.Button) {
                                    haptics.confirm()
                                    activeLoopId = loop.id
                                    cycleCount = 0
                                    val startSpd = PhraseLoopStateMachine.speedForCycle(loop, 0)
                                    onApplyLoop(loop.safeStartMs, loop.safeEndMs, startSpd)
                                }
                                .padding(start = 10.dp, end = 2.dp)
                                .testTag("practice_loop_chip_${loop.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = if (isActive) c.accent else c.labelSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Column {
                                Text(
                                    text = loop.label,
                                    style = StudioType.caption,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isActive) c.accent else c.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${AudioRepository.formatDuration(loop.safeStartMs)}–${AudioRepository.formatDuration(loop.safeEndMs)}",
                                    style = StudioType.mono,
                                    fontSize = 10.sp,
                                    color = c.labelSecondary
                                )
                            }
                            IconButton(
                                onClick = {
                                    haptics.tick()
                                    if (activeLoopId == loop.id) {
                                        activeLoopId = null
                                        isShadowPausing = false
                                    }
                                    onDeleteLoop(loop.id)
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Delete loop",
                                    tint = c.labelTertiary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            Hairline()

            // Tap BPM Pad & Visual Beat Pulse
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .background(
                            when {
                                pulseLit -> c.accent
                                tapSnap.bpm != null -> c.accent.copy(alpha = 0.35f)
                                else -> c.separator
                            }
                        )
                        .testTag("practice_bpm_pulse_dot")
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tapSnap.bpm?.let { "$it BPM" } ?: "Tap BPM Trainer",
                        style = StudioType.subhead,
                        fontWeight = FontWeight.Bold,
                        color = c.label,
                        modifier = Modifier.testTag("practice_bpm_readout")
                    )
                    Text(
                        text = when (tapSnap.stability) {
                            BpmStability.WAITING -> "Tap along 3–4 beats to lock tempo"
                            else -> "${tapSnap.stability.label} · ${tapSnap.tapCount} taps"
                        },
                        style = StudioType.caption,
                        color = if (tapSnap.stability == BpmStability.TIGHT) c.success else c.labelSecondary
                    )
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .background(c.accentSoft)
                        .border(0.85.dp, c.accent, Studio.pill)
                        .clickable(role = Role.Button) {
                            haptics.tick()
                            val now = System.currentTimeMillis()
                            tapTimes = TapBpmEstimator.registerTap(tapTimes, now)
                        }
                        .padding(horizontal = 18.dp)
                        .testTag("practice_tap_bpm_pad"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "TAP",
                        style = StudioType.mono,
                        fontWeight = FontWeight.Bold,
                        color = c.accent
                    )
                }
            }
        }
    }
}
