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
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Settings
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
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalReduceTransparency
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.glass

enum class Tab(val label: String) {
    CONVERT("Convert"),
    LIBRARY("Library"),
    SETTINGS("Settings")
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
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    val pillShape = remember { RoundedCornerShape(percent = 50) }
    val activeRimBrush = remember(c) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (c.isDark) 0.42f else 0.92f),
                c.accent.copy(alpha = if (c.isDark) 0.40f else 0.34f)
            )
        )
    }
    val badgeLabel = if (queueBadgeCount > 99) "99+" else queueBadgeCount.toString()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Studio.screenPadding, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = if (c.isDark) 14.dp else 8.dp,
                    shape = pillShape,
                    spotColor = Color.Black.copy(alpha = if (c.isDark) 0.58f else 0.12f)
                )
                .glass(pillShape, opaque = reduceTransparency, elevated = true)
                .padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Tab.entries.forEach { tab ->
                val active = tab == selected
                val icon = when (tab) {
                    Tab.CONVERT -> if (active) Icons.Filled.VideoLibrary else Icons.Outlined.VideoLibrary
                    Tab.LIBRARY -> if (active) Icons.Filled.Audiotrack else Icons.Outlined.Audiotrack
                    Tab.SETTINGS -> if (active) Icons.Filled.Settings else Icons.Outlined.Settings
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
                        .clip(pillShape)
                        .background(itemBg)
                        .then(
                            if (active) {
                                Modifier.border(
                                    width = 0.75.dp,
                                    brush = activeRimBrush,
                                    shape = pillShape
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
                            contentDescription = if (tab == Tab.CONVERT && queueBadgeCount > 0) {
                                "${tab.label}, $queueBadgeCount queued"
                            } else {
                                tab.label
                            }
                        }
                        .testTag("tab_${tab.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = itemTint,
                                modifier = Modifier.size(18.dp)
                            )
                            if (tab == Tab.CONVERT && queueBadgeCount > 0) {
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
                        Text(
                            text = tab.label,
                            style = StudioType.subhead,
                            fontSize = 13.sp,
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

@Composable
fun StudioNavigationRail(
    selected: Tab,
    onSelect: (Tab) -> Unit,
    reduceTransparency: Boolean = LocalReduceTransparency.current,
    queueBadgeCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    val railShape = remember { RoundedCornerShape(26.dp) }
    val itemShape = remember { RoundedCornerShape(16.dp) }
    val badgeLabel = if (queueBadgeCount > 99) "99+" else queueBadgeCount.toString()

    Column(
        modifier = modifier
            .width(96.dp)
            .padding(vertical = 12.dp, horizontal = 10.dp)
            .shadow(
                elevation = if (c.isDark) 14.dp else 6.dp,
                shape = railShape,
                spotColor = Color.Black.copy(alpha = if (c.isDark) 0.55f else 0.10f)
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

        Tab.entries.forEach { tab ->
            val active = tab == selected
            val icon = when (tab) {
                Tab.CONVERT -> if (active) Icons.Filled.VideoLibrary else Icons.Outlined.VideoLibrary
                Tab.LIBRARY -> if (active) Icons.Filled.Audiotrack else Icons.Outlined.Audiotrack
                Tab.SETTINGS -> if (active) Icons.Filled.Settings else Icons.Outlined.Settings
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
                    .heightIn(min = 56.dp)
                    .clip(itemShape)
                    .background(itemBg)
                    .then(
                        if (active) Modifier.border(0.75.dp, c.accent.copy(alpha = 0.32f), itemShape)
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
                        contentDescription = if (tab == Tab.CONVERT && queueBadgeCount > 0) {
                            "${tab.label}, $queueBadgeCount queued"
                        } else {
                            tab.label
                        }
                    }
                    .padding(vertical = 10.dp, horizontal = 4.dp)
                    .testTag("rail_tab_${tab.name.lowercase()}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(contentAlignment = Alignment.TopEnd) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = itemTint,
                        modifier = Modifier.size(20.dp)
                    )
                    if (tab == Tab.CONVERT && queueBadgeCount > 0) {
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
                Text(
                    text = tab.label,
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
