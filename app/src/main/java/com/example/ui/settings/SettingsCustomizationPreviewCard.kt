package com.example.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.CustomizationTabOrder
import com.example.domain.StudioCustomizationConfig
import com.example.domain.WaveformSymmetry
import com.example.domain.WorkspaceProfile
import com.example.ui.components.GroupedCard
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import kotlin.math.abs
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsCustomizationPreviewCard(
    config: StudioCustomizationConfig,
    activeProfileName: String? = null,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val secondary = Studio.secondaryAccent
    val tabs = remember(config.tabOrderCsv) { CustomizationTabOrder.decode(config.tabOrderCsv) }
    val waveSample = remember {
        List(28) { i -> (0.25f + 0.72f * abs(sin(i * 0.48)).toFloat()).coerceIn(0.18f, 0.98f) }
    }
    val gradientBrush = remember(c.accent, secondary) {
        Brush.horizontalGradient(listOf(c.accent, secondary))
    }

    GroupedCard(
        elevated = true,
        accentTint = c.accent,
        modifier = modifier.testTag("customization_live_preview_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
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
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = Studio.formatSectionLabel("LIVE STUDIO PREVIEW"),
                        style = Studio.type.sectionLabel,
                        color = c.labelSecondary
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(Studio.pill)
                        .background(gradientBrush)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = activeProfileName ?: config.backgroundMood.label,
                        style = StudioType.mono,
                        fontWeight = FontWeight.SemiBold,
                        color = Studio.onAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Glass sample card reflecting corner radius, font pairing & rhythm
            val corner = (config.cornerStyle.mediumDp * config.clampedCornerRadiusScale).coerceIn(0f, 28f).dp
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(corner))
                    .background(c.surfaceHighlight.copy(alpha = (0.35f + 0.55f * config.clampedSurfaceTintOpacity).coerceIn(0.25f, 0.95f)))
                    .border(
                        width = 0.85.dp,
                        brush = gradientBrush,
                        shape = RoundedCornerShape(corner)
                    )
                    .padding(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Studio Master Take",
                                style = Studio.type.headline,
                                color = c.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${config.fontPairing.label} · ${config.typographyRhythm.label}",
                                style = Studio.type.caption,
                                color = c.labelSecondary,
                                maxLines = 1
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(c.accent)
                            )
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(secondary)
                            )
                        }
                    }

                    // Mini waveform + spectrum preview
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Canvas(
                            modifier = Modifier
                                .weight(1.2f)
                                .height(28.dp)
                        ) {
                            val count = waveSample.size
                            val slotW = size.width / count
                            val barW = (slotW * config.waveformBarThickness.barFillRatio).coerceIn(1.5f, 10f)
                            val radius = CornerRadius((config.waveformBarThickness.cornerDp * density).coerceAtMost(barW / 2f))
                            val midY = size.height / 2f
                            waveSample.forEachIndexed { idx, amp ->
                                val x = idx * slotW
                                val col = if (idx < count / 2) c.accent else c.labelTertiary.copy(alpha = 0.55f)
                                when (config.waveformSymmetry) {
                                    WaveformSymmetry.CENTERED -> {
                                        val h = size.height * 0.85f * amp
                                        drawRoundRect(col, Offset(x, (size.height - h) / 2f), Size(barW, h), radius)
                                    }
                                    WaveformSymmetry.TOP -> {
                                        val h = size.height * 0.88f * amp
                                        drawRoundRect(col, Offset(x, size.height - h), Size(barW, h), radius)
                                    }
                                    WaveformSymmetry.MIRROR_SPLIT -> {
                                        val half = size.height * 0.40f * amp
                                        drawRoundRect(col, Offset(x, midY - 1f - half), Size(barW, half), radius)
                                        drawRoundRect(col.copy(alpha = col.alpha * 0.55f), Offset(x, midY + 1f), Size(barW, half * 0.7f), radius)
                                    }
                                }
                            }
                        }

                        Canvas(
                            modifier = Modifier
                                .weight(0.8f)
                                .height(28.dp)
                        ) {
                            val specCount = config.clampedSpectrumBarCount.coerceAtMost(24)
                            val slotW = size.width / specCount
                            val bw = (slotW * 0.62f).coerceIn(1.5f, 8f)
                            for (i in 0 until specCount) {
                                val amp = (0.2f + 0.78f * abs(sin(i * 0.55 + 0.6)).toFloat() * config.clampedSpectrumSensitivity).coerceIn(0.16f, 1f)
                                val h = size.height * amp
                                drawRoundRect(
                                    color = if (i % 2 == 0) c.accent else secondary,
                                    topLeft = Offset(i * slotW, size.height - h),
                                    size = Size(bw, h),
                                    cornerRadius = CornerRadius(bw / 2f)
                                )
                            }
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tabs.forEachIndexed { index, tabName ->
                    val label = com.example.domain.CustomizationTabMeta.effectiveLabel(tabName, config.tabLabelOverrides)
                    val iconKey = config.tabIconOverrides[tabName] ?: com.example.domain.CustomizationTabMeta.defaultIconKey(tabName)
                    val screenAccent = config.perScreenAccentHex[tabName]?.let { Color(it) } ?: c.accent
                    Row(
                        modifier = Modifier
                            .clip(Studio.pill)
                            .background(if (index == 0) screenAccent.copy(alpha = 0.16f) else c.surfaceHighlight)
                            .border(0.6.dp, if (index == 0) screenAccent.copy(alpha = 0.45f) else c.separator, Studio.pill)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = com.example.ui.components.resolveTabIcon(iconKey, filled = index == 0),
                            contentDescription = null,
                            tint = screenAccent,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "${index + 1}. $label",
                            style = StudioType.mono,
                            color = if (index == 0) screenAccent else c.labelSecondary
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(Studio.pill)
                        .background(c.surfaceHighlight)
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${config.surfacePreset.label} · ${config.tabBarStyle.label}",
                        style = StudioType.mono,
                        color = c.labelSecondary
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(Studio.pill)
                        .background(c.surfaceHighlight)
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Mini: ${config.miniPlayerPosition.label} · ${config.clampedSpectrumBarCount} bars",
                        style = StudioType.mono,
                        color = c.labelSecondary
                    )
                }
            }
        }
    }
}

internal fun resolveActiveProfileName(
    activeId: String?,
    allProfiles: List<WorkspaceProfile>
): String? {
    if (activeId.isNullOrBlank()) return null
    return allProfiles.firstOrNull { it.id == activeId }?.name
}
