package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesomeMotion
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.HapticFeelProfile
import com.example.domain.HapticIntensity
import com.example.domain.PlayerArtworkStyle
import com.example.domain.StudioCustomizationConfig
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.StudioSwitch
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.rememberStudioHaptics

@Composable
internal fun SettingsGraphicsEffectsCard(
    config: StudioCustomizationConfig,
    onUpdateCustomization: ((StudioCustomizationConfig) -> StudioCustomizationConfig) -> Unit
) {
    val c = Studio.colors
    val haptics = rememberStudioHaptics()

    GroupedCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesomeMotion,
                    contentDescription = null,
                    tint = c.accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = Studio.formatSectionLabel("GRAPHICS & VISUAL STAGE"),
                    style = Studio.type.sectionLabel,
                    color = c.labelSecondary
                )
            }

            Text(text = "Player Artwork Stage", style = StudioType.body, color = c.label)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PlayerArtworkStyle.entries.forEach { stage ->
                    val active = config.playerArtworkStyle == stage
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) c.accent else c.surfaceElevated)
                            .border(0.75.dp, if (active) c.accent else c.separator, RoundedCornerShape(14.dp))
                            .clickable {
                                haptics.tick()
                                onUpdateCustomization { it.copy(playerArtworkStyle = stage) }
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("player_art_style_${stage.name.lowercase()}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = stage.label,
                            style = StudioType.caption,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) Studio.onAccent else c.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Hairline()

            GraphicsToggleRow(
                title = "Animated Aurora Backdrop",
                subtitle = "Drifting glow that breathes gently with playback energy",
                checked = config.auroraAmbientEnabled,
                testTag = "aurora_ambient_switch",
                onToggle = { enabled ->
                    haptics.tick()
                    onUpdateCustomization { it.copy(auroraAmbientEnabled = enabled) }
                }
            )

            Hairline()

            GraphicsToggleRow(
                title = "Bass-Reactive Ambient Glow",
                subtitle = "Subtle warm pulse synced to low frequencies in Zen Player",
                checked = config.ambientBassGlowEnabled,
                testTag = "ambient_bass_glow_switch",
                onToggle = { enabled ->
                    haptics.tick()
                    onUpdateCustomization { it.copy(ambientBassGlowEnabled = enabled) }
                }
            )

            Hairline()

            GraphicsToggleRow(
                title = "Stereo L/R VU Meter",
                subtitle = "Segmented LED level meters with peak-hold ticks",
                checked = config.showStereoVuMeter,
                testTag = "stereo_vu_switch",
                onToggle = { enabled ->
                    haptics.tick()
                    onUpdateCustomization { it.copy(showStereoVuMeter = enabled) }
                }
            )

            Hairline()

            GraphicsToggleRow(
                title = "Glass Shimmer Sheen",
                subtitle = "Subtle specular sweep across hero banners and primary buttons",
                checked = config.glassShimmerEnabled,
                testTag = "glass_shimmer_switch",
                onToggle = { enabled ->
                    haptics.tick()
                    onUpdateCustomization { it.copy(glassShimmerEnabled = enabled) }
                }
            )

            Hairline()

            GraphicsToggleRow(
                title = "Simple Mode",
                subtitle = "Hide secondary telemetry readouts and VU meters for a calmer view",
                checked = config.simpleMode,
                testTag = "settings_simple_mode_switch",
                onToggle = { enabled ->
                    haptics.tick()
                    onUpdateCustomization { it.copy(simpleMode = enabled) }
                }
            )

            Hairline()

            Text(
                text = "Haptic Feel Profile",
                style = StudioType.body,
                color = if (config.hapticIntensity == HapticIntensity.OFF) c.labelTertiary else c.label
            )
            Text(
                text = if (config.hapticIntensity == HapticIntensity.OFF) {
                    "Enable Haptic Intensity in Workflow settings to feel tactile responses"
                } else {
                    "Tune scrubbing detents, cue jumps, and transport feedback"
                },
                style = StudioType.caption,
                color = c.labelSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HapticFeelProfile.entries.forEach { profile ->
                    val active = config.hapticFeelProfile == profile
                    val enabled = config.hapticIntensity != HapticIntensity.OFF
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                when {
                                    active && enabled -> c.accent
                                    active -> c.surfaceHighlight
                                    else -> c.surfaceElevated
                                }
                            )
                            .border(
                                0.75.dp,
                                if (active && enabled) c.accent else c.separator,
                                RoundedCornerShape(14.dp)
                            )
                            .clickable(enabled = enabled) {
                                haptics.confirm()
                                onUpdateCustomization { it.copy(hapticFeelProfile = profile) }
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("haptic_feel_${profile.name.lowercase()}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = profile.label,
                            style = StudioType.caption,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = when {
                                active && enabled -> Studio.onAccent
                                !enabled -> c.labelTertiary
                                else -> c.label
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GraphicsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onToggle: (Boolean) -> Unit
) {
    val c = Studio.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { onToggle(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = StudioType.body, color = c.label)
            Text(text = subtitle, style = StudioType.caption, color = c.labelSecondary)
        }
        StudioSwitch(
            checked = checked,
            onCheckedChange = onToggle,
            modifier = Modifier.testTag(testTag)
        )
    }
}
