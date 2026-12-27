package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.ui.RepeatMode
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackQueueSheet(
    queueRecords: List<AudioEntity>,
    currentlyPlayingId: Long?,
    isPlaying: Boolean,
    isShuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onPlayRecord: (AudioEntity) -> Unit,
    onMoveItem: (fromIndex: Int, toIndex: Int) -> Unit,
    onRemoveFromQueue: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (com.example.ui.theme.LocalReduceTransparency.current) c.surfaceElevated else c.glassHighlight,
        shape = Studio.sheetShape,
        dragHandle = { SheetDragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Studio.screenPadding)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Up Next Queue", style = StudioType.title, color = c.label)
                    Text(
                        text = "${queueRecords.size} track${if (queueRecords.size == 1) "" else "s"} in queue",
                        style = StudioType.footnote,
                        color = c.labelSecondary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close Queue", tint = c.labelSecondary)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .background(if (isShuffleEnabled) c.accent else c.surface)
                        .border(0.75.dp, if (isShuffleEnabled) c.accent else c.separator, Studio.pill)
                        .clickable { onToggleShuffle() }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("queue_shuffle_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (isShuffleEnabled) Studio.onAccent else c.label,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isShuffleEnabled) "  Shuffle On" else "  Shuffle Off",
                        style = StudioType.caption,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isShuffleEnabled) Studio.onAccent else c.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val repeatActive = repeatMode != RepeatMode.OFF
                val repeatLabel = when (repeatMode) {
                    RepeatMode.OFF -> "  Repeat Off"
                    RepeatMode.ALL -> "  Repeat All"
                    RepeatMode.ONE -> "  Repeat One"
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .background(if (repeatActive) c.accent else c.surface)
                        .border(0.75.dp, if (repeatActive) c.accent else c.separator, Studio.pill)
                        .clickable { onCycleRepeat() }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("queue_repeat_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        contentDescription = "Repeat Mode",
                        tint = if (repeatActive) Studio.onAccent else c.label,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = repeatLabel,
                        style = StudioType.caption,
                        fontWeight = FontWeight.SemiBold,
                        color = if (repeatActive) Studio.onAccent else c.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (queueRecords.isEmpty()) {
                GroupedCard {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Playback queue is empty. Tap any track in Library to start.",
                            style = StudioType.subhead,
                            color = c.labelSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    itemsIndexed(queueRecords, key = { index, rec -> "${index}_${rec.id}" }) { index, record ->
                        val isCurrent = record.id == currentlyPlayingId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isCurrent) c.accentSoft else c.surface)
                                .border(
                                    width = if (isCurrent) 1.dp else 0.75.dp,
                                    color = if (isCurrent) c.accent else c.separator,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { onPlayRecord(record) }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("queue_track_${record.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AlbumCoverArt(
                                albumArtUri = record.albumArtUri,
                                title = record.title,
                                size = 40.dp,
                                cornerRadius = 10.dp
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isCurrent && isPlaying) {
                                        Icon(
                                            imageVector = Icons.Default.GraphicEq,
                                            contentDescription = "Now Playing",
                                            tint = c.accent,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = record.title,
                                        style = StudioType.subhead,
                                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (isCurrent) c.accent else c.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${record.format.uppercase()} • ${AudioRepository.formatDuration(record.durationMs)}",
                                    style = StudioType.mono,
                                    color = c.labelSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onMoveItem(index, index - 1) },
                                    enabled = index > 0,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowUpward,
                                        contentDescription = "Move Up",
                                        tint = if (index > 0) c.labelSecondary else c.labelTertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onMoveItem(index, index + 1) },
                                    enabled = index < queueRecords.lastIndex,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowDownward,
                                        contentDescription = "Move Down",
                                        tint = if (index < queueRecords.lastIndex) c.labelSecondary else c.labelTertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (queueRecords.size > 1 && !isCurrent) {
                                    IconButton(
                                        onClick = { onRemoveFromQueue(record.id) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Remove from queue",
                                            tint = c.labelTertiary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
