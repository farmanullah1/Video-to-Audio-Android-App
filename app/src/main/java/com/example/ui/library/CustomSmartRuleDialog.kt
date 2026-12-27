package com.example.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.CustomSmartRule
import com.example.ui.components.StudioFilterChip
import com.example.ui.components.StudioSwitch
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomSmartRuleDialog(
    onSave: (CustomSmartRule) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    var name by remember { mutableStateOf("") }
    var keyword by remember { mutableStateOf("") }
    var formatFilter by remember { mutableStateOf("") }
    var minDurationSec by remember { mutableIntStateOf(0) }
    var favoritesOnly by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceElevated,
        shape = Studio.cardShape,
        title = { Text("New Smart Rule", style = StudioType.title, color = c.label) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 32) name = it },
                    label = { Text("Rule Name") },
                    placeholder = { Text("e.g. Long Interviews") },
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("smart_rule_name_input")
                )
                OutlinedTextField(
                    value = keyword,
                    onValueChange = { if (it.length <= 32) keyword = it },
                    label = { Text("Keyword / Tag (optional)") },
                    placeholder = { Text("e.g. interview, demo") },
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("smart_rule_keyword_input")
                )
                Text("FORMAT", style = StudioType.sectionLabel, color = c.labelSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("" to "Any", "m4a" to "M4A", "mp3" to "MP3", "wav" to "WAV", "flac" to "FLAC").forEach { (fmt, label) ->
                        StudioFilterChip(
                            label = label,
                            selected = formatFilter == fmt,
                            onClick = { formatFilter = fmt },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                Text("MINIMUM LENGTH", style = StudioType.sectionLabel, color = c.labelSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Any", 60 to "1m+", 300 to "5m+", 600 to "10m+", 1800 to "30m+").forEach { (sec, label) ->
                        StudioFilterChip(
                            label = label,
                            selected = minDurationSec == sec,
                            onClick = { minDurationSec = sec },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Favorites only", style = StudioType.subhead, color = c.label)
                    StudioSwitch(checked = favoritesOnly, onCheckedChange = { favoritesOnly = it })
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(
                        CustomSmartRule(
                            name = name.trim(),
                            formatFilter = formatFilter,
                            minDurationSec = minDurationSec,
                            keyword = keyword.trim(),
                            favoritesOnly = favoritesOnly
                        )
                    )
                    onDismiss()
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("smart_rule_save_btn")
            ) {
                Text("Create Rule", color = if (name.isNotBlank()) c.accent else c.labelTertiary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel", color = c.labelSecondary)
            }
        }
    )
}
