package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.CustomizationTabMeta
import com.example.domain.CustomizationTabOrder
import com.example.domain.TabBarStyle
import com.example.domain.TabIconKey
import com.example.domain.TabLabelMode
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalReduceTransparency
import com.example.ui.theme.LocalStudioCustomization
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.glass

enum class Tab(val label: String) {
    CONVERT("Convert"),
    LIBRARY("Library"),
    SETTINGS("Settings")
}

fun resolveTabIcon(key: TabIconKey, filled: Boolean): ImageVector = when (key) {
    TabIconKey.VIDEO_LIB -> if (filled) Icons.Filled.VideoLibrary else Icons.Outlined.VideoLibrary
    TabIconKey.SWAP -> if (filled) Icons.Filled.SwapHoriz else Icons.Outlined.SwapHoriz
    TabIconKey.BOLT -> if (filled) Icons.Filled.Bolt else Icons.Outlined.Bolt
    TabIconKey.MOVIE -> if (filled) Icons.Filled.Movie else Icons.Outlined.Movie
    TabIconKey.TUNE -> if (filled) Icons.Filled.Tune else Icons.Outlined.Tune
    TabIconKey.UPLOAD -> if (filled) Icons.Filled.UploadFile else Icons.Outlined.UploadFile
    TabIconKey.AUDIOTRACK -> if (filled) Icons.Filled.Audiotrack else Icons.Outlined.Audiotrack
    TabIconKey.LIBRARY_MUSIC -> if (filled) Icons.Filled.LibraryMusic else Icons.Outlined.LibraryMusic
    TabIconKey.FOLDER -> if (filled) Icons.Filled.Folder else Icons.Outlined.Folder
    TabIconKey.HEADPHONES -> if (filled) Icons.Filled.Headphones else Icons.Outlined.Headphones
    TabIconKey.QUEUE_MUSIC -> if (filled) Icons.Filled.QueueMusic else Icons.Outlined.QueueMusic
    TabIconKey.ALBUM -> if (filled) Icons.Filled.Album else Icons.Outlined.Album
    TabIconKey.SETTINGS -> if (filled) Icons.Filled.Settings else Icons.Outlined.Settings
    TabIconKey.PALETTE -> if (filled) Icons.Filled.Palette else Icons.Outlined.Palette
    TabIconKey.SLIDERS -> Icons.Filled.Tune
    TabIconKey.AUTO_AWESOME -> if (filled) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome
    TabIconKey.DASHBOARD -> if (filled) Icons.Filled.Dashboard else Icons.Outlined.Dashboard
    TabIconKey.BUILD -> if (filled) Icons.Filled.Build else Icons.Outlined.Build
}

@Composable
fun FloatingTabBar(
    selected: Tab,
    onSelect: (Tab) -> Unit,
    reduceTransparency: Boolean = LocalReduceTransparency.current,
    queueBadgeCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val custom = LocalStudioCustomization.current
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    val style = custom.tabBarStyle
    val labelMode = custom.tabLabelMode
    val barRadiusPct = custom.clampedTabBarCornerRadiusDp
    val barShape = remember(style, barRadiusPct) {
        when {
            style == TabBarStyle.DOCKED -> RoundedCornerShape(
                topStart = (barRadiusPct * 0.48f).coerceIn(0f, 24f).dp,
                topEnd = (barRadiusPct * 0.48f).coerceIn(0f, 24f).dp,
                bottomStart = 0.dp,
                bottomEnd = 0.dp
            )
            barRadiusPct >= 44f -> RoundedCornerShape(percent = 50)
            else -> RoundedCornerShape(barRadiusPct.coerceIn(0f, 36f).dp)
        }
    }
    val itemShape = remember(style, barRadiusPct) {
        when {
            style == TabBarStyle.DOCKED -> RoundedCornerShape((barRadiusPct * 0.36f).coerceIn(4f, 18f).dp)
            barRadiusPct >= 44f -> RoundedCornerShape(percent = 50)
            else -> RoundedCornerShape((barRadiusPct * 0.85f).coerceIn(4f, 32f).dp)
        }
    }
    val glowEnabled = custom.tabBarGlowEnabled
    val activeRimBrush = remember(c, glowEnabled) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (c.isDark) 0.42f else 0.92f),
                c.accent.copy(alpha = if (!glowEnabled) 0.08f else if (c.isDark) 0.52f else 0.42f)
            )
        )
    }
    val showBadge = custom.tabQueueBadgeVisible && queueBadgeCount > 0
    val badgeLabel = if (queueBadgeCount > 99) "99+" else queueBadgeCount.toString()

    val outerHorizontal = when (style) {
        TabBarStyle.DOCKED -> 0.dp
        TabBarStyle.COMPACT_CAPSULE -> Studio.screenPadding + 14.dp
        TabBarStyle.FLOATING_PILL -> Studio.screenPadding
    }
    val outerVertical = when (style) {
        TabBarStyle.DOCKED -> 0.dp
        TabBarStyle.COMPACT_CAPSULE -> 6.dp
        TabBarStyle.FLOATING_PILL -> 10.dp
    }
    val innerPad = if (style == TabBarStyle.COMPACT_CAPSULE) 3.dp else 5.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = outerHorizontal, vertical = outerVertical),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (glowEnabled) {
                        Modifier.shadow(
                            elevation = if (c.isDark) 14.dp else 8.dp,
                            shape = barShape,
                            spotColor = c.accent.copy(alpha = if (c.isDark) 0.28f else 0.16f)
                        )
                    } else Modifier
                )
                .glass(barShape, opaque = reduceTransparency, elevated = true)
                .padding(horizontal = innerPad, vertical = innerPad),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val orderedTabs = remember(custom.tabOrderCsv) {
                CustomizationTabOrder.decode(custom.tabOrderCsv).mapNotNull { name ->
                    Tab.entries.firstOrNull { it.name == name }
                }.ifEmpty { Tab.entries }
            }
            orderedTabs.forEach { tab ->
                val active = tab == selected
                val effectiveLabel = remember(tab, custom.tabLabelOverrides) {
                    CustomizationTabMeta.effectiveLabel(tab.name, custom.tabLabelOverrides)
                }
                val iconKey = custom.tabIconOverrides[tab.name] ?: CustomizationTabMeta.defaultIconKey(tab.name)
                val icon = resolveTabIcon(iconKey, filled = active)

                val showIcon = labelMode != TabLabelMode.LABEL_ONLY
                val showLabel = when (labelMode) {
                    TabLabelMode.ICON_AND_LABEL, TabLabelMode.LABEL_ONLY -> true
                    TabLabelMode.ICON_ONLY -> false
                    TabLabelMode.ACTIVE_LABEL_ONLY -> active
                }

                val itemBg by animateColorAsState(
                    targetValue = if (active) c.accentSoft else Color.Transparent,
                    animationSpec = tween(if (reduceMotion) 0 else 200),
                    label = "tabBg"
                )
                val itemTint by animateColorAsState(
                    targetValue = if (active) c.accent else c.labelSecondary,
                    animationSpec = tween(if (reduceMotion) 0 else 200),
                    label = "tabTint"
                )
                val itemScale by animateFloatAsState(
                    targetValue = if (active || reduceMotion) 1f else 0.96f,
                    animationSpec = if (reduceMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
                    label = "tabScale"
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .graphicsLayer {
                            scaleX = itemScale
                            scaleY = itemScale
                        }
                        .clip(itemShape)
                        .background(itemBg)
                        .then(
                            if (active && glowEnabled) {
                                Modifier.border(
                                    width = 0.85.dp,
                                    brush = activeRimBrush,
                                    shape = itemShape
                                )
                            } else {
                                Modifier
                            }
                        )
                        .clickable(role = Role.Tab) {
                            if (!active) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelect(tab)
                        }
                        .semantics {
                            this.selected = active
                            contentDescription = if (tab == Tab.CONVERT && showBadge) {
                                "$effectiveLabel, $queueBadgeCount queued"
                            } else {
                                effectiveLabel
                            }
                        }
                        .testTag("tab_${tab.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(
                            horizontal = if (style == TabBarStyle.COMPACT_CAPSULE) 6.dp else 8.dp,
                            vertical = if (style == TabBarStyle.COMPACT_CAPSULE) 6.dp else 8.dp
                        )
                    ) {
                        if (showIcon) {
                            Box(contentAlignment = Alignment.TopEnd) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = itemTint,
                                    modifier = Modifier.size(if (style == TabBarStyle.COMPACT_CAPSULE) 17.dp else 18.dp)
                                )
                                if (tab == Tab.CONVERT && showBadge) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(c.accent)
                                            .padding(horizontal = 4.dp, vertical = 0.5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = badgeLabel,
                                            style = StudioType.mono,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Studio.onAccent
                                        )
                                    }
                                }
                            }
                        }
                        if (showLabel) {
                            Text(
                                text = effectiveLabel,
                                style = StudioType.subhead,
                                fontSize = if (style == TabBarStyle.COMPACT_CAPSULE) 12.sp else 13.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                color = itemTint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StudioNavigationRail(
    selected: Tab,
    onSelect: (Tab) -> Unit,
    reduceTransparency: Boolean = LocalReduceTransparency.current,
    queueBadgeCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val custom = LocalStudioCustomization.current
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    val glowEnabled = custom.tabBarGlowEnabled
    val labelMode = custom.tabLabelMode
    val railRadius = (custom.clampedTabBarCornerRadiusDp * 0.52f).coerceIn(6f, 28f).dp
    val railShape = remember(railRadius) { RoundedCornerShape(railRadius) }
    val itemShape = remember(railRadius) { RoundedCornerShape((railRadius.value * 0.62f).coerceIn(4f, 18f).dp) }
    val showBadge = custom.tabQueueBadgeVisible && queueBadgeCount > 0
    val badgeLabel = if (queueBadgeCount > 99) "99+" else queueBadgeCount.toString()

    Column(
        modifier = modifier
            .width(if (labelMode == TabLabelMode.ICON_ONLY) 76.dp else 96.dp)
            .padding(vertical = 12.dp, horizontal = 10.dp)
            .then(
                if (glowEnabled) {
                    Modifier.shadow(
                        elevation = if (c.isDark) 14.dp else 6.dp,
                        shape = railShape,
                        spotColor = c.accent.copy(alpha = if (c.isDark) 0.24f else 0.12f)
                    )
                } else Modifier
            )
            .glass(railShape, opaque = reduceTransparency, elevated = true)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(c.accentSoft)
                .border(0.75.dp, c.accent.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.GraphicEq,
                contentDescription = null,
                tint = c.accent,
                modifier = Modifier.size(18.dp)
            )
        }

        val orderedTabs = remember(custom.tabOrderCsv) {
            CustomizationTabOrder.decode(custom.tabOrderCsv).mapNotNull { name ->
                Tab.entries.firstOrNull { it.name == name }
            }.ifEmpty { Tab.entries }
        }
        orderedTabs.forEach { tab ->
            val active = tab == selected
            val effectiveLabel = remember(tab, custom.tabLabelOverrides) {
                CustomizationTabMeta.effectiveLabel(tab.name, custom.tabLabelOverrides)
            }
            val iconKey = custom.tabIconOverrides[tab.name] ?: CustomizationTabMeta.defaultIconKey(tab.name)
            val icon = resolveTabIcon(iconKey, filled = active)
            val showIcon = labelMode != TabLabelMode.LABEL_ONLY
            val showLabel = when (labelMode) {
                TabLabelMode.ICON_AND_LABEL, TabLabelMode.LABEL_ONLY -> true
                TabLabelMode.ICON_ONLY -> false
                TabLabelMode.ACTIVE_LABEL_ONLY -> active
            }
            val itemBg by animateColorAsState(
                targetValue = if (active) c.accentSoft else Color.Transparent,
                animationSpec = tween(if (reduceMotion) 0 else 200),
                label = "railBg"
            )
            val itemTint by animateColorAsState(
                targetValue = if (active) c.accent else c.labelSecondary,
                animationSpec = tween(if (reduceMotion) 0 else 200),
                label = "railTint"
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(itemShape)
                    .background(itemBg)
                    .then(
                        if (active && glowEnabled) Modifier.border(0.75.dp, c.accent.copy(alpha = 0.36f), itemShape)
                        else Modifier
                    )
                    .clickable(role = Role.Tab) {
                        if (!active) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onSelect(tab)
                    }
                    .semantics {
                        this.selected = active
                        contentDescription = if (tab == Tab.CONVERT && showBadge) {
                            "$effectiveLabel, $queueBadgeCount queued"
                        } else {
                            effectiveLabel
                        }
                    }
                    .padding(vertical = 10.dp, horizontal = 4.dp)
                    .testTag("rail_tab_${tab.name.lowercase()}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (showIcon) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = itemTint,
                            modifier = Modifier.size(20.dp)
                        )
                        if (tab == Tab.CONVERT && showBadge) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(c.accent)
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = badgeLabel,
                                    style = StudioType.mono,
                                    fontSize = 8.sp,
                                    color = Studio.onAccent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                if (showLabel) {
                    Text(
                        text = effectiveLabel,
                        style = StudioType.caption,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = itemTint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
