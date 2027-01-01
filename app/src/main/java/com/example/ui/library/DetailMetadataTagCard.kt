package com.example.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.ui.components.GroupedCard
import com.example.ui.components.TextAction
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@Composable
internal fun DetailMetadataTagCard(
    record: AudioEntity,
    onUpdateMetadata: (title: String, artist: String, album: String, genre: String, collectionName: String) -> Unit
) {
    val c = Studio.colors
    val fieldColors = studioTextFieldColors()
    var title by remember(record.id, record.title) { mutableStateOf(record.title) }
    var artist by remember(record.id, record.artist) { mutableStateOf(record.artist) }
    var album by remember(record.id, record.album) { mutableStateOf(record.album) }
    var genre by remember(record.id, record.genre) { mutableStateOf(record.genre) }
    var collectionName by remember(record.id, record.collectionName) { mutableStateOf(record.collectionName) }

    GroupedCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = Studio.formatSectionLabel("TAG EDITOR"), style = StudioType.sectionLabel, color = c.labelSecondary)
                TextAction(
                    text = "Save Tags",
                    onClick = { onUpdateMetadata(title, artist, album, genre, collectionName) },
                    modifier = Modifier.testTag("save_tags_button")
                )
            }
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tag_title_input")
            )
            OutlinedTextField(
                value = artist,
                onValueChange = { artist = it },
                label = { Text("Artist") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tag_artist_input")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = album,
                    onValueChange = { album = it },
                    label = { Text("Album") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = genre,
                    onValueChange = { genre = it },
                    label = { Text("Genre") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = collectionName,
                onValueChange = { collectionName = it },
                label = { Text("Collection / Folder") },
                placeholder = { Text("Optional group (e.g. Podcasts)") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("collection_tag_input")
            )
        }
    }
}
