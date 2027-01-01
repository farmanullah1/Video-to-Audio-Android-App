package com.example.ui.library

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.unit.sp
import com.example.ai.CoverArtStyle
import com.example.data.AudioEntity
import com.example.data.CoverArtManager
import com.example.data.CoverHistoryEntry
import com.example.ui.components.AlbumCoverArt
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.StudioProgress
import com.example.ui.components.TextAction
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailCoverStudioCard(
    record: AudioEntity,
    isBusy: Boolean,
    aiCoverBusyTrackId: Long?,
    aiCoverErrorMessage: String?,
    coverHistory: List<CoverHistoryEntry>,
    onUpdateCoverArt: (Uri?) -> Unit,
    onSelectCoverHistory: (CoverHistoryEntry) -> Unit,
    onDeleteCoverHistory: (CoverHistoryEntry) -> Unit,
    onGenerateAiCoverArt: (style: CoverArtStyle, customPrompt: String, useProModel: Boolean, remixExisting: Boolean) -> Unit,
    onCancelAiCoverJob: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    val fieldColors = studioTextFieldColors()
    var selectedCoverStyle by remember(record.id) { mutableStateOf(CoverArtStyle.STUDIO_VINYL) }
    var customCoverPrompt by remember(record.id) { mutableStateOf("") }
    var useProCoverModel by remember(record.id) { mutableStateOf(true) }
    var showCropEditor by remember(record.id) { mutableStateOf(false) }
    val cropContext = androidx.compose.ui.platform.LocalContext.current
    val isCoverGenBusyForTrack = aiCoverBusyTrackId == record.id
    val isAnyCoverGenBusy = aiCoverBusyTrackId != null

    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                onUpdateCoverArt(uri)
            }
        }
    )

    GroupedCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = Studio.formatSectionLabel("COVER ARTWORK"), style = StudioType.sectionLabel, color = c.labelSecondary)
                if (!record.albumArtUri.isNullOrBlank()) {
                    TextAction(text = "Reset", onClick = { onUpdateCoverArt(null) })
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AlbumCoverArt(
                    albumArtUri = record.albumArtUri,
                    title = record.title,
                    size = 76.dp,
                    cornerRadius = 16.dp
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (record.albumArtUri.isNullOrBlank()) "Using Studio Default Cover" else "Custom or Video Cover Active",
                        style = StudioType.subhead,
                        color = c.label
                    )
                    SecondaryButton(
                        text = "Choose Cover Photo",
                        icon = Icons.Default.Image,
                        onClick = {
                            try {
                                coverPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            } catch (_: Throwable) {
                                onShowMessage("Unable to open photo picker")
                            }
                        },
                        modifier = Modifier.testTag("choose_cover_photo_button")
                    )
                    SecondaryButton(
                        text = "Crop & Filter",
                        icon = Icons.Default.AutoFixHigh,
                        onClick = { showCropEditor = true },
                        modifier = Modifier.testTag("open_cover_crop_filter_button")
                    )
                }
            }

            Hairline()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "NANO BANANA COVER STUDIO",
                        style = StudioType.sectionLabel,
                        color = c.labelSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .background(c.accentSoft)
                        .border(0.75.dp, c.accent.copy(alpha = 0.3f), Studio.pill)
                        .clickable(enabled = !isAnyCoverGenBusy) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            useProCoverModel = !useProCoverModel
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("ai_cover_model_toggle"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (useProCoverModel) "Pro · Gemini 3" else "Fast · 2.1",
                        style = StudioType.caption,
                        fontWeight = FontWeight.SemiBold,
                        color = c.accent
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CoverArtStyle.entries.forEach { style ->
                    val active = style == selectedCoverStyle
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (active) c.accent else c.surfaceElevated)
                            .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                            .clickable(enabled = !isAnyCoverGenBusy) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedCoverStyle = style
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("ai_cover_style_${style.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = style.label,
                            style = StudioType.caption,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) Studio.onAccent else c.label,
                            maxLines = 1
                        )
                    }
                }
            }

            OutlinedTextField(
                value = customCoverPrompt,
                onValueChange = { customCoverPrompt = it },
                label = { Text("Custom Artwork Direction (Optional)") },
                placeholder = { Text("e.g. Rainy neon Tokyo skyline, golden studio vinyl") },
                singleLine = true,
                enabled = !isAnyCoverGenBusy,
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_cover_prompt_input")
            )

            if (isCoverGenBusyForTrack) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StudioProgress(fraction = null)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (useProCoverModel) {
                                "Creating artwork with Nano Banana Pro (30–60s)..."
                            } else {
                                "Creating artwork with Nano Banana 2.1 (15–45s)..."
                            },
                            style = StudioType.caption,
                            color = c.accent,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        TextAction(
                            text = "Cancel",
                            danger = true,
                            onClick = onCancelAiCoverJob,
                            modifier = Modifier.testTag("cancel_ai_cover_button")
                        )
                    }
                }
            }

            if (!aiCoverErrorMessage.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.danger.copy(alpha = 0.1f))
                        .border(0.75.dp, c.danger.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .padding(10.dp)
                        .testTag("ai_cover_error_banner")
                ) {
                    Text(
                        text = aiCoverErrorMessage,
                        style = StudioType.footnote,
                        color = c.danger
                    )
                }
            }

            PrimaryButton(
                text = if (isCoverGenBusyForTrack) "Generating Artwork..." else "Generate Cover Art",
                icon = Icons.Default.AutoAwesome,
                enabled = !isBusy && !isAnyCoverGenBusy,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onGenerateAiCoverArt(selectedCoverStyle, customCoverPrompt, useProCoverModel, false)
                },
                modifier = Modifier.testTag("generate_ai_cover_button")
            )

            if (!record.albumArtUri.isNullOrBlank()) {
                SecondaryButton(
                    text = "Remix Current Cover with AI",
                    icon = Icons.Default.AutoFixHigh,
                    enabled = !isBusy && !isAnyCoverGenBusy,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onGenerateAiCoverArt(selectedCoverStyle, customCoverPrompt, useProCoverModel, true)
                    },
                    modifier = Modifier.testTag("remix_ai_cover_button")
                )
            }

            if (coverHistory.isNotEmpty()) {
                Hairline()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "COVER HISTORY (${coverHistory.size}/${CoverArtManager.MAX_HISTORY_PER_TRACK})",
                        style = StudioType.sectionLabel,
                        color = c.labelSecondary
                    )
                    Text(
                        text = "Tap to swap",
                        style = StudioType.caption,
                        color = c.labelTertiary
                    )
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cover_history_gallery")
                ) {
                    itemsIndexed(coverHistory, key = { _, entry -> entry.uriString }) { idx, entry ->
                        val isActiveCover = record.albumArtUri == entry.uriString
                        Column(
                            modifier = Modifier
                                .width(76.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(enabled = !isBusy && !isAnyCoverGenBusy && !isActiveCover) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectCoverHistory(entry)
                                }
                                .testTag("cover_history_item_$idx"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(modifier = Modifier.size(72.dp)) {
                                AlbumCoverArt(
                                    albumArtUri = entry.uriString,
                                    title = entry.styleLabel,
                                    size = 72.dp,
                                    cornerRadius = 14.dp,
                                    modifier = if (isActiveCover) {
                                        Modifier.border(2.dp, c.accent, RoundedCornerShape(14.dp))
                                    } else {
                                        Modifier
                                    }
                                )
                                if (isActiveCover) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = 4.dp)
                                            .clip(Studio.pill)
                                            .background(c.accent)
                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = "ACTIVE",
                                            style = StudioType.mono,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Studio.onAccent
                                        )
                                    }
                                } else {
                                    IconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onDeleteCoverHistory(entry)
                                        },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .testTag("cover_history_delete_$idx")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.65f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Remove ${entry.styleLabel} cover from history",
                                                tint = Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Text(
                                text = if (entry.isAiGenerated) "AI · ${entry.styleLabel}" else entry.styleLabel,
                                style = StudioType.caption,
                                color = if (isActiveCover) c.accent else c.labelSecondary,
                                fontWeight = if (isActiveCover) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCropEditor) {
        CoverCropFilterSheet(
            albumArtUri = record.albumArtUri,
            onSaveEditedBitmap = { edited ->
                showCropEditor = false
                runCatching {
                    val outDir = java.io.File(cropContext.cacheDir, "edited_covers").apply { mkdirs() }
                    val outFile = java.io.File(outDir, "cover_${record.id}_${System.currentTimeMillis()}.jpg")
                    java.io.FileOutputStream(outFile).use { fos ->
                        edited.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, fos)
                    }
                    if (!edited.isRecycled) edited.recycle()
                    onUpdateCoverArt(Uri.fromFile(outFile))
                    onShowMessage("Saved cropped & graded cover")
                }.onFailure {
                    onShowMessage("Unable to save edited cover")
                }
            },
            onDismiss = { showCropEditor = false }
        )
    }
}
