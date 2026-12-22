package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.rememberStudioHaptics

data class SavedTemplateChip(
    val id: String,
    val label: String
)

/**
 * Reusable strip for saving, applying, and deleting user-named templates/presets on-device.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SavedTemplateStrip(
    sectionTitle: String,
    saveButtonLabel: String,
    dialogTitle: String,
    dialogHint: String,
    emptyHint: String,
    items: List<SavedTemplateChip>,
    enabled: Boolean = true,
    testTagPrefix: String = "template",
    onSave: (String) -> Unit,
    onApply: (String) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val haptics = rememberStudioHaptics()
    var showSaveDialog by remember { mutableStateOf(false) }
    var draftName by remember { mutableStateOf("") }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = sectionTitle,
                style = StudioType.sectionLabel,
                color = c.labelSecondary
            )
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(Studio.pill)
                    .background(c.accentSoft)
                    .border(0.75.dp, c.accent.copy(alpha = 0.35f), Studio.pill)
                    .clickable(enabled = enabled) {
                        draftName = ""
                        showSaveDialog = true
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("${testTagPrefix}_save_current"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    tint = c.accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = saveButtonLabel,
                    style = StudioType.caption,
                    fontWeight = FontWeight.SemiBold,
                    color = c.accent,
                    maxLines = 1
                )
            }
        }

        if (items.isEmpty()) {
            Text(
                text = emptyHint,
                style = StudioType.caption,
                color = c.labelTertiary
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items.forEach { item ->
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(c.surfaceElevated)
                            .border(0.75.dp, c.separator, Studio.pill)
                            .clickable(enabled = enabled) {
                                haptics.tick()
                                onApply(item.id)
                            }
                            .padding(start = 12.dp, end = 2.dp)
                            .testTag("${testTagPrefix}_apply_${item.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.label,
                            style = StudioType.caption,
                            fontWeight = FontWeight.Medium,
                            color = c.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = {
                                haptics.tick()
                                onDelete(item.id)
                            },
                            enabled = enabled,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("${testTagPrefix}_delete_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Delete ${item.label}",
                                tint = c.labelTertiary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = c.surfaceElevated,
            shape = Studio.cardShape,
            title = { Text(dialogTitle, style = StudioType.title, color = c.label) },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it.take(40) },
                    label = { Text(dialogHint) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("${testTagPrefix}_name_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = draftName.trim()
                        if (trimmed.isNotEmpty()) {
                            haptics.confirm()
                            onSave(trimmed)
                            showSaveDialog = false
                        }
                    },
                    enabled = draftName.isNotBlank(),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("${testTagPrefix}_confirm_save")
                ) {
                    Text("Save", color = if (draftName.isNotBlank()) c.accent else c.labelTertiary)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSaveDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = c.labelSecondary)
                }
            }
        )
    }
}
