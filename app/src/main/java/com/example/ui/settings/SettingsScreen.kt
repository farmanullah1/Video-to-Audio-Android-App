package com.example.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.AudioRepository
import com.example.data.CaptureWorkflowMode
import com.example.data.SettingsRepository
import com.example.data.ShareWorkflowMode
import com.example.domain.OutputFormat
import com.example.domain.Preset
import com.example.domain.StorageStats
import com.example.domain.StudioCustomizationConfig
import com.example.naming.NamingEngine
import com.example.ui.components.StudioScreenHeader
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioAccentPalette
import com.example.ui.theme.StudioType

@Composable
fun SettingsScreen(
    appearanceMode: AppearanceMode,
    accentPalette: StudioAccentPalette = StudioAccentPalette.AZURE,
    dynamicArtworkTint: Boolean = true,
    lastCloudSyncMs: Long = 0L,
    backupProgress: Float? = null,
    audioRepository: AudioRepository? = null,
    settingsRepository: SettingsRepository? = null,
    reduceTransparency: Boolean,
    reduceMotion: Boolean = false,
    defaultPreset: Preset,
    defaultFormat: OutputFormat,
    namingTemplate: String,
    captureWorkflowMode: CaptureWorkflowMode = CaptureWorkflowMode.ASK_EACH_TIME,
    shareWorkflowMode: ShareWorkflowMode = ShareWorkflowMode.ASK_EACH_TIME,
    storageStats: StorageStats,
    openErrorCount: Int = 0,
    totalErrorCount: Int = 0,
    diagnosticsNonFatalEnabled: Boolean = true,
    bottomClearance: Dp,
    onAppearanceChange: (AppearanceMode) -> Unit,
    onAccentPaletteChange: (StudioAccentPalette) -> Unit = {},
    onDynamicArtworkTintChange: (Boolean) -> Unit = {},
    onReduceTransparencyChange: (Boolean) -> Unit,
    onReduceMotionChange: (Boolean) -> Unit = {},
    onDefaultPresetChange: (Preset) -> Unit,
    onDefaultFormatChange: (OutputFormat) -> Unit,
    onNamingTemplateChange: (String) -> Unit,
    onCaptureWorkflowChange: (CaptureWorkflowMode) -> Unit = {},
    onShareWorkflowChange: (ShareWorkflowMode) -> Unit = {},
    onDiagnosticsNonFatalChange: (Boolean) -> Unit = {},
    onOpenErrorLog: () -> Unit = {},
    onExportFullBackup: () -> Unit = {},
    onRestoreFullBackup: () -> Unit = {},
    onToastMessage: (String) -> Unit = {},
    onClearTempCache: () -> Unit,
    customizationConfig: StudioCustomizationConfig = StudioCustomizationConfig(),
    onUpdateCustomization: ((StudioCustomizationConfig) -> StudioCustomizationConfig) -> Unit = {},
    onSetCustomAccentHex: (Long?) -> Unit = {},
    onSaveExportFolders: (String, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    var templateField by remember {
        mutableStateOf(
            TextFieldValue(
                text = namingTemplate,
                selection = TextRange(namingTemplate.length)
            )
        )
    }
    LaunchedEffect(namingTemplate) {
        if (templateField.text != namingTemplate) {
            templateField = TextFieldValue(
                text = namingTemplate,
                selection = TextRange(namingTemplate.length)
            )
        }
    }

    val namingPreview = remember(templateField.text, defaultFormat) {
        NamingEngine.applyTemplate(
            template = templateField.text.ifBlank { NamingEngine.DEFAULT_TEMPLATE },
            sourceName = "VID_20250412_Concert.mp4",
            format = defaultFormat.ext.ifBlank { "m4a" },
            title = "Live Encore",
            artist = "Studio"
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Studio.screenPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = bottomClearance + 24.dp)
    ) {
        item {
            StudioScreenHeader(
                title = "Settings",
                subtitle = "Theme, conversion defaults & device storage"
            )
        }

        item {
            SettingsAppearanceCard(
                appearanceMode = appearanceMode,
                accentPalette = accentPalette,
                dynamicArtworkTint = dynamicArtworkTint,
                reduceTransparency = reduceTransparency,
                reduceMotion = reduceMotion,
                defaultFormat = defaultFormat,
                haptic = haptic,
                onAppearanceChange = onAppearanceChange,
                onAccentPaletteChange = onAccentPaletteChange,
                onDynamicArtworkTintChange = onDynamicArtworkTintChange,
                onReduceTransparencyChange = onReduceTransparencyChange,
                onReduceMotionChange = onReduceMotionChange
            )
        }

        item {
            SettingsVisualCustomCard(
                config = customizationConfig,
                reduceTransparency = reduceTransparency,
                onUpdateCustomization = onUpdateCustomization,
                onSetCustomAccentHex = onSetCustomAccentHex
            )
        }

        item {
            SettingsLayoutAndPlayerCard(
                config = customizationConfig,
                onUpdateCustomization = onUpdateCustomization,
                onSaveExportFolders = onSaveExportFolders
            )
        }

        item {
            SettingsDefaultsCard(
                defaultPreset = defaultPreset,
                defaultFormat = defaultFormat,
                haptic = haptic,
                onDefaultPresetChange = onDefaultPresetChange,
                onDefaultFormatChange = onDefaultFormatChange
            )
        }

        item {
            SettingsNamingCard(
                templateField = templateField,
                defaultFormat = defaultFormat,
                namingPreview = namingPreview,
                haptic = haptic,
                onTemplateFieldChange = { templateField = it },
                onNamingTemplateChange = onNamingTemplateChange
            )
        }

        item {
            SettingsWorkflowCard(
                captureWorkflowMode = captureWorkflowMode,
                shareWorkflowMode = shareWorkflowMode,
                haptic = haptic,
                onCaptureWorkflowChange = onCaptureWorkflowChange,
                onShareWorkflowChange = onShareWorkflowChange
            )
        }

        item {
            SettingsStorageCard(
                storageStats = storageStats,
                onClearTempCache = onClearTempCache
            )
        }

        item {
            SettingsBackupCard(
                backupProgress = backupProgress,
                onExportFullBackup = onExportFullBackup,
                onRestoreFullBackup = onRestoreFullBackup
            )
        }

        if (audioRepository != null && settingsRepository != null) {
            item {
                CloudSyncCard(
                    audioRepository = audioRepository,
                    settingsRepository = settingsRepository,
                    accentPalette = accentPalette,
                    dynamicArtworkTint = dynamicArtworkTint,
                    defaultFormat = defaultFormat,
                    defaultPreset = defaultPreset,
                    lastCloudSyncMs = lastCloudSyncMs,
                    onToastMessage = onToastMessage
                )
            }
        }

        item {
            DiagnosticsCard(
                openErrorCount = openErrorCount,
                totalErrorCount = totalErrorCount,
                nonFatalCaptureEnabled = diagnosticsNonFatalEnabled,
                onNonFatalCaptureChange = onDiagnosticsNonFatalChange,
                onOpenErrorLog = onOpenErrorLog
            )
        }

        item { SettingsCodecsCard() }

        item { SettingsPrivacyCard() }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(text = "Video to Audio Tool v${BuildConfig.VERSION_NAME}", style = StudioType.caption, color = c.labelSecondary)
                Text(text = "Minimalist On-Device Audio Studio", style = StudioType.caption, color = c.labelTertiary)
            }
        }
    }
}
