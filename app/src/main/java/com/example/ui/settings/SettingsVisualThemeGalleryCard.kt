package com.example.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.StudioCustomizationConfig
import com.example.domain.WorkspaceProfile
import com.example.domain.WorkspaceProfilesCatalog
import com.example.ui.components.GroupedCard
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.rememberStudioHaptics
import kotlin.math.abs
import kotlin.math.sin

@Composable
internal fun SettingsVisualThemeGalleryCard(
    config: StudioCustomizationConfig,
    customProfiles: List<WorkspaceProfile>,
    proControlsExpanded: Boolean,
    onApplyProfile: (WorkspaceProfile) -> Unit,
    onToggleProControls: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val haptics = rememberStudioHaptics()
    val allProfiles = remember(customProfiles) {
        WorkspaceProfilesCatalog.BUILT_IN + customProfiles
    }

    GroupedCard(
        elevated = true,
        accentTint = c.accent,
        modifier = modifier.testTag("settings_visual_theme_gallery")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Palette,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = Studio.formatSectionLabel("QUICK THEMES"),
                        style = StudioType.sectionLabel,
                        color = c.labelSecondary
                    )
                }

                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .background(if (proControlsExpanded) c.accentSoft else c.surfaceElevated)
                        .border(0.75.dp, if (proControlsExpanded) c.accent else c.separator, Studio.pill)
                        .clickable(role = Role.Button) {
                            haptics.tick()
                            onToggleProControls()
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("settings_toggle_pro_controls_btn"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = if (proControlsExpanded) c.accent else c.labelSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (proControlsExpanded) "Hide Pro" else "Pro Studio",
                        style = StudioType.caption,
                        fontWeight = FontWeight.SemiBold,
                        color = if (proControlsExpanded) c.accent else c.label
                    )
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(allProfiles, key = { it.id }) { profile ->
                    val isActive = config.activeWorkspaceProfileId == profile.id
                    VisualThemeMiniCard(
                        profile = profile,
                        isActive = isActive,
                        onClick = {
                            haptics.confirm()
                            onApplyProfile(profile)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun VisualThemeMiniCard(
    profile: WorkspaceProfile,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val c = Studio.colors
    val snap = profile.configSnapshot
    val accent = Color(snap.customAccentHex ?: profile.accentPreviewHex)
    val secondary = Color(snap.secondaryAccentHex ?: profile.secondaryPreviewHex)
    val canvasBg = remember(snap.pureOledBlack, snap.customDarkBackgroundHex, snap.backgroundMood) {
        when {
            snap.customDarkBackgroundHex != null -> Color(snap.customDarkBackgroundHex)
            snap.pureOledBlack -> Color(0xFF07070A)
            else -> Color(0xFF14161D)
        }
    }
    val cardBg = remember(snap.customDarkCardHex, snap.pureOledBlack) {
        when {
            snap.customDarkCardHex != null -> Color(snap.customDarkCardHex)
            snap.pureOledBlack -> Color(0xFF15161B)
            else -> Color(0xFF1E222B)
        }
    }
    val cardRadius = remember(snap.cornerStyle, snap.clampedCornerRadiusScale) {
        (snap.cornerStyle.mediumDp * snap.clampedCornerRadiusScale).coerceIn(4f, 16f).dp
    }
    val waveSample = remember {
        List(14) { i -> (0.28f + 0.65f * abs(sin(i * 0.65)).toFloat()).coerceIn(0.2f, 0.95f) }
    }

    Column(
        modifier = Modifier
            .width(124.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (isActive) accent.copy(alpha = 0.14f) else c.surfaceElevated)
            .border(
                width = if (isActive) 1.5.dp else 0.75.dp,
                color = if (isActive) accent else c.separator,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(8.dp)
            .testTag("theme_gallery_card_${profile.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Mini-phone visual thumbnail
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(cardRadius))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            canvasBg,
                            accent.copy(alpha = 0.18f),
                            canvasBg
                        )
                    )
                )
                .border(0.6.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(cardRadius))
                .padding(7.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Header mock line + active badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(5.dp)
                            .clip(Studio.pill)
                            .background(Color.White.copy(alpha = 0.78f))
                    )
                    if (isActive) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Active theme",
                            tint = accent,
                            modifier = Modifier.size(13.dp)
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(accent))
                            Box(Modifier.size(6.dp).clip(CircleShape).background(secondary))
                        }
                    }
                }

                // Mini card with waveform bars
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .clip(RoundedCornerShape((cardRadius * 0.65f).coerceAtLeast(3.dp)))
                        .background(cardBg.copy(alpha = 0.92f))
                        .padding(horizontal = 5.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxWidth().height(16.dp)) {
                        val slot = size.width / waveSample.size
                        val bw = (slot * 0.56f).coerceIn(1.5f, 5f)
                        waveSample.forEachIndexed { idx, amp ->
                            val h = size.height * amp
                            drawRoundRect(
                                color = if (idx < 7) accent else secondary.copy(alpha = 0.65f),
                                topLeft = Offset(idx * slot, (size.height - h) / 2f),
                                size = Size(bw, h),
                                cornerRadius = CornerRadius(bw / 2f)
                            )
                        }
                    }
                }

                // Mini tab bar pill
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(Studio.pill)
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.width(18.dp).height(4.dp).clip(Studio.pill).background(accent))
                    Box(Modifier.size(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.35f)))
                    Box(Modifier.size(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.35f)))
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = profile.name,
                style = StudioType.caption,
                fontWeight = FontWeight.SemiBold,
                color = if (isActive) accent else c.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = snap.surfacePreset.label,
                style = StudioType.mono,
                color = c.labelTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
