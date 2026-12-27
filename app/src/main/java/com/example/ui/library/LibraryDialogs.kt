package com.example.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.StudioFilterChip
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@Composable
internal fun BatchCollectionTagDialog(
    selectedCount: Int,
    existingCollections: List<String>,
    onConfirm: (collectionName: String, artist: String, album: String, genre: String) -> Unit,
    onDismiss: () -> Unit,
    onConfirmVersionTag: (String) -> Unit = {}
) {
    val c = Studio.colors
    var collectionName by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var album by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }
    var versionTag by remember { mutableStateOf("") }
    val versionPresets = remember { listOf("Draft", "Clean", "Master", "Final", "Alt Mix") }
    val fieldColors = studioTextFieldColors()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceElevated,
        shape = Studio.cardShape,
        title = {
            Text(
                text = "Collection & Tags ($selectedCount tracks)",
                style = StudioType.title,
                color = c.label
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Leave any field blank to keep existing values.",
                    style = StudioType.footnote,
                    color = c.labelSecondary
                )
                OutlinedTextField(
                    value = collectionName,
                    onValueChange = { collectionName = it },
                    label = { Text("Collection / Folder Name") },
                    placeholder = { Text("e.g. Podcasts, Lectures, Demos") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                if (existingCollections.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(existingCollections, key = { it }) { existing ->
                            StudioFilterChip(
                                label = existing,
                                selected = collectionName == existing,
                                onClick = { collectionName = existing }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text("Artist (optional)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                Text(
                    text = "Version Tag (optional)",
                    style = StudioType.caption,
                    color = c.labelSecondary
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(versionPresets, key = { it }) { preset ->
                        StudioFilterChip(
                            label = preset,
                            selected = versionTag == preset,
                            onClick = { versionTag = if (versionTag == preset) "" else preset },
                            modifier = Modifier.testTag("batch_version_chip_${preset.lowercase().replace(" ", "_")}")
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(collectionName, artist, album, genre)
                    if (versionTag.isNotBlank()) onConfirmVersionTag(versionTag)
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("batch_tag_apply_button")
            ) {
                Text("Apply", style = StudioType.headline, color = c.accent)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel", style = StudioType.subhead, color = c.labelSecondary)
            }
        }
    )
}
