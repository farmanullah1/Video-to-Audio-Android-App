package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.AiTrackInsights
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.text.LrcCodec
import com.example.ui.TextImportTarget
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.SecondaryButton
import com.example.ui.components.StudioProgress
import com.example.ui.components.TextAction
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.glass

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailTextAiSection(
    record: AudioEntity,
    isBusy: Boolean,
    currentPositionMs: Long,
    aiBusyTrackId: Long?,
    aiStreamingTranscript: String?,
    aiStatusMessage: String?,
    aiErrorMessage: String?,
    aiInsights: AiTrackInsights?,
    onStartAiTranscription: () -> Unit,
    onGenerateAiSyncedLrc: () -> Unit,
    onAnalyzeAiInsights: () -> Unit,
    onApplyAiInsights: (AiTrackInsights) -> Unit,
    onCancelAiJob: () -> Unit,
    onUpdateTranscript: (String) -> Unit,
    onUpdateLyrics: (String) -> Unit,
    onImportText: (TextImportTarget) -> Unit,
    onExportLyrics: (String) -> Unit,
    onExportTranscript: (String) -> Unit,
    onGenerateSpeechCues: () -> Unit
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    var transcript by remember(record.id, record.transcriptText) { mutableStateOf(record.transcriptText) }
    var lyrics by remember(record.id, record.lyricsText) { mutableStateOf(record.lyricsText) }

    val fieldColors = studioTextFieldColors()
    val isAiRunningForThisTrack = aiBusyTrackId == record.id
    val isAnyAiBusy = aiBusyTrackId != null

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        GroupedCard {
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
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "AI STUDIO INTELLIGENCE",
                            style = StudioType.sectionLabel,
                            color = c.labelSecondary
                        )
                    }
                    if (isAiRunningForThisTrack) {
                        TextAction(
                            text = "Cancel",
                            danger = true,
                            onClick = onCancelAiJob,
                            modifier = Modifier.testTag("cancel_ai_job_button")
                        )
                    }
                }

                if (isAiRunningForThisTrack) {
                    StudioProgress(fraction = null)
                    Text(
                        text = aiStatusMessage ?: "Processing audio with AI...",
                        style = StudioType.footnote,
                        color = c.accent
                    )
                    if (!aiStreamingTranscript.isNullOrBlank()) {
                        val streamScroll = rememberScrollState()
                        LaunchedEffect(aiStreamingTranscript) {
                            streamScroll.animateScrollTo(streamScroll.maxValue)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 60.dp, max = 140.dp)
                                .glass(RoundedCornerShape(12.dp), elevated = true)
                                .verticalScroll(streamScroll)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = aiStreamingTranscript.takeLast(1200),
                                style = StudioType.mono,
                                color = c.label
                            )
                        }
                    }
                }

                if (!aiErrorMessage.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.danger.copy(alpha = 0.1f))
                            .border(0.75.dp, c.danger.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = aiErrorMessage,
                            style = StudioType.footnote,
                            color = c.danger
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DetailToolPillButton(
                        icon = Icons.Default.AutoAwesome,
                        label = "AI Transcribe (.SRT)",
                        enabled = !isBusy && !isAnyAiBusy,
                        onClick = onStartAiTranscription,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_transcribe_srt_button")
                    )
                    DetailToolPillButton(
                        icon = Icons.Default.Sync,
                        label = "AI Sync Lyrics (.LRC)",
                        enabled = !isBusy && !isAnyAiBusy,
                        onClick = onGenerateAiSyncedLrc,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_sync_lrc_button")
                    )
                }

                DetailToolPillButton(
                    icon = Icons.Default.AutoFixHigh,
                    label = "Analyze Summary, Smart Tags & Chapters",
                    enabled = !isBusy && !isAnyAiBusy,
                    onClick = onAnalyzeAiInsights,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_analyze_insights_button")
                )

                val displaySummary = aiInsights?.summary?.takeIf { it.isNotBlank() } ?: record.aiSummary
                val displayTags = aiInsights?.smartTags?.takeIf { it.isNotEmpty() } ?: record.smartTagList
                if (displaySummary.isNotBlank() || displayTags.isNotEmpty()) {
                    Hairline()
                    if (displaySummary.isNotBlank()) {
                        Text(
                            text = displaySummary,
                            style = StudioType.footnote,
                            color = c.label
                        )
                    }
                    if (displayTags.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            displayTags.forEach { tag ->
                                Box(
                                    modifier = Modifier
                                        .clip(Studio.pill)
                                        .background(c.accentSoft)
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "#$tag",
                                        style = StudioType.caption,
                                        color = c.accent,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                    if (aiInsights != null) {
                        SecondaryButton(
                            text = "Apply AI Title, Tags & ${aiInsights.chapters.size} Chapters",
                            icon = Icons.Default.AutoAwesome,
                            onClick = { onApplyAiInsights(aiInsights) },
                            modifier = Modifier.testTag("apply_ai_insights_button")
                        )
                    }
                }
            }
        }

        GroupedCard {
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
                    Text(text = "TIMED TRANSCRIPT", style = StudioType.sectionLabel, color = c.labelSecondary)
                    TextAction(
                        text = "Save",
                        onClick = { onUpdateTranscript(transcript) },
                        modifier = Modifier.testTag("save_transcript_button")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DetailToolPillButton(
                        icon = Icons.Default.FileUpload,
                        label = "Import .SRT/.TXT",
                        onClick = { onImportText(TextImportTarget.TRANSCRIPT) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_transcript_button")
                    )
                    DetailToolPillButton(
                        icon = Icons.Default.Download,
                        label = "Export .SRT",
                        enabled = transcript.isNotBlank(),
                        onClick = { onExportTranscript(transcript) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_transcript_button")
                    )
                }
                DetailToolPillButton(
                    icon = Icons.Default.GraphicEq,
                    label = if (isBusy) "Detecting Speech Cues..." else "Auto-Generate Speech Cues (.SRT)",
                    enabled = !isBusy,
                    onClick = onGenerateSpeechCues,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("generate_speech_cues_button")
                )
                OutlinedTextField(
                    value = transcript,
                    onValueChange = { transcript = it },
                    placeholder = { Text("Paste SRT or speech transcript lines here.") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .testTag("transcript_input"),
                    colors = fieldColors
                )
            }
        }

        GroupedCard {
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "SYNCED LYRICS (LRC)", style = StudioType.sectionLabel, color = c.labelSecondary)
                        Text(text = "Tap below to stamp current time", style = StudioType.footnote, color = c.labelSecondary)
                    }
                    TextAction(
                        text = "Save",
                        onClick = { onUpdateLyrics(lyrics) },
                        modifier = Modifier.testTag("save_lyrics_button")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DetailToolPillButton(
                        icon = Icons.Default.FileUpload,
                        label = "Import .LRC/.TXT",
                        onClick = { onImportText(TextImportTarget.LYRICS) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_lyrics_button")
                    )
                    DetailToolPillButton(
                        icon = Icons.Default.Download,
                        label = "Export .LRC",
                        enabled = lyrics.isNotBlank(),
                        onClick = { onExportLyrics(lyrics) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_lyrics_button")
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .background(c.accentSoft)
                        .border(0.75.dp, c.accent.copy(alpha = 0.35f), Studio.pill)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val formattedTag = LrcCodec.formatTimestamp(currentPositionMs)
                            val lines = lyrics.lines().toMutableList()
                            val unSyncedIndex = lines.indexOfFirst { !it.trim().startsWith("[") && it.isNotBlank() }
                            if (unSyncedIndex != -1) {
                                lines[unSyncedIndex] = "$formattedTag ${lines[unSyncedIndex].trim()}"
                                lyrics = lines.joinToString("\n")
                            } else {
                                lyrics = if (lyrics.isBlank()) "$formattedTag Lyric line" else "$lyrics\n$formattedTag Lyric line"
                            }
                            onUpdateLyrics(lyrics)
                        }
                        .padding(vertical = 12.dp, horizontal = 16.dp)
                        .testTag("tap_to_sync_lrc_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Sync, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Tap to Sync @ ${AudioRepository.formatDuration(currentPositionMs)}",
                            style = StudioType.headline,
                            color = c.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                OutlinedTextField(
                    value = lyrics,
                    onValueChange = { lyrics = it },
                    placeholder = { Text("[00:12.30] Example synced lyric line\n[00:18.50] Next line...") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .testTag("lyrics_input"),
                    colors = fieldColors
                )
            }
        }
    }
}

@Composable
internal fun DetailToolPillButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .glass(Studio.pill)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) c.accent else c.labelTertiary,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = StudioType.caption,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) c.label else c.labelTertiary,
            maxLines = 2,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}
