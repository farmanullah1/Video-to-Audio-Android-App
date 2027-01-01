package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.ui.components.AlbumCoverArt
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.rememberStudioHaptics

@Composable
internal fun LibraryPinnedFavoritesStrip(
    favorites: List<AudioEntity>,
    currentlyPlayingId: Long?,
    isPlaying: Boolean,
    onSelectRecord: (AudioEntity) -> Unit,
    onTogglePlay: (AudioEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    if (favorites.isEmpty()) return
    val c = Studio.colors
    val haptics = rememberStudioHaptics()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 8.dp)
            .testTag("library_pinned_favorites_strip"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Favorite,
                contentDescription = null,
                tint = c.accent,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = Studio.formatSectionLabel("PINNED FAVORITES"),
                style = StudioType.sectionLabel,
                color = c.labelSecondary
            )
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(end = 4.dp)
        ) {
            items(favorites, key = { it.id }) { record ->
                val isThisCurrent = record.id == currentlyPlayingId
                val isThisPlaying = isThisCurrent && isPlaying
                Row(
                    modifier = Modifier
                        .width(196.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (isThisCurrent) c.accentSoft
                            else c.surfaceHighlight.copy(alpha = if (c.isDark) 0.65f else 0.85f)
                        )
                        .border(
                            0.75.dp,
                            if (isThisCurrent) c.accent.copy(alpha = 0.45f) else c.glassStroke,
                            RoundedCornerShape(16.dp)
                        )
                        .clickable(role = Role.Button) {
                            haptics.tick()
                            onSelectRecord(record)
                        }
                        .padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = 2.dp)
                        .testTag("library_favorite_pin_${record.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AlbumCoverArt(
                        albumArtUri = record.albumArtUri,
                        title = record.title,
                        size = 42.dp,
                        cornerRadius = 10.dp
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = record.title,
                            style = StudioType.caption,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isThisCurrent) c.accent else c.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = record.format.uppercase(),
                            style = StudioType.mono,
                            color = c.labelSecondary,
                            maxLines = 1
                        )
                    }
                    IconButton(
                        onClick = {
                            haptics.tick()
                            onTogglePlay(record)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("library_favorite_play_${record.id}")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(if (isThisPlaying) c.accent else c.surfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isThisPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isThisPlaying) "Pause ${record.title}" else "Play ${record.title}",
                                tint = if (isThisPlaying) Studio.onAccent else c.accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
