package com.example.ui.settings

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.StudioCustomizationConfig
import com.example.domain.StudioCustomizationJsonCodec
import com.example.domain.WorkspaceProfile
import com.example.domain.WorkspaceProfilesCatalog
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.SecondaryButton
import com.example.ui.components.StudioConfirmDialog
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.rememberStudioHaptics

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsWorkspaceProfilesCard(
    config: StudioCustomizationConfig,
    customProfiles: List<WorkspaceProfile>,
    onApplyProfile: (WorkspaceProfile) -> Unit,
    onSaveProfile: (name: String, description: String) -> Unit,
    onRenameProfile: (id: String, newName: String) -> Unit,
    onDuplicateProfile: (WorkspaceProfile) -> Unit,
    onDeleteProfile: (id: String) -> Unit,
    onExportPresetJsonFile: () -> Unit,
    onImportPresetJsonFile: () -> Unit,
    onImportPresetJsonText: (String) -> Unit,
    onResetAllCustomizations: () -> Unit,
    onToastMessage: (String) -> Unit
) {
    val c = Studio.colors
    val haptics = rememberStudioHaptics()
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var showSaveDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<WorkspaceProfile?>(null) }
    var showPasteImportDialog by remember { mutableStateOf(false) }
    var showResetAllConfirm by remember { mutableStateOf(false) }

    val builtIns = WorkspaceProfilesCatalog.BUILT_IN

    GroupedCard(modifier = Modifier.testTag("settings_workspace_profiles_card")) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Bookmarks, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Text(Studio.formatSectionLabel("WORKSPACE PROFILES & JSON"), style = Studio.type.sectionLabel, color = c.labelSecondary)
                }
                Text(
                    text = "${customProfiles.size}/${WorkspaceProfilesCatalog.MAX_CUSTOM_PROFILES}",
                    style = StudioType.mono,
                    color = c.labelTertiary
                )
            }

            Text("Starter Profiles", style = StudioType.subhead, color = c.labelSecondary)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                builtIns.forEach { profile ->
                    ProfileRowItem(
                        profile = profile,
                        isActive = config.activeWorkspaceProfileId == profile.id,
                        onApply = {
                            haptics.confirm()
                            onApplyProfile(profile)
                        },
                        onDuplicate = {
                            haptics.tick()
                            onDuplicateProfile(profile)
                        },
                        onRename = null,
                        onDelete = null
                    )
                }
            }

            if (customProfiles.isNotEmpty()) {
                Hairline()
                Text("Saved Custom Profiles", style = StudioType.subhead, color = c.labelSecondary)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    customProfiles.forEach { profile ->
                        ProfileRowItem(
                            profile = profile,
                            isActive = config.activeWorkspaceProfileId == profile.id,
                            onApply = {
                                haptics.confirm()
                                onApplyProfile(profile)
                            },
                            onDuplicate = {
                                haptics.tick()
                                onDuplicateProfile(profile)
                            },
                            onRename = { renameTarget = profile },
                            onDelete = {
                                haptics.confirm()
                                onDeleteProfile(profile.id)
                            }
                        )
                    }
                }
            }

            SecondaryButton(
                text = "Save Current Setup as Profile",
                icon = Icons.Default.Add,
                enabled = customProfiles.size < WorkspaceProfilesCatalog.MAX_CUSTOM_PROFILES,
                onClick = { showSaveDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_workspace_profile_button")
            )

            Hairline()

            Text("Share & Import JSON Presets", style = StudioType.subhead, color = c.labelSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SecondaryButton(
                    text = "Copy JSON",
                    icon = Icons.Default.ContentCopy,
                    onClick = {
                        haptics.tick()
                        val json = StudioCustomizationJsonCodec.encodePresetJson(config)
                        clipboard.setText(AnnotatedString(json))
                        onToastMessage("Copied preset JSON to clipboard.")
                    },
                    modifier = Modifier.testTag("copy_preset_json_button")
                )
                SecondaryButton(
                    text = "Export .json",
                    icon = Icons.Default.Upload,
                    onClick = {
                        haptics.tick()
                        onExportPresetJsonFile()
                    },
                    modifier = Modifier.testTag("export_preset_json_button")
                )
                SecondaryButton(
                    text = "Import .json",
                    icon = Icons.Default.FileOpen,
                    onClick = {
                        haptics.tick()
                        onImportPresetJsonFile()
                    },
                    modifier = Modifier.testTag("import_preset_json_file_button")
                )
                SecondaryButton(
                    text = "Paste JSON",
                    icon = Icons.Default.Download,
                    onClick = { showPasteImportDialog = true },
                    modifier = Modifier.testTag("paste_preset_json_button")
                )
            }

            Hairline()

            SecondaryButton(
                text = "Reset All Customizations",
                icon = Icons.Default.RestartAlt,
                onClick = { showResetAllConfirm = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reset_all_customizations_button")
            )
        }
    }

    if (showSaveDialog) {
        ProfileNameDialog(
            title = "Save Workspace Profile",
            initialName = "",
            initialDescription = "Custom studio setup",
            showDescription = true,
            onConfirm = { name, desc ->
                onSaveProfile(name, desc)
                showSaveDialog = false
            },
            onDismiss = { showSaveDialog = false }
        )
    }

    renameTarget?.let { target ->
        ProfileNameDialog(
            title = "Rename Profile",
            initialName = target.name,
            initialDescription = target.description,
            showDescription = false,
            onConfirm = { newName, _ ->
                onRenameProfile(target.id, newName)
                renameTarget = null
            },
            onDismiss = { renameTarget = null }
        )
    }

    if (showPasteImportDialog) {
        PastePresetJsonDialog(
            onImport = { raw ->
                onImportPresetJsonText(raw)
                showPasteImportDialog = false
            },
            onDismiss = { showPasteImportDialog = false }
        )
    }

    if (showResetAllConfirm) {
        StudioConfirmDialog(
            title = "Reset All Customizations?",
            message = "This restores all themes, gradients, glass physics, player layouts, tab order, and library preferences back to defaults. Your saved profiles will stay safe.",
            confirmLabel = "Reset All",
            isDestructive = true,
            onConfirm = {
                haptics.confirm()
                onResetAllCustomizations()
            },
            onDismiss = { showResetAllConfirm = false }
        )
    }
}

@Composable
private fun ProfileRowItem(
    profile: WorkspaceProfile,
    isActive: Boolean,
    onApply: () -> Unit,
    onDuplicate: () -> Unit,
    onRename: (() -> Unit)?,
    onDelete: (() -> Unit)?
) {
    val c = Studio.colors
    val dotBrush = remember(profile.accentPreviewHex, profile.secondaryPreviewHex) {
        Brush.linearGradient(
            listOf(Color(profile.accentPreviewHex), Color(profile.secondaryPreviewHex))
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isActive) c.accentSoft else c.surfaceHighlight)
            .border(0.75.dp, if (isActive) c.accent else c.separator, RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onApply)
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
            .testTag("workspace_profile_${profile.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(dotBrush)
                .border(0.75.dp, Color.White.copy(alpha = 0.25f), CircleShape)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = profile.name,
                style = StudioType.subhead,
                fontWeight = FontWeight.SemiBold,
                color = if (isActive) c.accent else c.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = profile.description,
                style = StudioType.caption,
                color = c.labelSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onRename != null) {
            IconButton(onClick = onRename, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Edit, contentDescription = "Rename ${profile.name}", tint = c.labelSecondary, modifier = Modifier.size(18.dp))
            }
        }
        IconButton(onClick = onDuplicate, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate ${profile.name}", tint = c.labelSecondary, modifier = Modifier.size(17.dp))
        }
        if (onDelete != null) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("delete_profile_${profile.id}")
            ) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete ${profile.name}", tint = c.danger, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun ProfileNameDialog(
    title: String,
    initialName: String,
    initialDescription: String,
    showDescription: Boolean,
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    var name by remember { mutableStateOf(initialName) }
    var desc by remember { mutableStateOf(initialDescription) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceElevated,
        shape = RoundedCornerShape(24.dp),
        title = { Text(title, style = StudioType.title, color = c.label) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(32) },
                    label = { Text("Profile Name") },
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_name_input")
                )
                if (showDescription) {
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it.take(80) },
                        label = { Text("Short Description") },
                        singleLine = true,
                        colors = studioTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.trim().isNotEmpty(),
                onClick = { onConfirm(name.trim(), desc.trim()) },
                colors = ButtonDefaults.textButtonColors(contentColor = c.accent),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("profile_dialog_confirm")
            ) {
                Text("Save", style = StudioType.headline, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = c.labelSecondary),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel", style = StudioType.headline)
            }
        }
    )
}

@Composable
private fun PastePresetJsonDialog(
    onImport: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    var raw by remember { mutableStateOf("") }
    val validation = remember(raw) {
        if (raw.isBlank()) null else StudioCustomizationJsonCodec.decodePresetJson(raw)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceElevated,
        shape = RoundedCornerShape(24.dp),
        title = { Text("Paste Preset JSON", style = StudioType.title, color = c.label) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = raw,
                    onValueChange = { raw = it },
                    label = { Text("Preset JSON") },
                    isError = validation?.isFailure == true,
                    maxLines = 8,
                    colors = studioTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paste_json_input")
                )
                validation?.exceptionOrNull()?.let { err ->
                    Text(
                        text = err.message ?: "Invalid JSON preset",
                        style = StudioType.caption,
                        color = c.danger
                    )
                }
                validation?.getOrNull()?.let { ok ->
                    Text(
                        text = "Ready to import \"${ok.profileName}\"",
                        style = StudioType.caption,
                        color = c.success
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = validation?.isSuccess == true,
                onClick = { onImport(raw) },
                colors = ButtonDefaults.textButtonColors(contentColor = c.accent),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("paste_json_confirm")
            ) {
                Text("Import", style = StudioType.headline, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = c.labelSecondary),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel", style = StudioType.headline)
            }
        }
    )
}
