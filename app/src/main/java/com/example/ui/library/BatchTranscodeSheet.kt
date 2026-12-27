package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Transform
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.domain.OutputFormat
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SheetDragHandle
import com.example.ui.components.StudioFilterChip
import androidx.compose.material3.OutlinedTextField
import com.example.ui.components.StudioSwitch
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BatchTranscodeSheet(
    targets: List<AudioEntity>,
    isBusy: Boolean,
    onConfirm: (format: OutputFormat, normalizeLufs: Boolean) -> Unit,
    onDismiss: () -> Unit,
    onConfirmWithTemplate: ((format: OutputFormat, normalizeLufs: Boolean, nameTemplate: String) -> Unit)? = null
) {
    val c = Studio.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var format by remember { mutableStateOf(OutputFormat.M4A) }
    var normalizeLufs by remember { mutableStateOf(true) }
    var nameTemplate by remember { mutableStateOf("{title} ({format})") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surface,
        dragHandle = { SheetDragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Studio.screenPadding)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Batch Convert & Normalize", style = StudioType.title, color = c.label)
                    Text(
                        "${targets.size} selected track${if (targets.size == 1) "" else "s"}",
                        style = StudioType.caption,
                        color = c.labelSecondary
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = c.labelSecondary)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surfaceElevated)
                    .border(0.75.dp, c.glassStroke, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("TARGET FORMAT", style = StudioType.sectionLabel, color = c.labelSecondary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(OutputFormat.M4A, OutputFormat.MP3, OutputFormat.WAV, OutputFormat.FLAC).forEach { fmt ->
                        StudioFilterChip(
                            label = fmt.name,
                            selected = format == fmt,
                            onClick = { format = fmt },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("batch_transcode_fmt_${fmt.name.lowercase()}")
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            "Normalize Loudness (-14 LUFS)",
                            style = StudioType.subhead,
                            fontWeight = FontWeight.Medium,
                            color = c.label
                        )
                        Text(
                            "Balances volume across all selected tracks",
                            style = StudioType.caption,
                            color = c.labelSecondary
                        )
                    }
                    StudioSwitch(
                        checked = normalizeLufs,
                        onCheckedChange = { normalizeLufs = it },
                        modifier = Modifier.testTag("batch_transcode_normalize_switch")
                    )
                }

                OutlinedTextField(
                    value = nameTemplate,
                    onValueChange = { nameTemplate = it },
                    label = { Text("Output Name Template") },
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("batch_transcode_template_input")
                )
                targets.firstOrNull()?.let { sample ->
                    val preview = BatchNameTemplate.format(
                        template = nameTemplate,
                        title = sample.title,
                        artist = sample.artist,
                        format = format,
                        normalized = normalizeLufs
                    )
                    Text(
                        text = "Preview: $preview.${format.ext}",
                        style = StudioType.mono,
                        color = c.accent,
                        modifier = Modifier.testTag("batch_transcode_preview_text")
                    )
                }
            }

            PrimaryButton(
                text = if (isBusy) "Processing..." else "Run Batch Export",
                icon = Icons.Default.Transform,
                enabled = !isBusy && targets.isNotEmpty(),
                onClick = {
                    if (onConfirmWithTemplate != null) {
                        onConfirmWithTemplate(format, normalizeLufs, nameTemplate)
                    } else {
                        onConfirm(format, normalizeLufs)
                    }
                },
                modifier = Modifier.testTag("batch_transcode_confirm_btn")
            )
        }
    }
}

object BatchNameTemplate {
    fun format(
        template: String,
        title: String,
        artist: String,
        format: OutputFormat,
        normalized: Boolean
    ): String {
        val raw = template.ifBlank { "{title} ({format})" }
        val fmtTag = if (normalized) "${format.name} -14 LUFS" else format.name
        return raw
            .replace("{title}", title.ifBlank { "Track" })
            .replace("{artist}", artist.ifBlank { "Artist" })
            .replace("{format}", fmtTag)
            .trim()
            .ifBlank { "${title.ifBlank { "Track" }} ($fmtTag)" }
    }
}
