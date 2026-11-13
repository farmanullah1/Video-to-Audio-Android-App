package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.ui.components.GroupedCard
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

enum class LibraryFilter(val label: String) {
    ALL("All Tracks"),
    FAVORITES("Favorites"),
    WITH_TEXT("With Text/Lyrics"),
    DUPLICATES("Duplicates")
}

@Composable
fun LibraryScreen(
    records: List<AudioEntity>,
    currentlyPlayingId: Long?,
    isPlaying: Boolean,
    playbackProgress: Float,
    onSelectRecord: (AudioEntity) -> Unit,
    onTogglePlay: (AudioEntity) -> Unit,
    onToggleFavorite: (AudioEntity, Boolean) -> Unit,
    onShare: (AudioEntity) -> Unit,
    onDelete: (AudioEntity) -> Unit,
    onNavigateToConvert: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(LibraryFilter.ALL) }

    val duplicateIds = remember(records) {
        com.example.data.DuplicateDetector.findDuplicates(records)
            .flatMap { it.duplicates }
            .map { it.id }
            .toSet()
    }

    val filteredRecords = remember(records, searchQuery, selectedFilter, duplicateIds) {
        records.filter { record ->
            val matchesQuery = searchQuery.isBlank() ||
                record.title.contains(searchQuery, ignoreCase = true) ||
                record.artist.contains(searchQuery, ignoreCase = true) ||
                record.outputFileName.contains(searchQuery, ignoreCase = true)

            val matchesFilter = when (selectedFilter) {
                LibraryFilter.ALL -> true
                LibraryFilter.FAVORITES -> record.favorite
                LibraryFilter.WITH_TEXT -> record.transcriptText.isNotBlank() || record.lyricsText.isNotBlank()
                LibraryFilter.DUPLICATES -> record.id in duplicateIds
            }

            matchesQuery && matchesFilter
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Studio.screenPadding)
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        // Title Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(text = "Library", style = StudioType.largeTitle, color = c.label)
                Text(
                    text = "${records.size} audio files on device",
                    style = StudioType.footnote,
                    color = c.labelSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search by title, artist, or file name", style = StudioType.subhead) },
            leadingIcon = {
                Icon(imageVector = Icons.Default.Search, contentDescription = "Search", tint = c.labelSecondary)
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(imageVector = Icons.Default.Clear, contentDescription = "Clear", tint = c.labelSecondary)
                    }
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .clip(Studio.pill)
                .testTag("library_search_input"),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = c.label,
                unfocusedTextColor = c.label,
                focusedContainerColor = c.surface,
                unfocusedContainerColor = c.surface,
                focusedBorderColor = c.accent,
                unfocusedBorderColor = c.separator
            )
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Filter Pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LibraryFilter.values().forEach { filter ->
                val active = filter == selectedFilter
                Box(
                    modifier = Modifier
                        .clip(Studio.pill)
                        .background(if (active) c.accent else c.surface)
                        .border(0.6.dp, if (active) c.accent else c.separator, Studio.pill)
                        .clickable { selectedFilter = filter }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = filter.label,
                        style = StudioType.caption,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) Color.White else c.label
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Records List
        if (filteredRecords.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 96.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Audiotrack,
                        contentDescription = null,
                        tint = c.labelTertiary,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = if (records.isEmpty()) "No converted audio files yet" else "No matching tracks",
                        style = StudioType.headline,
                        color = c.label
                    )
                    Text(
                        text = if (records.isEmpty()) "Convert your first video to start building your library." else "Try a different search query or filter.",
                        style = StudioType.footnote,
                        color = c.labelSecondary,
                        textAlign = TextAlign.Center
                    )
                    if (records.isEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(Studio.pill)
                                .background(c.accent)
                                .clickable { onNavigateToConvert() }
                                .padding(horizontal = 20.dp, vertical = 10.dp)
                        ) {
                            Text(text = "Go to Converter", style = StudioType.headline, color = Color.White)
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 120.dp)
            ) {
                items(filteredRecords, key = { it.id }) { record ->
                    val isThisPlaying = (record.id == currentlyPlayingId) && isPlaying

                    GroupedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectRecord(record) }
                            .testTag("audio_card_${record.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Play / Pause Circle Button
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (isThisPlaying) c.accent else c.surfaceElevated)
                                    .border(0.6.dp, c.separator, CircleShape)
                                    .clickable { onTogglePlay(record) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isThisPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Play Audio",
                                    tint = if (isThisPlaying) Color.White else c.label,
                                    modifier = Modifier.size(24.dp)
                                )
                            }

                            // Information Column
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = record.title,
                                    style = StudioType.body,
                                    color = c.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(c.accent.copy(alpha = 0.12f))
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = record.format.uppercase(),
                                            style = StudioType.caption,
                                            color = c.accent,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp
                                        )
                                    }
                                    Text(
                                        text = AudioRepository.formatDuration(record.durationMs),
                                        style = StudioType.footnote,
                                        color = c.labelSecondary
                                    )
                                    Text(
                                        text = "• ${AudioRepository.formatFileSize(record.fileSizeBytes)}",
                                        style = StudioType.footnote,
                                        color = c.labelSecondary
                                    )
                                }
                            }

                            // Actions Row
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { onToggleFavorite(record, !record.favorite) }) {
                                    Icon(
                                        imageVector = if (record.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = "Favorite",
                                        tint = if (record.favorite) c.danger else c.labelTertiary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(onClick = { onShare(record) }) {
                                    Icon(
                                        imageVector = Icons.Default.Share,
                                        contentDescription = "Share",
                                        tint = c.labelSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(onClick = { onDelete(record) }) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete",
                                        tint = c.labelTertiary,
                                        modifier = Modifier.size(18.dp)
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
