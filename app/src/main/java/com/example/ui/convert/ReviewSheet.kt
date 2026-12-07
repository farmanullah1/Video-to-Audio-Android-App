package com.example.ui.convert

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.AudioRepository
import com.example.domain.ConversionEstimator
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat
import com.example.engine.EngineRouter
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SheetDragHandle
import com.example.ui.theme.LocalReduceTransparency
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewSheet(
    probes: List<MediaProbe>,
    format: OutputFormat,
    bitrateKbps: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    customSettings: Map<String, ItemCustomSettings> = emptyMap(),
    globalOptions: GlobalConversionOptions = GlobalConversionOptions(format = format, bitrateKbps = bitrateKbps)
) {
    val c = Studio.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val convertible = probes.filter { it.isConvertible }
    val skippedCount = probes.size - convertible.size
    val totalDurationMs = ConversionEstimator.effectiveDurationMs(convertible, customSettings)
    val durationFormatted = AudioRepository.formatDuration(totalDurationMs)
    val estimatedSizeBytes = ConversionEstimator.estimateQueueBytes(convertible, customSettings, globalOptions)
    val estimatedFormatted = AudioRepository.formatFileSize(estimatedSizeBytes)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (LocalReduceTransparency.current) c.surfaceElevated else c.glassHighlight,
        shape = Studio.sheetShape,
        dragHandle = { SheetDragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = Studio.screenPadding)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Review & Convert", style = StudioType.title, color = c.label)
                    Text(
                        text = "${convertible.size} ready to convert",
                        style = StudioType.footnote,
                        color = c.labelSecondary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = c.labelSecondary)
                }
            }

            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val isFallback = EngineRouter.isFallbackToM4a(format)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Output Format",
                            style = StudioType.subhead,
                            color = c.labelSecondary,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        )
                        Text(
                            text = if (isFallback) "${format.label} (M4A fallback)" else format.label,
                            style = StudioType.headline,
                            color = c.accent,
                            textAlign = TextAlign.End
                        )
                    }
                    Hairline()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Total Playtime",
                            style = StudioType.subhead,
                            color = c.labelSecondary,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        )
                        Text(
                            text = durationFormatted,
                            style = StudioType.mono,
                            color = c.label,
                            textAlign = TextAlign.End
                        )
                    }
                    Hairline()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Estimated Output Size",
                            style = StudioType.subhead,
                            color = c.labelSecondary,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        )
                        Text(
                            text = "~$estimatedFormatted",
                            style = StudioType.mono,
                            color = c.label,
                            textAlign = TextAlign.End
                        )
                    }
                    Hairline()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Processing Mode",
                            style = StudioType.subhead,
                            color = c.labelSecondary,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        )
                        Text(
                            text = "100% On-Device",
                            style = StudioType.subhead,
                            color = c.label,
                            textAlign = TextAlign.End
                        )
                    }
                }
            }

            if (skippedCount > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(Studio.cardShape)
                        .background(c.warning.copy(alpha = 0.12f))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = c.warning,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "$skippedCount item(s) have no convertible audio track and will be skipped.",
                        style = StudioType.footnote,
                        color = c.label
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Speed,
                    contentDescription = null,
                    tint = c.accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Hardware acceleration enabled. Original media stays untouched.",
                    style = StudioType.footnote,
                    color = c.labelSecondary
                )
            }

            PrimaryButton(
                text = "Convert ${convertible.size} Item${if (convertible.size == 1) "" else "s"}",
                enabled = convertible.isNotEmpty(),
                onClick = {
                    onConfirm()
                    onDismiss()
                }
            )
        }
    }
}
