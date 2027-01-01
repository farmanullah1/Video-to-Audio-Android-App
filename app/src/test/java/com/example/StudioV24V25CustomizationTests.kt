package com.example

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.domain.AmbientBackgroundMood
import com.example.domain.ConvertQuickActionsLayout
import com.example.domain.CustomizationListOps
import com.example.domain.CustomizationSection
import com.example.domain.CustomizationTabMeta
import com.example.domain.CustomizationTabOrder
import com.example.domain.LibraryDefaultSort
import com.example.domain.LibraryDoubleTapAction
import com.example.domain.LibraryLongPressAction
import com.example.domain.MiniPlayerButtonKey
import com.example.domain.MiniPlayerPosition
import com.example.domain.MiniPlayerStyle
import com.example.domain.MonoNumberStyle
import com.example.domain.SettingsCardRegistry
import com.example.domain.SettingsCollapseMode
import com.example.domain.SettingsGroupKey
import com.example.domain.StudioBodyWeightOption
import com.example.domain.StudioCustomizationConfig
import com.example.domain.StudioCustomizationJsonCodec
import com.example.domain.StudioCustomizationResets
import com.example.domain.StudioFontPairing
import com.example.domain.StudioFontWeightOption
import com.example.domain.StudioHomeSection
import com.example.domain.SurfacePreset
import com.example.domain.TabBarStyle
import com.example.domain.TabIconKey
import com.example.domain.TabLabelMode
import com.example.domain.TrackCardBadge
import com.example.domain.TransportControlKey
import com.example.domain.TypographyRhythm
import com.example.domain.WaveformBarThickness
import com.example.domain.WaveformSymmetry
import com.example.domain.WorkspaceProfile
import com.example.domain.WorkspaceProfilesCatalog
import com.example.domain.ZenTurntableRpm
import com.example.ui.settings.SettingsCustomizationPreviewCard
import com.example.ui.settings.SettingsMiniPlayerCard
import com.example.ui.settings.SettingsNavAndHomeOrderCard
import com.example.ui.settings.SettingsOrganizationCard
import com.example.ui.settings.SettingsSurfaceAndTypeLabCard
import com.example.ui.settings.SettingsTabsStudioCard
import com.example.ui.settings.SettingsWorkspaceProfilesCard
import com.example.ui.theme.StudioTheme
import com.example.ui.theme.formatSectionLabelText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StudioV24V25CustomizationTests {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun jsonCodecRoundTripsAllV24AndV25Fields() {
        val original = StudioCustomizationConfig(
            customAccentHex = 0xFF06B6D4L,
            secondaryAccentHex = 0xFF6366F1L,
            backgroundMood = AmbientBackgroundMood.OCEANIC,
            glassBorderIntensity = 0.42f,
            ambientGlowIntensity = 0.65f,
            surfaceTintOpacity = 0.55f,
            typographyRhythm = TypographyRhythm.AIRY,
            waveformBarThickness = WaveformBarThickness.BOLD,
            waveformSymmetry = WaveformSymmetry.MIRROR_SPLIT,
            spectrumBarCount = 44,
            spectrumSensitivity = 1.45f,
            spectrumSmoothing = 0.72f,
            quickSpeedPresets = listOf(0.5f, 1.0f, 1.5f, 2.0f),
            defaultPlaybackSpeed = 1.25f,
            transportControlOrder = listOf(TransportControlKey.EQ, TransportControlKey.SHUFFLE),
            hiddenTransportControls = setOf(TransportControlKey.ZEN),
            zenTurntableRpm = ZenTurntableRpm.RPM_45,
            zenLyricsScale = 1.2f,
            zenAccentRingGlow = false,
            tabOrderCsv = "LIBRARY,CONVERT,SETTINGS",
            homeSectionOrder = listOf(StudioHomeSection.RECIPES, StudioHomeSection.RESUME),
            hiddenHomeSections = setOf(StudioHomeSection.STARTER_TIP),
            defaultLibrarySort = LibraryDefaultSort.TITLE_AZ,
            libraryDoubleTapAction = LibraryDoubleTapAction.ZEN_PLAYER,
            showLibraryAlbumArt = false,
            showLibraryArtistLine = false,
            showLibraryTagPills = false,
            visibleCardBadges = setOf(TrackCardBadge.BITRATE, TrackCardBadge.SAMPLE_RATE, TrackCardBadge.CHANNELS),
            // v25 fields
            tabBarStyle = TabBarStyle.DOCKED,
            tabLabelMode = TabLabelMode.ACTIVE_LABEL_ONLY,
            tabLabelOverrides = mapOf("CONVERT" to "Extract", "LIBRARY" to "Vault"),
            tabIconOverrides = mapOf("CONVERT" to TabIconKey.BOLT, "SETTINGS" to TabIconKey.PALETTE),
            tabBarCornerRadiusDp = 18f,
            tabBarGlowEnabled = false,
            tabQueueBadgeVisible = false,
            surfacePreset = SurfacePreset.SOFT,
            customDarkBackgroundHex = 0xFF0A0E17L,
            customLightBackgroundHex = 0xFFFBF8F1L,
            customDarkCardHex = 0xFF1C1C22L,
            customLightCardHex = 0xFFFDF8EEL,
            perScreenAccentHex = mapOf("LIBRARY" to 0xFF30D158L),
            blurStrengthMultiplier = 1.35f,
            shadowIntensityMultiplier = 0.4f,
            globalCornerRadiusScale = 0.85f,
            headingFontWeight = StudioFontWeightOption.MEDIUM,
            bodyFontWeight = StudioBodyWeightOption.MEDIUM,
            monoNumberStyle = MonoNumberStyle.ROUNDED,
            uppercaseSectionLabels = false,
            miniPlayerStyle = MiniPlayerStyle.FULL_WIDTH,
            miniPlayerPosition = MiniPlayerPosition.TOP,
            miniPlayerShowSpectrum = false,
            miniPlayerHiddenButtons = setOf(MiniPlayerButtonKey.SLEEP, MiniPlayerButtonKey.CLOSE),
            customHeaderTitles = mapOf("CONVERT" to "Aura Lab"),
            customHomeGreeting = "Ready to master",
            convertQuickActionsLayout = ConvertQuickActionsLayout.PILL_STRIP,
            showLibraryHeaderSubtitle = false,
            showLibraryFavoritesStrip = false,
            showLibraryPlaylistStrip = false,
            libraryGridColumns = 3,
            libraryLongPressAction = LibraryLongPressAction.ZEN_PLAYER,
            settingsSectionOrder = listOf(SettingsGroupKey.VISUALS, SettingsGroupKey.APPEARANCE),
            pinnedSettingsCards = setOf(SettingsCardRegistry.CARD_TABS_STUDIO, SettingsCardRegistry.CARD_MINI_PLAYER),
            settingsDefaultCollapseMode = SettingsCollapseMode.EXPANDED,
            settingsExpandedSections = setOf(SettingsGroupKey.VISUALS, SettingsGroupKey.SYSTEM)
        )

        val json = StudioCustomizationJsonCodec.encodePresetJson(original, "Creator Mix")
        val decodedResult = StudioCustomizationJsonCodec.decodePresetJson(json)
        assertTrue(decodedResult.isSuccess)
        val result = decodedResult.getOrThrow()
        assertEquals("Creator Mix", result.profileName)
        val d = result.config

        assertEquals(0xFF06B6D4L, d.customAccentHex)
        assertEquals(0xFF6366F1L, d.secondaryAccentHex)
        assertEquals(AmbientBackgroundMood.OCEANIC, d.backgroundMood)
        assertEquals(TypographyRhythm.AIRY, d.typographyRhythm)
        assertEquals(WaveformSymmetry.MIRROR_SPLIT, d.waveformSymmetry)
        assertEquals(44, d.spectrumBarCount)
        assertEquals(listOf(0.5f, 1.0f, 1.5f, 2.0f), d.quickSpeedPresets)
        assertEquals(setOf(TrackCardBadge.BITRATE, TrackCardBadge.SAMPLE_RATE, TrackCardBadge.CHANNELS), d.visibleCardBadges)
        assertEquals(TabBarStyle.DOCKED, d.tabBarStyle)
        assertEquals(TabLabelMode.ACTIVE_LABEL_ONLY, d.tabLabelMode)
        assertEquals("Extract", d.tabLabelOverrides["CONVERT"])
        assertEquals(TabIconKey.BOLT, d.tabIconOverrides["CONVERT"])
        assertFalse(d.tabBarGlowEnabled)
        assertEquals(SurfacePreset.SOFT, d.surfacePreset)
        assertEquals(0xFF0A0E17L, d.customDarkBackgroundHex)
        assertEquals(0xFF30D158L, d.perScreenAccentHex["LIBRARY"])
        assertEquals(StudioFontWeightOption.MEDIUM, d.headingFontWeight)
        assertEquals(MonoNumberStyle.ROUNDED, d.monoNumberStyle)
        assertEquals(MiniPlayerStyle.FULL_WIDTH, d.miniPlayerStyle)
        assertEquals(MiniPlayerPosition.TOP, d.miniPlayerPosition)
        assertEquals(setOf(MiniPlayerButtonKey.SLEEP, MiniPlayerButtonKey.CLOSE), d.miniPlayerHiddenButtons)
        assertEquals("Aura Lab", d.customHeaderTitles["CONVERT"])
        assertEquals("Ready to master", d.customHomeGreeting)
        assertEquals(ConvertQuickActionsLayout.PILL_STRIP, d.convertQuickActionsLayout)
        assertEquals(3, d.libraryGridColumns)
        assertEquals(LibraryLongPressAction.ZEN_PLAYER, d.libraryLongPressAction)
        assertEquals(SettingsGroupKey.VISUALS, d.settingsSectionOrder.first())
        assertEquals(setOf(SettingsCardRegistry.CARD_TABS_STUDIO, SettingsCardRegistry.CARD_MINI_PLAYER), d.pinnedSettingsCards)
        assertEquals(SettingsCollapseMode.EXPANDED, d.settingsDefaultCollapseMode)
        assertEquals(setOf(SettingsGroupKey.VISUALS, SettingsGroupKey.SYSTEM), d.settingsExpandedSections)
    }

    @Test
    fun jsonCodecRejectsMalformedJsonAndClampsOutOfRangeValues() {
        assertTrue(StudioCustomizationJsonCodec.decodePresetJson("not json").isFailure)
        assertTrue(StudioCustomizationJsonCodec.decodePresetJson("""{"schemaVersion":99,"config":{}}""").isFailure)

        val clampedJson = """
            {
              "schemaVersion": 1,
              "profileName": "Wild",
              "config": {
                "textScaleMultiplier": 9.9,
                "tabBarCornerRadiusDp": 999.0,
                "blurStrengthMultiplier": 99.0,
                "shadowIntensityMultiplier": -4.0,
                "globalCornerRadiusScale": 0.01,
                "libraryGridColumns": 9,
                "unknownFutureKey": "ignored_safely"
              }
            }
        """.trimIndent()
        val decoded = StudioCustomizationJsonCodec.decodePresetJson(clampedJson).getOrThrow().config
        assertEquals(StudioCustomizationConfig.MAX_TEXT_SCALE, decoded.clampedTextScale, 0.001f)
        assertEquals(50f, decoded.clampedTabBarCornerRadiusDp, 0.001f)
        assertEquals(1.8f, decoded.clampedBlurStrength, 0.001f)
        assertEquals(0f, decoded.clampedShadowIntensity, 0.001f)
        assertEquals(0.4f, decoded.clampedCornerRadiusScale, 0.001f)
        assertEquals(0, decoded.clampedLibraryGridColumns)
    }

    @Test
    fun tabOrderAndMetaFallbacksAndListOps() {
        assertEquals(listOf("CONVERT", "LIBRARY", "SETTINGS"), CustomizationTabOrder.decode("INVALID,CONVERT"))
        val moved = CustomizationListOps.moveUp(listOf("CONVERT", "LIBRARY", "SETTINGS"), "LIBRARY")
        assertEquals(listOf("LIBRARY", "CONVERT", "SETTINGS"), moved)
        assertEquals("Convert", CustomizationTabMeta.effectiveLabel("CONVERT", mapOf("CONVERT" to "   ")))
        assertEquals("StudioX", CustomizationTabMeta.effectiveLabel("CONVERT", mapOf("CONVERT" to "StudioX")))
        assertEquals("Library", CustomizationTabMeta.effectiveHeaderTitle("LIBRARY", "Library", emptyMap()))
        assertEquals("Vault", CustomizationTabMeta.effectiveHeaderTitle("LIBRARY", "Library", mapOf("LIBRARY" to "Vault")))

        // Home section visibility invariant: never hides all sections
        val allButOne = StudioHomeSection.entries.drop(1).toSet()
        val attemptHideLast = CustomizationListOps.toggleHomeSection(allButOne, StudioHomeSection.entries.first())
        assertEquals(allButOne, attemptHideLast)
    }

    @Test
    fun surfacePresetsAndSectionResetsAreIsolated() {
        val base = StudioCustomizationConfig(
            fontPairing = StudioFontPairing.EDITORIAL,
            tabBarStyle = TabBarStyle.DOCKED,
            miniPlayerPosition = MiniPlayerPosition.TOP,
            customHomeGreeting = "Hello",
            libraryGridColumns = 3
        )
        val flat = SurfacePreset.FLAT.applyTo(base)
        assertEquals(0f, flat.glassIntensity, 0.001f)
        assertEquals(0f, flat.blurStrengthMultiplier, 0.001f)
        assertEquals(TabBarStyle.DOCKED, flat.tabBarStyle)

        val resetTabs = StudioCustomizationResets.resetSection(flat, CustomizationSection.TABS)
        assertEquals(TabBarStyle.FLOATING_PILL, resetTabs.tabBarStyle)
        assertEquals(MiniPlayerPosition.TOP, resetTabs.miniPlayerPosition)
        assertEquals("Hello", resetTabs.customHomeGreeting)

        val resetMini = StudioCustomizationResets.resetSection(resetTabs, CustomizationSection.MINI_PLAYER)
        assertEquals(MiniPlayerPosition.BOTTOM, resetMini.miniPlayerPosition)
        assertEquals(3, resetMini.libraryGridColumns)

        val withExpanded = resetMini.copy(settingsExpandedSections = setOf(SettingsGroupKey.STORAGE))
        val resetSettingsUi = StudioCustomizationResets.resetSection(withExpanded, CustomizationSection.SETTINGS_UI)
        assertTrue(resetSettingsUi.settingsExpandedSections.isEmpty())
    }

    @Test
    fun sectionLabelFormattingAndGroupSetCodec() {
        assertEquals("LIVE STUDIO PREVIEW", formatSectionLabelText("LIVE STUDIO PREVIEW", uppercase = true))
        assertEquals("Live Studio Preview", formatSectionLabelText("LIVE STUDIO PREVIEW", uppercase = false))
        assertEquals("AI & EQ Controls", formatSectionLabelText("AI & EQ CONTROLS", uppercase = false))

        val encoded = SettingsGroupKey.encodeSet(setOf(SettingsGroupKey.SYSTEM, SettingsGroupKey.VISUALS))
        val decoded = SettingsGroupKey.decodeSet(encoded)
        assertEquals(setOf(SettingsGroupKey.SYSTEM, SettingsGroupKey.VISUALS), decoded)
        assertTrue(SettingsGroupKey.decodeSet("UNKNOWN_GROUP").isEmpty())
    }

    @Test
    fun settingsSearchRegistryAndWorkspaceProfilesRoundTrip() {
        assertTrue(SettingsCardRegistry.matchesQuery(SettingsCardRegistry.CARD_TABS_STUDIO, "rename"))
        assertTrue(SettingsCardRegistry.matchesQuery(SettingsCardRegistry.CARD_SURFACE_LAB, "hex"))
        assertTrue(SettingsCardRegistry.matchesQuery(SettingsCardRegistry.CARD_MINI_PLAYER, "spectrum"))
        assertFalse(SettingsCardRegistry.matchesQuery(SettingsCardRegistry.CARD_PRIVACY, "waveform"))
        assertTrue(SettingsCardRegistry.groupHasMatch(SettingsGroupKey.VISUALS, "grid"))

        assertEquals(4, WorkspaceProfilesCatalog.BUILT_IN.size)
        val customProfile = WorkspaceProfile(
            id = "custom_1",
            name = "Night Session",
            description = "Compact docked studio",
            configSnapshot = StudioCustomizationConfig(tabBarStyle = TabBarStyle.COMPACT_CAPSULE)
        )
        val encoded = StudioCustomizationJsonCodec.encodeProfiles(listOf(customProfile))
        val decoded = StudioCustomizationJsonCodec.decodeProfiles(encoded)
        assertEquals(1, decoded.size)
        assertEquals(TabBarStyle.COMPACT_CAPSULE, decoded.first().configSnapshot.tabBarStyle)
    }

    @Test
    fun composeCardsUpdateCallbacksCorrectly() {
        var config = StudioCustomizationConfig()
        var appliedProfile: WorkspaceProfile? = null
        var pinToggled = false

        composeRule.setContent {
            StudioTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    SettingsCustomizationPreviewCard(
                        config = config.copy(tabLabelOverrides = mapOf("CONVERT" to "Rip")),
                        activeProfileName = "Liquid Glass"
                    )
                    SettingsTabsStudioCard(
                        config = config,
                        onUpdateCustomization = { config = it(config) },
                        onResetSection = { config = StudioCustomizationResets.resetSection(config, it) },
                        onTogglePin = { pinToggled = true }
                    )
                    SettingsMiniPlayerCard(
                        config = config,
                        onUpdateCustomization = { config = it(config) },
                        onResetSection = { config = StudioCustomizationResets.resetSection(config, it) }
                    )
                    SettingsSurfaceAndTypeLabCard(
                        config = config,
                        onUpdateCustomization = { config = it(config) },
                        onResetSection = { config = StudioCustomizationResets.resetSection(config, it) }
                    )
                    SettingsNavAndHomeOrderCard(
                        config = config,
                        onUpdateCustomization = { config = it(config) },
                        onResetSection = { config = StudioCustomizationResets.resetSection(config, it) }
                    )
                    SettingsOrganizationCard(
                        config = config,
                        onUpdateCustomization = { config = it(config) },
                        onResetSection = { config = StudioCustomizationResets.resetSection(config, it) }
                    )
                    SettingsWorkspaceProfilesCard(
                        config = config,
                        customProfiles = emptyList(),
                        onApplyProfile = { appliedProfile = it },
                        onSaveProfile = { _, _ -> },
                        onRenameProfile = { _, _ -> },
                        onDuplicateProfile = {},
                        onDeleteProfile = {},
                        onExportPresetJsonFile = {},
                        onImportPresetJsonFile = {},
                        onImportPresetJsonText = {},
                        onResetAllCustomizations = {},
                        onToastMessage = {}
                    )
                }
            }
        }

        composeRule.onNodeWithText("1. Rip").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tab_bar_style_docked").performScrollTo().performClick()
        assertEquals(TabBarStyle.DOCKED, config.tabBarStyle)

        composeRule.onNodeWithTag("pin_settings_card_${SettingsCardRegistry.CARD_TABS_STUDIO}").performScrollTo().performClick()
        assertTrue(pinToggled)

        composeRule.onNodeWithTag("mini_player_pos_top").performScrollTo().performClick()
        assertEquals(MiniPlayerPosition.TOP, config.miniPlayerPosition)

        composeRule.onNodeWithTag("surface_preset_flat").performScrollTo().performClick()
        assertEquals(SurfacePreset.FLAT, config.surfacePreset)

        composeRule.onNodeWithTag("tab_move_up_library").performScrollTo().performClick()
        assertEquals(listOf("LIBRARY", "CONVERT", "SETTINGS"), CustomizationTabOrder.decode(config.tabOrderCsv))

        composeRule.onNodeWithTag("settings_collapse_mode_expanded").performScrollTo().performClick()
        assertEquals(SettingsCollapseMode.EXPANDED, config.settingsDefaultCollapseMode)

        composeRule.onNodeWithTag("workspace_profile_builtin_oled_producer").performScrollTo().performClick()
        assertNotNull(appliedProfile)
        assertEquals("builtin_oled_producer", appliedProfile?.id)
    }
}
