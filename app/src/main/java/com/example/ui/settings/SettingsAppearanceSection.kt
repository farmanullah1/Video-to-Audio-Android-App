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
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.OutputFormat
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.StudioProgress
import com.example.ui.components.StudioSwitch
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioAccentPalette
import com.example.ui.theme.StudioType

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsAppearanceCard(
    appearanceMode: AppearanceMode,
    accentPalette: StudioAccentPalette,
    dynamicArtworkTint: Boolean,
    reduceTransparency: Boolean,
    reduceMotion: Boolean,
    defaultFormat: OutputFormat,
    haptic: HapticFeedback,
    onAppearanceChange: (AppearanceMode) -> Unit,
    onAccentPaletteChange: (StudioAccentPalette) -> Unit,
    onDynamicArtworkTintChange: (Boolean) -> Unit,
    onReduceTransparencyChange: (Boolean) -> Unit,
    onReduceMotionChange: (Boolean) -> Unit
) {
    val c = Studio.colors
    GroupedCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(imageVector = Icons.Default.Palette, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                Text(text = Studio.formatSectionLabel("APPEARANCE & THEME"), style = Studio.type.sectionLabel, color = c.labelSecondary)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    AppearanceMode.SYSTEM to "System",
                    AppearanceMode.LIGHT to "Pure White",
                    AppearanceMode.DARK to "OLED Black"
                ).forEach { (mode, label) ->
                    val active = mode == appearanceMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (active) c.accent else c.surfaceElevated)
                            .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onAppearanceChange(mode)
                            }
                            .padding(horizontal = 6.dp, vertical = 10.dp)
                            .testTag("appearance_${mode.name}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = StudioType.caption,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) Studio.onAccent else c.label,
                            maxLines = 2,
                            textAlign = TextAlign.Center,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Hairline()

            Text(text = Studio.formatSectionLabel("STUDIO ACCENT PALETTE"), style = Studio.type.sectionLabel, color = c.labelSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioAccentPalette.entries.forEach { palette ->
                    val active = palette == accentPalette
                    val swatchColor = palette.resolveColor(c.isDark)
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (active) swatchColor else c.surfaceElevated)
                            .border(0.75.dp, if (active) swatchColor else c.separator, Studio.pill)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onAccentPaletteChange(palette)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("accent_palette_${palette.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(if (active) Studio.onAccent else swatchColor)
                        )
                        Text(
                            text = palette.label,
                            style = StudioType.caption,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) Studio.onAccent else c.label
                        )
                    }
                }
            }

            LiveThemePreviewCard(
                accentPalette = accentPalette,
                reduceTransparency = reduceTransparency,
                formatLabel = defaultFormat.label
            )

            Hairline()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDynamicArtworkTintChange(!dynamicArtworkTint)
                    }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(text = "Dynamic Artwork Tinting", style = StudioType.body, color = c.label)
                    Text(text = "Adapt accent color to active track cover art", style = StudioType.caption, color = c.labelSecondary)
                }
                StudioSwitch(
                    checked = dynamicArtworkTint,
                    onCheckedChange = onDynamicArtworkTintChange,
                    modifier = Modifier.testTag("dynamic_artwork_tint_switch")
                )
            }

            Hairline()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onReduceTransparencyChange(!reduceTransparency)
                    }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(text = "Reduce Transparency", style = StudioType.body, color = c.label)
                    Text(text = "Use solid surfaces instead of glass blur", style = StudioType.caption, color = c.labelSecondary)
                }
                StudioSwitch(
                    checked = reduceTransparency,
                    onCheckedChange = onReduceTransparencyChange,
                    modifier = Modifier.testTag("reduce_transparency_switch")
                )
            }

            Hairline()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onReduceMotionChange(!reduceMotion)
                    }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(text = "Reduce Motion", style = StudioType.body, color = c.label)
                    Text(text = "Minimize tab slides, press scales, and color transitions", style = StudioType.caption, color = c.labelSecondary)
                }
                StudioSwitch(
                    checked = reduceMotion,
                    onCheckedChange = onReduceMotionChange,
                    modifier = Modifier.testTag("reduce_motion_switch")
                )
            }
        }
    }
}

@Composable
private fun LiveThemePreviewCard(
    accentPalette: StudioAccentPalette,
    reduceTransparency: Boolean,
    formatLabel: String
) {
    val c = Studio.colors
    val cardFill = if (reduceTransparency) c.surfaceElevated else c.glass
    val outerBrush = if (reduceTransparency) {
        Brush.horizontalGradient(listOf(c.surfaceHighlight, c.surfaceHighlight))
    } else {
        Brush.linearGradient(
            listOf(
                c.accent.copy(alpha = if (c.isDark) 0.22f else 0.14f),
                c.thirdParty.copy(alpha = if (c.isDark) 0.16f else 0.10f)
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(outerBrush)
            .border(0.75.dp, c.separator, RoundedCornerShape(16.dp))
            .padding(12.dp)
            .testTag("settings_theme_preview")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(cardFill)
                .border(0.85.dp, if (reduceTransparency) c.separator else c.glassSpecularStroke, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.accentSoft)
                    .border(0.75.dp, c.accent.copy(alpha = 0.28f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = null,
                    tint = c.accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Preview Sample • $formatLabel",
                        style = StudioType.footnote,
                        fontWeight = FontWeight.SemiBold,
                        color = c.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Text(
                        text = "02:14",
                        style = StudioType.mono,
                        color = c.labelSecondary
                    )
                }
                StudioProgress(fraction = 0.64f)
                Text(
                    text = "${accentPalette.label} • ${if (reduceTransparency) "Solid Contrast" else "Liquid Glass"}",
                    style = StudioType.caption,
                    color = c.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
