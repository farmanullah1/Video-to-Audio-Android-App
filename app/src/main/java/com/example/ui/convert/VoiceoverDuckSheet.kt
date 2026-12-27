package com.example.ui.convert

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.domain.OutputFormat
import com.example.ui.components.GroupedCard
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SheetDragHandle
import com.example.ui.components.StudioFilterChip
import com.example.ui.components.StudioProgress
import com.example.ui.components.StudioSwitch
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.LocalReduceTransparency
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceoverDuckSheet(
    records: List<AudioEntity>,
    progress: Float?,
    stage: String?,
    onStartMix: (
        voiceRecord: AudioEntity,
        musicBedRecord: AudioEntity,
        outputTitle: String,
        outputFormat: OutputFormat,
        duckDepthDb: Float,
        bedBaseGain: Float,
        threshold: Float,
        loopBed: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isMixing = progress != null

    val defaultVoice = remember(records) {
        records.firstOrNull {
            it.collectionName.equals("Voice Memos", ignoreCase = true) ||
                it.artist.contains("Voice", ignoreCase = true)
        } ?: records.firstOrNull()
    }
    val defaultBed = remember(records, defaultVoice) {
        records.firstOrNull { it.id != defaultVoice?.id } ?: records.firstOrNull()
    }

    var voiceId by remember(records) { mutableStateOf(defaultVoice?.id) }
    var bedId by remember(records) { mutableStateOf(defaultBed?.id) }
    var outputTitle by remember(voiceId) {
        val vName = records.firstOrNull { it.id == voiceId }?.title ?: "Voiceover"
        mutableStateOf("$vName (Ducked Mix)")
    }
    var outputFormat by remember { mutableStateOf(OutputFormat.M4A) }
    var duckDepthDb by remember { mutableFloatStateOf(-14f) }
    var bedBaseGain by remember { mutableFloatStateOf(0.60f) }
    var threshold by remember { mutableFloatStateOf(0.04f) }
    var loopBed by remember { mutableStateOf(true) }

    val voiceRecord = records.firstOrNull { it.id == voiceId }
    val bedRecord = records.firstOrNull { it.id == bedId }

    ModalBottomSheet(
        onDismissRequest = { if (!isMixing) onDismiss() },
        sheetState = sheetState,
        containerColor = if (LocalReduceTransparency.current) c.surfaceElevated else c.glassHighlight,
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
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Voiceover Auto-Ducking", style = StudioType.title, color = c.label)
                    Text(
                        text = "Automatically lowers background music when voiceover plays",
                        style = StudioType.footnote,
                        color = c.labelSecondary
                    )
                }
                IconButton(
                    onClick = { if (!isMixing) onDismiss() },
                    enabled = !isMixing,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close mixer", tint = c.labelSecondary)
                }
            }

            if (records.size < 2) {
                GroupedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Add at least 2 tracks to your Library",
                            style = StudioType.headline,
                            color = c.label
                        )
                        Text(
                            text = "Record a voice memo or extract audio from a video first, then select a voiceover track and a background music track here.",
                            style = StudioType.subhead,
                            color = c.labelSecondary
                        )
                    }
                }
            } else {
                GroupedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Mic, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                            Text(text = "1. VOICEOVER / LEAD TRACK", style = StudioType.sectionLabel, color = c.labelSecondary)
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(records, key = { "v_${it.id}" }) { rec ->
                                StudioFilterChip(
                                    label = "${rec.title.take(18)} (${AudioRepository.formatDuration(rec.durationMs)})",
                                    selected = voiceId == rec.id,
                                    onClick = { if (!isMixing) voiceId = rec.id },
                                    modifier = Modifier.testTag("duck_voice_${rec.id}")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.MusicNote, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                            Text(text = "2. BACKGROUND MUSIC BED", style = StudioType.sectionLabel, color = c.labelSecondary)
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(records, key = { "b_${it.id}" }) { rec ->
                                StudioFilterChip(
                                    label = "${rec.title.take(18)} (${AudioRepository.formatDuration(rec.durationMs)})",
                                    selected = bedId == rec.id,
                                    onClick = { if (!isMixing) bedId = rec.id },
                                    modifier = Modifier.testTag("duck_bed_${rec.id}")
                                )
                            }
                        }
                    }
                }

                GroupedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(text = "SIDECHAIN DUCKING CONTROLS", style = StudioType.sectionLabel, color = c.labelSecondary)

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Music Duck Depth", style = StudioType.subhead, color = c.label)
                            Text("${duckDepthDb.roundToInt()} dB", style = StudioType.mono, color = c.accent)
                        }
                        Slider(
                            value = duckDepthDb,
                            onValueChange = { duckDepthDb = it },
                            valueRange = -24f..-4f,
                            enabled = !isMixing,
                            colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Music Bed Volume", style = StudioType.subhead, color = c.label)
                            Text("${(bedBaseGain * 100).roundToInt()}%", style = StudioType.mono, color = c.accent)
                        }
                        Slider(
                            value = bedBaseGain,
                            onValueChange = { bedBaseGain = it },
                            valueRange = 0.2f..1.0f,
                            enabled = !isMixing,
                            colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Speech Trigger Sensitivity", style = StudioType.subhead, color = c.label)
                            Text(String.format(Locale.US, "%.2f", threshold), style = StudioType.mono, color = c.accent)
                        }
                        Slider(
                            value = threshold,
                            onValueChange = { threshold = it },
                            valueRange = 0.015f..0.12f,
                            enabled = !isMixing,
                            colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !isMixing) { loopBed = !loopBed }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text("Loop Music Bed to Match Voiceover", style = StudioType.subhead, color = c.label)
                                Text(
                                    text = "Repeats music seamlessly if voiceover is longer",
                                    style = StudioType.caption,
                                    color = c.labelSecondary
                                )
                            }
                            StudioSwitch(checked = loopBed, onCheckedChange = { loopBed = it }, enabled = !isMixing)
                        }
                    }
                }

                GroupedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = outputTitle,
                            onValueChange = { outputTitle = it },
                            label = { Text("Output Mix Title") },
                            singleLine = true,
                            enabled = !isMixing,
                            colors = studioTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(OutputFormat.M4A to "M4A (AAC)", OutputFormat.WAV to "WAV (Lossless)").forEach { (fmt, label) ->
                                val active = outputFormat == fmt
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(Studio.pill)
                                        .background(if (active) c.accent else c.surfaceElevated)
                                        .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                        .clickable(enabled = !isMixing) { outputFormat = fmt },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = StudioType.caption,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (active) Studio.onAccent else c.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                if (isMixing) {
                    GroupedCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(text = stage ?: "Mixing tracks...", style = StudioType.subhead, color = c.label)
                            StudioProgress(fraction = progress)
                        }
                    }
                }

                PrimaryButton(
                    text = if (isMixing) "Rendering Ducked Mix..." else "Mix & Save to Library",
                    icon = Icons.Default.GraphicEq,
                    enabled = !isMixing && voiceRecord != null && bedRecord != null && voiceRecord.id != bedRecord.id,
                    onClick = {
                        if (voiceRecord != null && bedRecord != null) {
                            onStartMix(
                                voiceRecord,
                                bedRecord,
                                outputTitle,
                                outputFormat,
                                duckDepthDb,
                                bedBaseGain,
                                threshold,
                                loopBed
                            )
                        }
                    },
                    modifier = Modifier.testTag("confirm_voiceover_duck_button")
                )
            }
        }
    }
}
