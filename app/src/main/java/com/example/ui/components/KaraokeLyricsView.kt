package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AudioRepository
import com.example.text.LrcCodec
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@Composable
fun KaraokeLyricsView(
    lyricsText: String,
    currentPositionMs: Long,
    onSeekToTime: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val lines = remember(lyricsText) { LrcCodec.parse(lyricsText) }
    val listState = rememberLazyListState()

    // Determine the active line index based on current playback timestamp
    val activeIndex by remember(lines, currentPositionMs) {
        derivedStateOf {
            if (lines.isEmpty()) -1
            else {
                var found = -1
                for (i in lines.indices) {
                    val start = lines[i].startMs ?: 0L
                    if (start <= currentPositionMs) {
                        found = i
                    } else {
                        break
                    }
                }
                found
            }
        }
    }

    // Auto-scroll so active line stays in view
    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0) {
            val targetScroll = (activeIndex - 2).coerceAtLeast(0)
            listState.animateScrollToItem(targetScroll)
        }
    }

    if (lines.isEmpty()) {
        GroupedCard(modifier = modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = null,
                    tint = c.labelTertiary,
                    modifier = Modifier.size(36.dp)
                )
                Text(
                    text = "No Synchronized Lyrics",
                    style = StudioType.headline,
                    color = c.label
                )
                Text(
                    text = "Add synced LRC tags in the Text & Lyrics tab or use Tap-to-Sync.",
                    style = StudioType.footnote,
                    color = c.labelSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
    } else {
        GroupedCard(modifier = modifier.fillMaxWidth()) {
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
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(c.accent)
                        )
                        Text(
                            text = "KARAOKE SYNCED LYRICS",
                            style = StudioType.caption,
                            color = c.accent,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "Tap line to jump",
                        style = StudioType.footnote,
                        color = c.labelSecondary,
                        maxLines = 1
                    )
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    itemsIndexed(lines) { index, line ->
                        val isActive = index == activeIndex
                        val isPast = index < activeIndex

                        val textColor by animateColorAsState(
                            targetValue = when {
                                isActive -> c.label
                                isPast -> c.labelTertiary
                                else -> c.labelSecondary
                            },
                            label = "textColor"
                        )

                        val scale by animateFloatAsState(
                            targetValue = if (isActive) 1.04f else 1.0f,
                            animationSpec = spring(),
                            label = "scale"
                        )

                        val bgColor by animateColorAsState(
                            targetValue = if (isActive) c.accent.copy(alpha = 0.12f) else Color.Transparent,
                            label = "bgColor"
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .scale(scale)
                                .clip(RoundedCornerShape(12.dp))
                                .background(bgColor)
                                .clickable(enabled = line.startMs != null) {
                                    line.startMs?.let { onSeekToTime(it) }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = line.text,
                                style = if (isActive) StudioType.headline else StudioType.body,
                                color = textColor,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            line.startMs?.let { ms ->
                                Text(
                                    text = AudioRepository.formatDuration(ms),
                                    style = StudioType.mono,
                                    fontSize = 11.sp,
                                    color = if (isActive) c.accent else c.labelTertiary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
