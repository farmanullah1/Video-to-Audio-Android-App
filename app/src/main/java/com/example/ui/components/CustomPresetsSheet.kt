package com.example.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.CustomStudioPreset
import com.example.domain.PresetBundleCodec
import com.example.ui.theme.LocalReduceTransparency
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomPresetsSheet(
    presets: List<CustomStudioPreset>,
    onSaveCurrentPreset: (name: String) -> Unit,
    onApplyPreset: (CustomStudioPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    onImportPresets: (List<CustomStudioPreset>) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    val context = LocalContext.current
    var newPresetName by remember { mutableStateOf("") }
    var pendingImportResult by remember { mutableStateOf<PresetBundleCodec.DecodeResult?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val payload = PresetBundleCodec.encodePresets(presets)
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            }.onSuccess {
                Toast.makeText(context, "Exported ${presets.size} preset(s).", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Could not export presets.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val raw = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
            }.getOrDefault("")
            val decoded = PresetBundleCodec.decodePresets(raw)
            if (decoded.error != null) {
                Toast.makeText(context, decoded.error, Toast.LENGTH_LONG).show()
            } else if (decoded.presets.isEmpty()) {
                Toast.makeText(context, "No valid presets found in file.", Toast.LENGTH_SHORT).show()
            } else {
                pendingImportResult = decoded
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (LocalReduceTransparency.current) c.surfaceElevated else c.glassHighlight,
        shape = Studio.sheetShape,
        dragHandle = { SheetDragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Studio.screenPadding)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Custom Presets & Templates", style = StudioType.title, color = c.label)
                    Text("Save, apply, export & import JSON preset bundles", style = StudioType.caption, color = c.labelSecondary)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = c.labelSecondary)
                }
            }

            GroupedCard {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("SAVE CURRENT OPTIONS & EQ", style = StudioType.sectionLabel, color = c.labelSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newPresetName,
                            onValueChange = { newPresetName = it },
                            placeholder = { Text("e.g. Warm Podcast") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("custom_preset_name_input"),
                            colors = studioTextFieldColors()
                        )
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(Studio.pill)
                                .background(if (newPresetName.isNotBlank()) c.accent else c.separator)
                                .clickable(enabled = newPresetName.isNotBlank()) {
                                    onSaveCurrentPreset(newPresetName)
                                    newPresetName = ""
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                                .testTag("save_custom_preset_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Save preset", tint = c.surfaceElevated)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SecondaryButton(
                    text = "Export JSON",
                    icon = Icons.Default.Download,
                    enabled = presets.isNotEmpty(),
                    onClick = { exportLauncher.launch("studio_presets_v1.json") },
                    modifier = Modifier.weight(1f).testTag("export_presets_button")
                )
                SecondaryButton(
                    text = "Import JSON",
                    icon = Icons.Default.FileUpload,
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                    modifier = Modifier.weight(1f).testTag("import_presets_button")
                )
            }

            if (presets.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.surfaceElevated)
                        .border(0.75.dp, c.glassStroke, RoundedCornerShape(14.dp))
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No saved presets yet. Save your current conversion & EQ setup above.",
                        style = StudioType.footnote,
                        color = c.labelSecondary
                    )
                }
            } else {
                GroupedCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("SAVED PRESETS (${presets.size})", style = StudioType.sectionLabel, color = c.labelSecondary)
                        presets.forEachIndexed { idx, preset ->
                            if (idx > 0) Hairline()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onApplyPreset(preset)
                                        onDismiss()
                                    }
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = preset.name,
                                        style = StudioType.body,
                                        fontWeight = FontWeight.Medium,
                                        color = c.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${preset.format.name} · ${preset.bitrateKbps}k · ${if (preset.eqEnabled) "EQ On" else "EQ Off"}${if (preset.normalizeLoudness) " · ${preset.targetLufs.toInt()} LUFS" else ""}",
                                        style = StudioType.caption,
                                        color = c.labelSecondary
                                    )
                                }
                                IconButton(
                                    onClick = { onDeletePreset(preset.id) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete preset", tint = c.danger)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingImportResult?.let { result ->
        AlertDialog(
            onDismissRequest = { pendingImportResult = null },
            containerColor = c.surfaceElevated,
            shape = Studio.cardShape,
            title = { Text("Import ${result.presets.size} Preset(s)?", style = StudioType.title, color = c.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = result.presets.joinToString("\n") { "• ${it.name} (${it.format.name}, ${it.bitrateKbps} kbps)" },
                        style = StudioType.footnote,
                        color = c.label
                    )
                    if (result.warnings.isNotEmpty()) {
                        Text(
                            text = result.warnings.joinToString("\n"),
                            style = StudioType.caption,
                            color = c.warning
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onImportPresets(result.presets)
                        pendingImportResult = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Import", color = c.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportResult = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel", color = c.labelSecondary)
                }
            }
        )
    }
}
