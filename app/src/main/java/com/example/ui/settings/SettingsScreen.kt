package com.example.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.AudioRepository
import com.example.data.CaptureWorkflowMode
import com.example.data.SettingsRepository
import com.example.data.ShareWorkflowMode
import com.example.domain.CustomizationTabMeta
import com.example.domain.OutputFormat
import com.example.domain.Preset
import com.example.domain.SettingsCardRegistry
import com.example.domain.SettingsCollapseMode
import com.example.domain.SettingsGroupKey
import com.example.domain.StorageStats
import com.example.domain.StudioCustomizationConfig
import com.example.domain.WorkspaceProfilesCatalog
import com.example.naming.NamingEngine
import com.example.ui.components.StudioCollapsibleCard
import com.example.ui.components.StudioScreenHeader
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioAccentPalette
import com.example.ui.theme.StudioType

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    appearanceMode: AppearanceMode,
    accentPalette: StudioAccentPalette = StudioAccentPalette.AMBER,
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
    libraryRecords: List<com.example.data.AudioEntity> = emptyList(),
    exportHistory: List<com.example.domain.ExportHistoryEntry> = emptyList(),
    onReShareExport: (com.example.domain.ExportHistoryEntry) -> Unit = {},
    onClearExportHistory: () -> Unit = {},
    pinnedTools: List<com.example.domain.PinnedToolKey> = com.example.domain.PinnedToolsCodec.DEFAULT_PINS,
    onCustomizeQuickPins: () -> Unit = {},
    workspaceProfiles: List<com.example.domain.WorkspaceProfile> = emptyList(),
    onSetSecondaryAccentHex: (Long?) -> Unit = {},
    onResetCustomizationSection: (com.example.domain.CustomizationSection) -> Unit = {},
    onResetAllCustomizations: () -> Unit = {},
    onApplyWorkspaceProfile: (com.example.domain.WorkspaceProfile) -> Unit = {},
    onSaveWorkspaceProfile: (String, String) -> Unit = { _, _ -> },
    onRenameWorkspaceProfile: (String, String) -> Unit = { _, _ -> },
    onDuplicateWorkspaceProfile: (com.example.domain.WorkspaceProfile) -> Unit = {},
    onDeleteWorkspaceProfile: (String) -> Unit = {},
    onExportPresetJsonFile: () -> Unit = {},
    onImportPresetJsonFile: () -> Unit = {},
    onImportPresetJsonText: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    var searchQuery by remember { mutableStateOf("") }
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

    val headerTitle = remember(customizationConfig.customHeaderTitles) {
        CustomizationTabMeta.effectiveHeaderTitle(
            screenKey = "SETTINGS",
            defaultTitle = "Settings",
            overrides = customizationConfig.customHeaderTitles
        )
    }

    val orderedGroups = remember(customizationConfig.settingsSectionOrder) {
        SettingsGroupKey.normalizeOrder(customizationConfig.settingsSectionOrder)
    }

    val togglePin: (String) -> Unit = { cardId ->
        onUpdateCustomization { prev ->
            val next = if (cardId in prev.pinnedSettingsCards) {
                prev.pinnedSettingsCards - cardId
            } else {
                prev.pinnedSettingsCards + cardId
            }
            prev.copy(pinnedSettingsCards = next)
        }
    }

    val isSearching = searchQuery.isNotBlank()
    val groupExpanded: (SettingsGroupKey) -> Boolean = { group ->
        when {
            isSearching -> true
            customizationConfig.settingsDefaultCollapseMode == SettingsCollapseMode.EXPANDED -> true
            customizationConfig.settingsDefaultCollapseMode == SettingsCollapseMode.COLLAPSED -> false
            else -> group in customizationConfig.settingsExpandedSections
        }
    }
    val onGroupExpandedChange: (SettingsGroupKey, Boolean) -> Unit = { group, expanded ->
        if (!isSearching && customizationConfig.settingsDefaultCollapseMode == SettingsCollapseMode.REMEMBER) {
            onUpdateCustomization { prev ->
                val next = if (expanded) prev.settingsExpandedSections + group else prev.settingsExpandedSections - group
                if (next == prev.settingsExpandedSections) prev else prev.copy(settingsExpandedSections = next)
            }
        }
    }

    val visibleGroups = remember(orderedGroups, searchQuery) {
        if (searchQuery.isBlank()) orderedGroups
        else orderedGroups.filter { SettingsCardRegistry.groupHasMatch(it, searchQuery) }
    }

    val activeProfileName = remember(customizationConfig.activeWorkspaceProfileId, workspaceProfiles) {
        resolveActiveProfileName(
            customizationConfig.activeWorkspaceProfileId,
            WorkspaceProfilesCatalog.BUILT_IN + workspaceProfiles
        )
    }

    val renderSettingsCard: @Composable (String) -> Unit = { cardId ->
        when (cardId) {
            SettingsCardRegistry.CARD_APPEARANCE -> SettingsAppearanceCard(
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
            SettingsCardRegistry.CARD_DEFAULTS -> SettingsDefaultsCard(
                defaultPreset = defaultPreset,
                defaultFormat = defaultFormat,
                haptic = haptic,
                onDefaultPresetChange = onDefaultPresetChange,
                onDefaultFormatChange = onDefaultFormatChange
            )
            SettingsCardRegistry.CARD_PREVIEW -> SettingsCustomizationPreviewCard(
                config = customizationConfig,
                activeProfileName = activeProfileName
            )
            SettingsCardRegistry.CARD_VISUAL_CUSTOM -> SettingsVisualCustomCard(
                config = customizationConfig,
                reduceTransparency = reduceTransparency,
                onUpdateCustomization = onUpdateCustomization,
                onSetCustomAccentHex = onSetCustomAccentHex
            )
            SettingsCardRegistry.CARD_ATMOSPHERE -> SettingsAtmosphereExtraCard(
                config = customizationConfig,
                onUpdateCustomization = onUpdateCustomization,
                onSetSecondaryAccentHex = onSetSecondaryAccentHex,
                onResetSection = onResetCustomizationSection
            )
            SettingsCardRegistry.CARD_SURFACE_LAB -> SettingsSurfaceAndTypeLabCard(
                config = customizationConfig,
                onUpdateCustomization = onUpdateCustomization,
                onResetSection = onResetCustomizationSection,
                isPinned = cardId in customizationConfig.pinnedSettingsCards,
                onTogglePin = { togglePin(cardId) }
            )
            SettingsCardRegistry.CARD_TABS_STUDIO -> SettingsTabsStudioCard(
                config = customizationConfig,
                onUpdateCustomization = onUpdateCustomization,
                onResetSection = onResetCustomizationSection,
                isPinned = cardId in customizationConfig.pinnedSettingsCards,
                onTogglePin = { togglePin(cardId) }
            )
            SettingsCardRegistry.CARD_GRAPHICS -> SettingsGraphicsEffectsCard(
                config = customizationConfig,
                onUpdateCustomization = onUpdateCustomization
            )
            SettingsCardRegistry.CARD_LAYOUT_PLAYER -> SettingsLayoutAndPlayerCard(
                config = customizationConfig,
                onUpdateCustomization = onUpdateCustomization,
                onSaveExportFolders = onSaveExportFolders
            )
            SettingsCardRegistry.CARD_PLAYER_EXTRA -> SettingsPlayerCustomExtraCard(
                config = customizationConfig,
                onUpdateCustomization = onUpdateCustomization,
                onResetSection = onResetCustomizationSection
            )
            SettingsCardRegistry.CARD_MINI_PLAYER -> SettingsMiniPlayerCard(
                config = customizationConfig,
                onUpdateCustomization = onUpdateCustomization,
                onResetSection = onResetCustomizationSection,
                isPinned = cardId in customizationConfig.pinnedSettingsCards,
                onTogglePin = { togglePin(cardId) }
            )
            SettingsCardRegistry.CARD_NAV_HOME -> SettingsNavAndHomeOrderCard(
                config = customizationConfig,
                onUpdateCustomization = onUpdateCustomization,
                onResetSection = onResetCustomizationSection
            )
            SettingsCardRegistry.CARD_SCREEN_CHROME -> SettingsScreenChromeCard(
                config = customizationConfig,
                onUpdateCustomization = onUpdateCustomization,
                onResetSection = onResetCustomizationSection,
                isPinned = cardId in customizationConfig.pinnedSettingsCards,
                onTogglePin = { togglePin(cardId) }
            )
            SettingsCardRegistry.CARD_SETTINGS_ORG -> SettingsOrganizationCard(
                config = customizationConfig,
                onUpdateCustomization = onUpdateCustomization,
                onResetSection = onResetCustomizationSection
            )
            SettingsCardRegistry.CARD_PROFILES -> SettingsWorkspaceProfilesCard(
                config = customizationConfig,
                customProfiles = workspaceProfiles,
                onApplyProfile = onApplyWorkspaceProfile,
                onSaveProfile = onSaveWorkspaceProfile,
                onRenameProfile = onRenameWorkspaceProfile,
                onDuplicateProfile = onDuplicateWorkspaceProfile,
                onDeleteProfile = onDeleteWorkspaceProfile,
                onExportPresetJsonFile = onExportPresetJsonFile,
                onImportPresetJsonFile = onImportPresetJsonFile,
                onImportPresetJsonText = onImportPresetJsonText,
                onResetAllCustomizations = onResetAllCustomizations,
                onToastMessage = onToastMessage
            )
            SettingsCardRegistry.CARD_NAMING -> SettingsNamingCard(
                templateField = templateField,
                defaultFormat = defaultFormat,
                namingPreview = namingPreview,
                haptic = haptic,
                onTemplateFieldChange = { templateField = it },
                onNamingTemplateChange = onNamingTemplateChange
            )
            SettingsCardRegistry.CARD_WORKFLOW -> SettingsWorkflowCard(
                captureWorkflowMode = captureWorkflowMode,
                shareWorkflowMode = shareWorkflowMode,
                haptic = haptic,
                onCaptureWorkflowChange = onCaptureWorkflowChange,
                onShareWorkflowChange = onShareWorkflowChange
            )
            SettingsCardRegistry.CARD_QUICK_PINS -> SettingsQuickPinsCard(
                pinnedTools = pinnedTools,
                onCustomizeClick = onCustomizeQuickPins
            )
            SettingsCardRegistry.CARD_INSIGHTS -> CreatorInsightsCard(records = libraryRecords)
            SettingsCardRegistry.CARD_EXPORT_HISTORY -> ExportHistoryCard(
                entries = exportHistory,
                onReShare = onReShareExport,
                onClearHistory = onClearExportHistory
            )
            SettingsCardRegistry.CARD_STORAGE_DASH -> SettingsStorageDashboardCard(onToastMessage = onToastMessage)
            SettingsCardRegistry.CARD_STORAGE -> SettingsStorageCard(
                storageStats = storageStats,
                onClearTempCache = onClearTempCache
            )
            SettingsCardRegistry.CARD_BACKUP -> SettingsBackupCard(
                backupProgress = backupProgress,
                onExportFullBackup = onExportFullBackup,
                onRestoreFullBackup = onRestoreFullBackup
            )
            SettingsCardRegistry.CARD_CLOUD -> {
                if (audioRepository != null && settingsRepository != null) {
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
            SettingsCardRegistry.CARD_DIAGNOSTICS -> DiagnosticsCard(
                openErrorCount = openErrorCount,
                totalErrorCount = totalErrorCount,
                nonFatalCaptureEnabled = diagnosticsNonFatalEnabled,
                onNonFatalCaptureChange = onDiagnosticsNonFatalChange,
                onOpenErrorLog = onOpenErrorLog
            )
            SettingsCardRegistry.CARD_CODECS -> SettingsCodecsCard()
            SettingsCardRegistry.CARD_PRIVACY -> SettingsPrivacyCard()
        }
    }

    val pinnedCardsList = remember(customizationConfig.pinnedSettingsCards) {
        customizationConfig.pinnedSettingsCards.sorted()
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Studio.screenPadding)
            .testTag("settings_list"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = bottomClearance + 24.dp)
    ) {
        item {
            StudioScreenHeader(
                title = headerTitle,
                subtitle = "One-tap themes, pro controls & storage"
            )
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search settings (tabs, color, grid, mini, font...)") },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = "Search settings", tint = c.labelSecondary)
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(48.dp).testTag("settings_search_clear_btn")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search", tint = c.labelSecondary)
                        }
                    }
                },
                singleLine = true,
                colors = studioTextFieldColors(),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("settings_search_input")
            )
        }

        if (!isSearching) {
            item {
                val visualsExpanded = groupExpanded(SettingsGroupKey.VISUALS)
                SettingsVisualThemeGalleryCard(
                    config = customizationConfig,
                    customProfiles = workspaceProfiles,
                    proControlsExpanded = visualsExpanded,
                    onApplyProfile = onApplyWorkspaceProfile,
                    onToggleProControls = {
                        onUpdateCustomization { prev ->
                            val isOpen = SettingsGroupKey.VISUALS in prev.settingsExpandedSections
                            val nextSet = if (isOpen) {
                                prev.settingsExpandedSections - SettingsGroupKey.VISUALS
                            } else {
                                prev.settingsExpandedSections + SettingsGroupKey.VISUALS
                            }
                            prev.copy(
                                settingsDefaultCollapseMode = SettingsCollapseMode.REMEMBER,
                                settingsExpandedSections = nextSet
                            )
                        }
                    }
                )
            }
        }

        if (!isSearching && pinnedCardsList.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.PushPin, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                        Text(Studio.formatSectionLabel("PINNED FAVORITES"), style = Studio.type.sectionLabel, color = c.labelSecondary)
                    }
                    pinnedCardsList.forEach { cardId ->
                        key("pinned_$cardId") {
                            renderSettingsCard(cardId)
                        }
                    }
                }
            }
        }

        if (isSearching && visibleGroups.isEmpty()) {
            item {
                Text(
                    text = "No settings match \"$searchQuery\". Try \"tab\", \"color\", \"mini\", or \"grid\".",
                    style = StudioType.subhead,
                    color = c.labelSecondary,
                    modifier = Modifier.padding(vertical = 12.dp).testTag("settings_search_empty")
                )
            }
        }

        items(visibleGroups, key = { it.name }) { group ->
            key("${group.name}_${isSearching}_${customizationConfig.settingsDefaultCollapseMode.name}") {
                when (group) {
                    SettingsGroupKey.APPEARANCE -> {
                        if (!isSearching) {
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
                                SettingsDefaultsCard(
                                    defaultPreset = defaultPreset,
                                    defaultFormat = defaultFormat,
                                    haptic = haptic,
                                    onDefaultPresetChange = onDefaultPresetChange,
                                    onDefaultFormatChange = onDefaultFormatChange
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                if (SettingsCardRegistry.matchesQuery(SettingsCardRegistry.CARD_APPEARANCE, searchQuery)) {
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
                                if (SettingsCardRegistry.matchesQuery(SettingsCardRegistry.CARD_DEFAULTS, searchQuery)) {
                                    SettingsDefaultsCard(
                                        defaultPreset = defaultPreset,
                                        defaultFormat = defaultFormat,
                                        haptic = haptic,
                                        onDefaultPresetChange = onDefaultPresetChange,
                                        onDefaultFormatChange = onDefaultFormatChange
                                    )
                                }
                            }
                        }
                    }

                    SettingsGroupKey.VISUALS -> {
                        val visualCardIds = listOf(
                            SettingsCardRegistry.CARD_PREVIEW,
                            SettingsCardRegistry.CARD_VISUAL_CUSTOM,
                            SettingsCardRegistry.CARD_ATMOSPHERE,
                            SettingsCardRegistry.CARD_SURFACE_LAB,
                            SettingsCardRegistry.CARD_TABS_STUDIO,
                            SettingsCardRegistry.CARD_GRAPHICS,
                            SettingsCardRegistry.CARD_LAYOUT_PLAYER,
                            SettingsCardRegistry.CARD_PLAYER_EXTRA,
                            SettingsCardRegistry.CARD_MINI_PLAYER,
                            SettingsCardRegistry.CARD_NAV_HOME,
                            SettingsCardRegistry.CARD_SCREEN_CHROME,
                            SettingsCardRegistry.CARD_SETTINGS_ORG,
                            SettingsCardRegistry.CARD_PROFILES
                        ).filter { SettingsCardRegistry.matchesQuery(it, searchQuery) }

                        if (visualCardIds.isNotEmpty()) {
                            StudioCollapsibleCard(
                                title = group.label,
                                subtitle = group.subtitle,
                                icon = Icons.Default.Palette,
                                initiallyExpanded = groupExpanded(group),
                                onExpandedChange = { onGroupExpandedChange(group, it) },
                                testTag = "settings_expand_visuals_btn"
                            ) {
                                visualCardIds.forEach { id -> renderSettingsCard(id) }
                            }
                        }
                    }

                    SettingsGroupKey.WORKFLOWS -> {
                        StudioCollapsibleCard(
                            title = group.label,
                            subtitle = group.subtitle,
                            icon = Icons.Default.Tune,
                            initiallyExpanded = groupExpanded(group),
                            onExpandedChange = { onGroupExpandedChange(group, it) },
                            testTag = "settings_expand_workflows_btn"
                        ) {
                            if (SettingsCardRegistry.matchesQuery(SettingsCardRegistry.CARD_NAMING, searchQuery)) {
                                SettingsNamingCard(
                                    templateField = templateField,
                                    defaultFormat = defaultFormat,
                                    namingPreview = namingPreview,
                                    haptic = haptic,
                                    onTemplateFieldChange = { templateField = it },
                                    onNamingTemplateChange = onNamingTemplateChange
                                )
                            }
                            if (SettingsCardRegistry.matchesQuery(SettingsCardRegistry.CARD_WORKFLOW, searchQuery)) {
                                SettingsWorkflowCard(
                                    captureWorkflowMode = captureWorkflowMode,
                                    shareWorkflowMode = shareWorkflowMode,
                                    haptic = haptic,
                                    onCaptureWorkflowChange = onCaptureWorkflowChange,
                                    onShareWorkflowChange = onShareWorkflowChange
                                )
                            }
                            if (SettingsCardRegistry.matchesQuery(SettingsCardRegistry.CARD_QUICK_PINS, searchQuery)) {
                                SettingsQuickPinsCard(
                                    pinnedTools = pinnedTools,
                                    onCustomizeClick = onCustomizeQuickPins
                                )
                            }
                        }
                    }

                    SettingsGroupKey.STORAGE -> {
                        StudioCollapsibleCard(
                            title = group.label,
                            subtitle = group.subtitle,
                            icon = Icons.Default.CloudSync,
                            initiallyExpanded = groupExpanded(group),
                            onExpandedChange = { onGroupExpandedChange(group, it) },
                            testTag = "settings_expand_storage_btn"
                        ) {
                            if (SettingsCardRegistry.matchesQuery(SettingsCardRegistry.CARD_INSIGHTS, searchQuery)) {
                                CreatorInsightsCard(records = libraryRecords)
                            }
                            if (SettingsCardRegistry.matchesQuery(SettingsCardRegistry.CARD_EXPORT_HISTORY, searchQuery)) {
                                ExportHistoryCard(
                                    entries = exportHistory,
                                    onReShare = onReShareExport,
                                    onClearHistory = onClearExportHistory
                                )
                            }
                            if (SettingsCardRegistry.matchesQuery(SettingsCardRegistry.CARD_STORAGE_DASH, searchQuery)) {
                                SettingsStorageDashboardCard(onToastMessage = onToastMessage)
                            }
                            if (SettingsCardRegistry.matchesQuery(SettingsCardRegistry.CARD_STORAGE, searchQuery)) {
                                SettingsStorageCard(
                                    storageStats = storageStats,
                                    onClearTempCache = onClearTempCache
                                )
                            }
                            if (SettingsCardRegistry.matchesQuery(SettingsCardRegistry.CARD_BACKUP, searchQuery)) {
                                SettingsBackupCard(
                                    backupProgress = backupProgress,
                                    onExportFullBackup = onExportFullBackup,
                                    onRestoreFullBackup = onRestoreFullBackup
                                )
                            }
                            if (audioRepository != null && settingsRepository != null &&
                                SettingsCardRegistry.matchesQuery(SettingsCardRegistry.CARD_CLOUD, searchQuery)
                            ) {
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
                    }

                    SettingsGroupKey.SYSTEM -> {
                        StudioCollapsibleCard(
                            title = group.label,
                            subtitle = if (openErrorCount > 0) "$openErrorCount open issue${if (openErrorCount == 1) "" else "s"} · codecs & offline info" else group.subtitle,
                            icon = Icons.Default.Shield,
                            initiallyExpanded = groupExpanded(group),
                            onExpandedChange = { onGroupExpandedChange(group, it) },
                            testTag = "settings_expand_system_btn"
                        ) {
                            if (SettingsCardRegistry.matchesQuery(SettingsCardRegistry.CARD_DIAGNOSTICS, searchQuery)) {
                                DiagnosticsCard(
                                    openErrorCount = openErrorCount,
                                    totalErrorCount = totalErrorCount,
                                    nonFatalCaptureEnabled = diagnosticsNonFatalEnabled,
                                    onNonFatalCaptureChange = onDiagnosticsNonFatalChange,
                                    onOpenErrorLog = onOpenErrorLog
                                )
                            }
                            if (SettingsCardRegistry.matchesQuery(SettingsCardRegistry.CARD_CODECS, searchQuery)) {
                                SettingsCodecsCard()
                            }
                            if (SettingsCardRegistry.matchesQuery(SettingsCardRegistry.CARD_PRIVACY, searchQuery)) {
                                SettingsPrivacyCard()
                            }
                        }
                    }
                }
            }
        }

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
