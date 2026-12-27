package com.example.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.GroupedCard
import com.example.ui.components.SecondaryButton
import com.example.ui.components.StudioFilterChip
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

private val VERSION_TAGS = listOf("Draft", "Clean", "Master", "Final", "Alt Mix")

/**
 * Persisted per-track private notes and version tag editor.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AudioNotesCard(
    trackId: Long,
    initialNote: String,
    initialVersionTag: String,
    onSave: (note: String, versionTag: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    var note by remember(trackId, initialNote) { mutableStateOf(initialNote) }
    var versionTag by remember(trackId, initialVersionTag) { mutableStateOf(initialVersionTag) }

    GroupedCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "PRIVATE NOTES & VERSION",
                style = StudioType.sectionLabel,
                color = c.labelSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VERSION_TAGS.forEach { tag ->
                    StudioFilterChip(
                        label = tag,
                        selected = versionTag == tag,
                        onClick = {
                            versionTag = if (versionTag == tag) "" else tag
                            onSave(note.trim(), versionTag)
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("version_tag_${tag.lowercase()}")
                    )
                }
            }
            OutlinedTextField(
                value = note,
                onValueChange = { if (it.length <= 500) note = it },
                label = { Text("Creator Note (stored locally)") },
                placeholder = { Text("e.g. Needs +2 dB vocal boost before publish...") },
                minLines = 2,
                maxLines = 4,
                colors = studioTextFieldColors(),
                modifier = Modifier.fillMaxWidth().testTag("track_note_input")
            )
            SecondaryButton(
                text = "Save Note",
                icon = Icons.Default.Check,
                onClick = { onSave(note.trim(), versionTag) },
                modifier = Modifier.testTag("save_track_note_btn")
            )
        }
    }
}
