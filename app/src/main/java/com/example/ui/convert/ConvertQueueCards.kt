package com.example.ui.convert

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.data.AudioRepository
import com.example.domain.MediaProbe
import com.example.domain.QueueWaveformMath
import com.example.ui.components.AlbumCoverArt
import com.example.ui.components.GroupedCard
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SwipeableQueueProbeCard(
    probe: MediaProbe,
    settings: ItemCustomSettings?,
    itemError: String?,
    isConverting: Boolean,
    index: Int = 0,
    totalCount: Int = 1,
    isDragging: Boolean = false,
    dragOffsetY: Float = 0f,
    dragModifier: Modifier = Modifier,
    onMoveUp: () -> Unit = {},
    onMoveDown: () -> Unit = {},
    onOpenItemEdit: () -> Unit,
    onRemoveProbe: () -> Unit
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    if (isConverting || isDragging) {
        QueueProbeCard(
            probe = probe,
            settings = settings,
            itemError = itemError,
            isConverting = isConverting,
            index = index,
            totalCount = totalCount,
            isDragging = isDragging,
            dragOffsetY = dragOffsetY,
            dragModifier = dragModifier,
            onMoveUp = onMoveUp,
            onMoveDown = onMoveDown,
            onOpenItemEdit = onOpenItemEdit,
            onRemoveProbe = onRemoveProbe
        )
        return
    }

    val currentOnRemove by rememberUpdatedState(onRemoveProbe)
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { target -> target == SwipeToDismissBoxValue.EndToStart }
    )
    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            currentOnRemove()
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(Studio.cardShape)
                    .background(c.danger.copy(alpha = 0.16f))
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Remove from queue",
                    tint = c.danger
                )
            }
        }
    ) {
        QueueProbeCard(
            probe = probe,
            settings = settings,
            itemError = itemError,
            isConverting = false,
            index = index,
            totalCount = totalCount,
            isDragging = false,
            dragOffsetY = 0f,
            dragModifier = dragModifier,
            onMoveUp = onMoveUp,
            onMoveDown = onMoveDown,
            onOpenItemEdit = onOpenItemEdit,
            onRemoveProbe = onRemoveProbe
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QueueProbeCard(
    probe: MediaProbe,
    settings: ItemCustomSettings?,
    itemError: String?,
    isConverting: Boolean,
    index: Int,
    totalCount: Int,
    isDragging: Boolean,
    dragOffsetY: Float,
    dragModifier: Modifier,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onOpenItemEdit: () -> Unit,
    onRemoveProbe: () -> Unit
) {
    val c = Studio.colors
    val hasError = itemError != null
    val durationMs = probe.durationMs ?: 0L
    val canReorder = !isConverting && totalCount > 1

    val reorderActions = if (canReorder) {
        buildList {
            if (index > 0) {
                add(CustomAccessibilityAction("Move up") { onMoveUp(); true })
            }
            if (index < totalCount - 1) {
                add(CustomAccessibilityAction("Move down") { onMoveDown(); true })
            }
        }
    } else {
        emptyList()
    }

    GroupedCard(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 1f else 0f)
            .graphicsLayer {
                translationY = if (isDragging) dragOffsetY else 0f
                val scale = if (isDragging) 1.02f else 1f
                scaleX = scale
                scaleY = scale
                shadowElevation = if (isDragging) 12f else 0f
            }
            .semantics {
                contentDescription = "${settings?.title ?: probe.displayName}, ${AudioRepository.formatDuration(durationMs)}"
                if (reorderActions.isNotEmpty()) {
                    customActions = reorderActions
                }
            }
            .clickable(enabled = !isConverting && !isDragging) { onOpenItemEdit() }
            .testTag("queue_item_${probe.displayName}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (canReorder) 2.dp else 14.dp,
                    end = 14.dp,
                    top = 14.dp,
                    bottom = 14.dp
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (canReorder) 4.dp else 12.dp)
            ) {
                if (canReorder) {
                    Box(
                        modifier = dragModifier
                            .size(48.dp)
                            .semantics { contentDescription = "Reorder ${settings?.title ?: probe.displayName}" }
                            .testTag("queue_drag_handle_$index"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.DragHandle,
                            contentDescription = null,
                            tint = if (isDragging) c.accent else c.labelTertiary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                val effectiveArtUri = settings?.albumArtUri ?: probe.thumbnailUri
                if (hasError) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.danger.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = c.danger,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                } else if (effectiveArtUri != null) {
                    AlbumCoverArt(
                        albumArtUri = effectiveArtUri,
                        title = settings?.title ?: probe.displayName,
                        size = 44.dp,
                        cornerRadius = 12.dp
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = settings?.title ?: probe.displayName,
                        style = StudioType.headline,
                        color = c.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    FlowRow(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = AudioRepository.formatDuration(durationMs),
                            style = StudioType.mono,
                            color = c.labelSecondary
                        )
                        if (probe.sizeBytes != null) {
                            Text(
                                text = "• ${AudioRepository.formatFileSize(probe.sizeBytes)}",
                                style = StudioType.mono,
                                color = c.labelSecondary
                            )
                        }
                        if (probe.hasSubtitles) {
                            Text(
                                text = "• Subtitles",
                                style = StudioType.caption,
                                color = c.accent
                            )
                        }
                        if (settings?.hasCustomSettings == true) {
                            Text(
                                text = "• Custom",
                                style = StudioType.caption,
                                color = c.accent
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenItemEdit,
                        enabled = !isConverting,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit Item",
                            tint = c.labelSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (!isConverting) {
                        IconButton(
                            onClick = onRemoveProbe,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Remove Item",
                                tint = c.labelTertiary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (itemError != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.danger.copy(alpha = if (c.isDark) 0.14f else 0.08f))
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = itemError,
                        style = StudioType.caption,
                        color = c.danger
                    )
                }
            } else {
                val previewBars = remember(probe.displayName, probe.durationMs) {
                    QueueWaveformMath.derivePreviewBars(probe.displayName, probe.durationMs, count = 32)
                }
                val activeColor = c.accent.copy(alpha = if (c.isDark) 0.58f else 0.48f)
                val mutedColor = c.labelTertiary.copy(alpha = if (c.isDark) 0.34f else 0.28f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                        .testTag("queue_waveform_${probe.displayName}")
                        .drawWithCache {
                            val count = previewBars.size
                            val slotW = size.width / count.coerceAtLeast(1)
                            val barW = (slotW * 0.56f).coerceAtLeast(2f)
                            val rad = CornerRadius(barW / 2f, barW / 2f)
                            onDrawBehind {
                                previewBars.forEachIndexed { idx, amp ->
                                    val h = (amp * size.height).coerceIn(3f, size.height)
                                    val x = idx * slotW + (slotW - barW) / 2f
                                    val y = (size.height - h) / 2f
                                    drawRoundRect(
                                        color = if (idx < count / 3) activeColor else mutedColor,
                                        topLeft = Offset(x, y),
                                        size = Size(barW, h),
                                        cornerRadius = rad
                                    )
                                }
                            }
                        }
                )
            }
        }
    }
}

@Composable
internal fun ConversionActionButtons(
    invalidCount: Int,
    failedCount: Int,
    convertibleCount: Int,
    estimatedOutputBytes: Long,
    isConverting: Boolean,
    onRemoveInvalid: () -> Unit,
    onRetryFailed: () -> Unit,
    onMergeQueue: () -> Unit,
    onStartConversion: () -> Unit
) {
    val c = Studio.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (invalidCount > 0 && !isConverting) {
            SecondaryButton(
                text = "Remove Unconvertible ($invalidCount)",
                icon = Icons.Default.DeleteOutline,
                danger = true,
                onClick = onRemoveInvalid,
                modifier = Modifier.testTag("remove_invalid_button")
            )
        }

        if (failedCount > 0 && !isConverting) {
            SecondaryButton(
                text = "Retry Failed ($failedCount)",
                icon = Icons.Default.Refresh,
                onClick = onRetryFailed,
                modifier = Modifier.testTag("retry_failed_button")
            )
        }

        if (convertibleCount >= 2 && !isConverting) {
            SecondaryButton(
                text = "Merge Queue ($convertibleCount)",
                icon = Icons.AutoMirrored.Filled.CallMerge,
                onClick = onMergeQueue,
                modifier = Modifier.testTag("merge_queue_button")
            )
        }

        if (convertibleCount > 0 && estimatedOutputBytes > 0L && !isConverting) {
            Text(
                text = "Estimated output size: ~${AudioRepository.formatFileSize(estimatedOutputBytes)}",
                style = StudioType.caption,
                color = c.labelSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("queue_estimated_size")
            )
        }

        PrimaryButton(
            text = if (isConverting) {
                "Converting..."
            } else {
                "Convert $convertibleCount Item${if (convertibleCount == 1) "" else "s"}"
            },
            enabled = !isConverting && convertibleCount > 0,
            onClick = onStartConversion,
            modifier = Modifier.testTag("start_convert_button")
        )
    }
}
