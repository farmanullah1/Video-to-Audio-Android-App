package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.PlaylistWithTracks
import com.example.ui.components.GroupedCard
import com.example.ui.components.SecondaryButton
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@Composable
internal fun LibraryPlaylistsContent(
    playlists: List<PlaylistWithTracks>,
    smartBuckets: List<SmartPlaylistBucket>,
    bottomClearance: Dp,
    onCreatePlaylistClick: () -> Unit,
    onSelectPlaylist: (Long) -> Unit,
    onPlayPlaylist: (PlaylistWithTracks) -> Unit,
    onSelectSmartPlaylist: (SmartAutoPlaylist) -> Unit = {},
    onPlaySmartTracks: (List<AudioEntity>, Boolean) -> Unit = { _, _ -> },
    onBatchCleanPodcast: (Set<Long>) -> Unit = {},
    onBatchShareZip: (Set<Long>) -> Unit = {},
    allRecords: List<AudioEntity> = emptyList(),
    customSmartRules: List<com.example.data.CustomSmartRule> = emptyList(),
    onAddCustomSmartRuleClick: () -> Unit = {},
    onDeleteCustomSmartRule: (String) -> Unit = {},
    onExportRss: (title: String, tracks: List<AudioEntity>) -> Unit = { _, _ -> }
) {
    val c = Studio.colors
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = bottomClearance + 20.dp)
    ) {
        if (smartBuckets.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "SMART COLLECTIONS",
                        style = StudioType.sectionLabel,
                        color = c.labelSecondary
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(end = 6.dp)
                    ) {
                        items(smartBuckets, key = { "smart_${it.rule.name}" }) { bucket ->
                            SmartCollectionCard(
                                bucket = bucket,
                                onOpen = { onSelectSmartPlaylist(bucket.rule) },
                                onPlayAll = {
                                    if (bucket.tracks.isNotEmpty()) {
                                        onPlaySmartTracks(bucket.tracks, false)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "CUSTOM SMART RULES (${customSmartRules.size})",
                        style = StudioType.sectionLabel,
                        color = c.labelSecondary
                    )
                    Text(
                        text = "+ Rule",
                        style = StudioType.caption,
                        fontWeight = FontWeight.SemiBold,
                        color = c.accent,
                        modifier = Modifier
                            .clip(Studio.pill)
                            .clickable(onClick = onAddCustomSmartRuleClick)
                            .padding(horizontal = 12.dp, vertical = 14.dp)
                            .testTag("add_custom_smart_rule_btn")
                    )
                }
                if (customSmartRules.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(customSmartRules, key = { "csr_${it.id}" }) { rule ->
                            val matches = allRecords.filter { rule.matches(it) }
                            GroupedCard(
                                modifier = Modifier
                                    .width(210.dp)
                                    .clickable(enabled = matches.isNotEmpty()) {
                                        onPlaySmartTracks(matches, false)
                                    }
                                    .testTag("custom_smart_rule_card_${rule.id}")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = rule.name,
                                            style = StudioType.subhead,
                                            fontWeight = FontWeight.SemiBold,
                                            color = c.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = { onDeleteCustomSmartRule(rule.id) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Delete smart rule ${rule.name}",
                                                tint = c.labelSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        if (matches.isNotEmpty()) {
                                            IconButton(
                                                onClick = { onExportRss(rule.name, matches) },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("smart_rule_rss_${rule.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.RssFeed,
                                                    contentDescription = "Export smart rule ${rule.name} as RSS",
                                                    tint = c.accent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = "${matches.size} match${if (matches.size == 1) "" else "es"}" +
                                            (if (rule.formatFilter.isNotBlank()) " • ${rule.formatFilter}" else "") +
                                            (if (rule.minDurationSec > 0) " • ≥${rule.minDurationSec}s" else ""),
                                        style = StudioType.caption,
                                        color = c.labelSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "MY PLAYLISTS",
                style = StudioType.sectionLabel,
                color = c.labelSecondary
            )
            Spacer(modifier = Modifier.height(6.dp))
            SecondaryButton(
                text = "New Playlist",
                icon = Icons.Default.Add,
                onClick = onCreatePlaylistClick,
                modifier = Modifier.testTag("create_playlist_button")
            )
        }
        if (playlists.isEmpty()) {
            item {
                GroupedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(32.dp)
                        )
                        Text("No Playlists Yet", style = StudioType.headline, color = c.label)
                        Text(
                            text = "Create custom playlists to group lectures, podcasts, or music extracts.",
                            style = StudioType.subhead,
                            color = c.labelSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(playlists, key = { "pl_${it.playlist.id}" }) { plWithTracks ->
                GroupedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectPlaylist(plWithTracks.playlist.id) }
                        .testTag("playlist_card_${plWithTracks.playlist.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(c.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                contentDescription = null,
                                tint = c.accent
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = plWithTracks.playlist.name,
                                style = StudioType.headline,
                                color = c.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${plWithTracks.tracks.size} track${if (plWithTracks.tracks.size == 1) "" else "s"} • ${AudioRepository.formatDuration(plWithTracks.totalDurationMs)}",
                                style = StudioType.caption,
                                color = c.labelSecondary
                            )
                        }
                        if (plWithTracks.tracks.isNotEmpty()) {
                            IconButton(
                                onClick = { onExportRss(plWithTracks.playlist.name, plWithTracks.tracks) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("playlist_rss_${plWithTracks.playlist.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.RssFeed,
                                    contentDescription = "Export playlist ${plWithTracks.playlist.name} as RSS",
                                    tint = c.accent
                                )
                            }
                        }
                        IconButton(
                            onClick = { onPlayPlaylist(plWithTracks) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Play playlist",
                                tint = c.accent
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmartCollectionCard(
    bucket: SmartPlaylistBucket,
    onOpen: () -> Unit,
    onPlayAll: () -> Unit
) {
    val c = Studio.colors
    val icon: ImageVector = when (bucket.rule) {
        SmartAutoPlaylist.AI_TRANSCRIBED -> Icons.Default.AutoAwesome
        SmartAutoPlaylist.VOICE_MEMOS -> Icons.Default.Mic
        SmartAutoPlaylist.FAVORITES -> Icons.Default.Favorite
        SmartAutoPlaylist.PODCAST_MASTERS -> Icons.Default.Podcasts
        SmartAutoPlaylist.HAS_LYRICS -> Icons.Default.Lyrics
        SmartAutoPlaylist.LONG_CLIPS -> Icons.Default.Schedule
    }
    val hasTracks = bucket.tracks.isNotEmpty()

    GroupedCard(
        modifier = Modifier
            .width(196.dp)
            .clickable(enabled = hasTracks, onClick = onOpen)
            .testTag("smart_playlist_card_${bucket.rule.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (hasTracks) c.accentSoft else c.surfaceHighlight),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (hasTracks) c.accent else c.labelTertiary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onPlayAll,
                    enabled = hasTracks,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play ${bucket.rule.title}",
                        tint = if (hasTracks) c.accent else c.labelTertiary
                    )
                }
            }
            Text(
                text = bucket.rule.title,
                style = StudioType.subhead,
                fontWeight = FontWeight.SemiBold,
                color = if (hasTracks) c.label else c.labelSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (hasTracks) {
                    "${bucket.tracks.size} track${if (bucket.tracks.size == 1) "" else "s"} • ${AudioRepository.formatDuration(bucket.totalDurationMs)}"
                } else {
                    "No matching tracks"
                },
                style = StudioType.caption,
                color = c.labelSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun SmartPlaylistHeaderBanner(
    rule: SmartAutoPlaylist,
    tracks: List<AudioEntity>,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    onCleanPodcastFirst: () -> Unit,
    onExportZip: () -> Unit,
    onExportRss: () -> Unit = {},
    onClose: () -> Unit
) {
    val c = Studio.colors
    GroupedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("smart_playlist_active_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = rule.title,
                        style = StudioType.headline,
                        color = c.label
                    )
                    Text(
                        text = "${tracks.size} track${if (tracks.size == 1) "" else "s"} • ${rule.subtitle}",
                        style = StudioType.caption,
                        color = c.labelSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "Back",
                    style = StudioType.subhead,
                    fontWeight = FontWeight.SemiBold,
                    color = c.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onClose)
                        .padding(horizontal = 12.dp, vertical = 14.dp)
                        .testTag("smart_playlist_close_button")
                )
            }

            if (tracks.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SmartActionPill(
                        label = "Play",
                        icon = Icons.Default.PlayArrow,
                        containerColor = c.accent,
                        contentColor = Color.White,
                        onClick = onPlayAll,
                        testTag = "smart_playlist_play_all",
                        modifier = Modifier.weight(1f)
                    )
                    SmartActionPill(
                        label = "Shuffle",
                        icon = Icons.Default.Shuffle,
                        containerColor = c.surfaceElevated,
                        contentColor = c.label,
                        onClick = onShuffleAll,
                        testTag = "smart_playlist_shuffle",
                        modifier = Modifier.weight(1f)
                    )
                    SmartActionPill(
                        label = "ZIP",
                        icon = Icons.Default.FolderZip,
                        containerColor = c.surfaceElevated,
                        contentColor = c.label,
                        onClick = onExportZip,
                        testTag = "smart_playlist_export_zip",
                        modifier = Modifier.weight(0.9f)
                    )
                    SmartActionPill(
                        label = "Clean",
                        icon = Icons.Default.AutoAwesome,
                        containerColor = c.accentSoft,
                        contentColor = c.accent,
                        onClick = onCleanPodcastFirst,
                        testTag = "smart_playlist_clean_podcast",
                        modifier = Modifier.weight(1f)
                    )
                    SmartActionPill(
                        label = "RSS",
                        icon = Icons.Default.RssFeed,
                        containerColor = c.surfaceElevated,
                        contentColor = c.accent,
                        onClick = onExportRss,
                        testTag = "smart_playlist_export_rss",
                        modifier = Modifier.weight(0.9f)
                    )
                }
            }
        }
    }
}

@Composable
private fun SmartActionPill(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(Studio.pill)
            .background(containerColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = StudioType.caption,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1
        )
    }
}
