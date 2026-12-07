package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AudioRepository
import com.example.domain.OutputFormat
import com.example.dsp.RecorderState
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioRecorderSheet(
    recorderState: RecorderState,
    onStart: () -> Unit,
    onTogglePause: () -> Unit,
    onStopAndSave: (title: String, format: OutputFormat) -> Unit,
    onCancel: () -> Unit
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var memoTitle by remember { mutableStateOf("") }
    var selectedFormat by remember { mutableStateOf(OutputFormat.M4A) }

    LaunchedEffect(Unit) {
        if (!recorderState.isRecording) {
            onStart()
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "rec_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    ModalBottomSheet(
        onDismissRequest = onCancel,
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(c.danger.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (recorderState.isRecording && !recorderState.isPaused) {
                                Icons.Default.FiberManualRecord
                            } else {
                                Icons.Default.Mic
                            },
                            contentDescription = null,
                            tint = c.danger.copy(
                                alpha = if (recorderState.isRecording && !recorderState.isPaused) pulseAlpha else 1f
                            ),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = when {
                                recorderState.isRecording && recorderState.isPaused -> "Recording Paused"
                                recorderState.isRecording -> "Recording Studio Audio"
                                else -> "Voice Memo Recorder"
                            },
                            style = StudioType.title,
                            color = c.label
                        )
                        Text(
                            text = "44.1 kHz Mono • Saved to Voice Memos",
                            style = StudioType.footnote,
                            color = c.labelSecondary
                        )
                    }
                }
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cancel recording",
                        tint = c.labelSecondary
                    )
                }
            }

            // Live Waveform & Timer Card
            GroupedCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = AudioRepository.formatDuration(recorderState.elapsedMs),
                        style = StudioType.largeTitle.copy(fontSize = 36.sp),
                        color = if (recorderState.isRecording && !recorderState.isPaused) c.danger else c.label,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("recorder_elapsed_timer")
                    )

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(68.dp)
                            .testTag("recorder_live_waveform")
                    ) {
                        if (size.width <= 0f || size.height <= 0f) return@Canvas
                        val bars = recorderState.amplitudeBars.ifEmpty { List(32) { 0.08f } }
                        val count = bars.size
                        val barWidth = size.width / (count * 1.7f)
                        val gap = (size.width - (count * barWidth)) / (count - 1).coerceAtLeast(1)
                        val centerY = size.height / 2f

                        for (i in 0 until count) {
                            val amp = bars[i].coerceIn(0.06f, 1.0f)
                            val h = (size.height * amp).coerceAtLeast(4f)
                            val x = i * (barWidth + gap)
                            drawRoundRect(
                                color = if (recorderState.isRecording && !recorderState.isPaused) c.accent else c.labelTertiary,
                                topLeft = Offset(x, centerY - h / 2f),
                                size = Size(barWidth, h),
                                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (recorderState.isRecording) {
                            SecondaryButton(
                                text = if (recorderState.isPaused) "Resume" else "Pause",
                                icon = if (recorderState.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onTogglePause()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("recorder_pause_resume_button")
                            )
                        } else {
                            SecondaryButton(
                                text = "Start Mic",
                                icon = Icons.Default.Mic,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onStart()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("recorder_start_button")
                            )
                        }
                    }
                }
            }

            // Output Naming & Format Card
            GroupedCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "MEMO DETAILS & FORMAT",
                        style = StudioType.sectionLabel,
                        color = c.labelSecondary
                    )
                    OutlinedTextField(
                        value = memoTitle,
                        onValueChange = { memoTitle = it },
                        label = { Text("Recording Title (optional)") },
                        placeholder = { Text("e.g. Song Idea, Meeting Notes") },
                        singleLine = true,
                        colors = studioTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recorder_title_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(
                            OutputFormat.M4A to "M4A (AAC)",
                            OutputFormat.WAV to "WAV (Lossless)"
                        ).forEach { (fmt, label) ->
                            val active = selectedFormat == fmt
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedFormat = fmt
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("recorder_format_${fmt.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = StudioType.caption,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) Color.White else c.label,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SecondaryButton(
                    text = "Discard",
                    danger = true,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCancel()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("recorder_cancel_button")
                )
                Box(modifier = Modifier.weight(1f)) {
                    PrimaryButton(
                        text = "Stop & Save",
                        icon = Icons.Default.Stop,
                        enabled = recorderState.isRecording && recorderState.elapsedMs >= 300L,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onStopAndSave(memoTitle, selectedFormat)
                        },
                        modifier = Modifier.testTag("recorder_stop_save_button")
                    )
                }
            }
        }
    }
}
