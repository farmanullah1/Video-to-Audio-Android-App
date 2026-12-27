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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.export.AudiogramCaptionPosition
import com.example.export.AudiogramCaptionScale
import com.example.export.AudiogramFontStyle
import com.example.export.AudiogramStyleConfig
import com.example.export.AudiogramWatermarkPosition
import com.example.ui.components.Hairline
import com.example.ui.components.StudioSwitch
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AudiogramCaptionsAndBrandControls(
    hasTranscript: Boolean,
    includeCaptions: Boolean,
    selectedCaptionPos: AudiogramCaptionPosition,
    selectedCaptionScale: AudiogramCaptionScale,
    selectedFontStyle: AudiogramFontStyle,
    showWatermark: Boolean,
    watermarkText: String,
    selectedWatermarkPos: AudiogramWatermarkPosition,
    enabled: Boolean,
    onIncludeCaptionsChange: (Boolean) -> Unit,
    onCaptionPosChange: (AudiogramCaptionPosition) -> Unit,
    onCaptionScaleChange: (AudiogramCaptionScale) -> Unit,
    onFontStyleChange: (AudiogramFontStyle) -> Unit,
    onShowWatermarkChange: (Boolean) -> Unit,
    onWatermarkTextChange: (String) -> Unit,
    onWatermarkPosChange: (AudiogramWatermarkPosition) -> Unit
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = enabled && hasTranscript) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onIncludeCaptionsChange(!includeCaptions)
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
                        "Overlays SRT transcript lines with custom size & placement"
                    } else {
                        "Generate or import an SRT transcript first"
                    },
                    style = StudioType.caption,
                    color = c.labelSecondary
                )
            }
            StudioSwitch(
                checked = hasTranscript && includeCaptions,
                enabled = enabled && hasTranscript,
                onCheckedChange = onIncludeCaptionsChange
            )
        }

        if (hasTranscript && includeCaptions) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AudiogramCaptionPosition.entries.forEach { pos ->
                    val active = pos == selectedCaptionPos
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (active) c.accent else c.surfaceElevated)
                            .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                            .clickable(enabled = enabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCaptionPosChange(pos)
                            }
                            .padding(horizontal = 8.dp)
                            .testTag("audiogram_caption_pos_${pos.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = pos.label,
                            style = StudioType.caption,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) Studio.onAccent else c.label,
                            maxLines = 1
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AudiogramCaptionScale.entries.forEach { scale ->
                    val active = scale == selectedCaptionScale
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (active) c.accent else c.surfaceElevated)
                            .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                            .clickable(enabled = enabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCaptionScaleChange(scale)
                            }
                            .padding(horizontal = 8.dp)
                            .testTag("audiogram_caption_scale_${scale.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = scale.label,
                            style = StudioType.caption,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) Studio.onAccent else c.label,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Hairline()

        Text(text = "TYPOGRAPHY", style = StudioType.sectionLabel, color = c.labelSecondary)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AudiogramFontStyle.entries.forEach { font ->
                val active = font == selectedFontStyle
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .background(if (active) c.accent else c.surfaceElevated)
                        .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                        .clickable(enabled = enabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onFontStyleChange(font)
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("audiogram_font_${font.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = font.label,
                        style = StudioType.caption,
                        fontFamily = audiogramFontFamily(font),
                        fontWeight = FontWeight.SemiBold,
                        color = if (active) Studio.onAccent else c.label,
                        maxLines = 1
                    )
                }
            }
        }

        Hairline()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = enabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onShowWatermarkChange(!showWatermark)
                }
                .padding(vertical = 4.dp)
                .testTag("audiogram_watermark_toggle_row"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(text = "Show Watermark", style = StudioType.subhead, color = c.label)
                Text(
                    text = "Brand every frame with your handle or show name",
                    style = StudioType.caption,
                    color = c.labelSecondary
                )
            }
            StudioSwitch(
                checked = showWatermark,
                enabled = enabled,
                onCheckedChange = onShowWatermarkChange
            )
        }

        if (showWatermark) {
            OutlinedTextField(
                value = watermarkText,
                onValueChange = { next ->
                    onWatermarkTextChange(next.take(AudiogramStyleConfig.MAX_WATERMARK_LENGTH))
                },
                enabled = enabled,
                singleLine = true,
                label = { Text("Watermark label") },
                placeholder = { Text("@yourshow") },
                supportingText = {
                    Text("${watermarkText.length}/${AudiogramStyleConfig.MAX_WATERMARK_LENGTH}")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("audiogram_watermark_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AudiogramWatermarkPosition.entries.forEach { pos ->
                    val active = pos == selectedWatermarkPos
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (active) c.accent else c.surfaceElevated)
                            .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                            .clickable(enabled = enabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onWatermarkPosChange(pos)
                            }
                            .padding(horizontal = 8.dp)
                            .testTag("audiogram_watermark_pos_${pos.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = pos.label,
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
}
