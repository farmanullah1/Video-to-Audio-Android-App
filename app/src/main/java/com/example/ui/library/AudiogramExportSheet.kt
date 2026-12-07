package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.export.AudiogramAspect
import com.example.ui.components.AlbumCoverArt
import com.example.ui.components.GroupedCard
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.SheetDragHandle
import com.example.ui.components.StudioProgress
import com.example.ui.components.StudioSwitch
import com.example.ui.theme.LocalReduceTransparency
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudiogramExportSheet(
    record: AudioEntity,
    progress: Float?,
    exportedFile: File?,
    onGenerate: (aspect: AudiogramAspect, includeCaptions: Boolean) -> Unit,
    onSaveToMovies: (File) -> Unit,
    onShareVideo: (File) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isRendering = progress != null

    var selectedAspect by remember { mutableStateOf(AudiogramAspect.SQUARE_1_1) }
    var includeCaptions by remember(record.id) { mutableStateOf(record.transcriptText.isNotBlank()) }

    ModalBottomSheet(
        onDismissRequest = { if (!isRendering) onDismiss() },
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
                    Text(text = "Export Audiogram Video", style = StudioType.title, color = c.label)
                    Text(
                        text = "Hardware H.264 MP4 with artwork & animated waveform",
                        style = StudioType.footnote,
                        color = c.labelSecondary
                    )
                }
                IconButton(
                    onClick = { if (!isRendering) onDismiss() },
                    enabled = !isRendering,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close audiogram sheet", tint = c.labelSecondary)
                }
            }

            GroupedCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AlbumCoverArt(
                        albumArtUri = record.albumArtUri,
                        title = record.title,
                        size = 52.dp,
                        cornerRadius = 12.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = record.title,
                            style = StudioType.headline,
                            color = c.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${AudioRepository.formatDuration(minOf(record.durationMs, 180_000L))} clip • ${record.format.uppercase()}",
                            style = StudioType.caption,
                            color = c.labelSecondary
                        )
                        if (record.durationMs > 180_000L) {
                            Text(
                                text = "Social clips render the first 3 minutes for fast export.",
                                style = StudioType.caption,
                                color = c.accent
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
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(text = "VIDEO ASPECT RATIO", style = StudioType.sectionLabel, color = c.labelSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AudiogramAspect.entries.forEach { aspect ->
                            val active = aspect == selectedAspect
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                    .clickable(enabled = !isRendering) { selectedAspect = aspect }
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = aspect.label,
                                    style = StudioType.caption,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (active) Color.White else c.label,
                                    maxLines = 2,
                                    textAlign = TextAlign.Center,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    val hasTranscript = record.transcriptText.isNotBlank()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !isRendering && hasTranscript) {
                                includeCaptions = !includeCaptions
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Burn-In Timed Captions",
                                style = StudioType.subhead,
                                color = if (hasTranscript) c.label else c.labelTertiary
                            )
                            Text(
                                text = if (hasTranscript) {
                                    "Overlays SRT transcript lines on the video"
                                } else {
                                    "Generate or import an SRT transcript first"
                                },
                                style = StudioType.caption,
                                color = c.labelSecondary
                            )
                        }
                        StudioSwitch(
                            checked = hasTranscript && includeCaptions,
                            enabled = !isRendering && hasTranscript,
                            onCheckedChange = { includeCaptions = it }
                        )
                    }
                }
            }

            if (isRendering) {
                GroupedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Rendering MP4 frames...", style = StudioType.subhead, color = c.label)
                            Text("${((progress ?: 0f) * 100).roundToInt()}%", style = StudioType.mono, color = c.accent)
                        }
                        StudioProgress(fraction = progress)
                    }
                }
            }

            if (exportedFile != null && !isRendering) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SecondaryButton(
                        text = "Save to Movies",
                        icon = Icons.Default.Download,
                        onClick = { onSaveToMovies(exportedFile) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_audiogram_movies_button")
                    )
                    PrimaryButton(
                        text = "Share Video",
                        icon = Icons.Default.Share,
                        onClick = { onShareVideo(exportedFile) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("share_audiogram_video_button")
                    )
                }
            } else {
                PrimaryButton(
                    text = if (isRendering) "Encoding Audiogram MP4..." else "Generate Audiogram Video",
                    icon = Icons.Default.Movie,
                    enabled = !isRendering,
                    onClick = { onGenerate(selectedAspect, includeCaptions) },
                    modifier = Modifier.testTag("generate_audiogram_button")
                )
            }
        }
    }
}
