package com.example.ui.components

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    reduceTransparency: Boolean = false,
    queueBadgeCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val pillShape = RoundedCornerShape(percent = 50)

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
                    elevation = if (c.isDark) 12.dp else 6.dp,
                    shape = pillShape,
                    spotColor = Color.Black.copy(alpha = if (c.isDark) 0.55f else 0.10f)
                )
                .glass(pillShape, opaque = reduceTransparency)
                .padding(4.dp),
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
                    animationSpec = tween(180),
                    label = "tabBg"
                )
                val itemTint by animateColorAsState(
                    targetValue = if (active) c.accent else c.labelSecondary,
                    animationSpec = tween(180),
                    label = "tabTint"
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(pillShape)
                        .background(itemBg)
                        .then(
                            if (active) Modifier.border(0.75.dp, c.accent.copy(alpha = 0.3f), pillShape)
                            else Modifier
                        )
                        .clickable(role = Role.Tab) { onSelect(tab) }
                        .semantics {
                            this.selected = active
                            contentDescription = tab.label
                        }
                        .testTag("tab_${tab.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = itemTint,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (tab == Tab.CONVERT && queueBadgeCount > 0) {
                                "${tab.label} ($queueBadgeCount)"
                            } else {
                                tab.label
                            },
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
    reduceTransparency: Boolean = false,
    queueBadgeCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val railShape = RoundedCornerShape(24.dp)

    Column(
        modifier = modifier
            .width(96.dp)
            .padding(vertical = 12.dp, horizontal = 10.dp)
            .shadow(
                elevation = if (c.isDark) 12.dp else 4.dp,
                shape = railShape,
                spotColor = Color.Black.copy(alpha = if (c.isDark) 0.55f else 0.08f)
            )
            .glass(railShape, opaque = reduceTransparency)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                animationSpec = tween(180),
                label = "railBg"
            )
            val itemTint by animateColorAsState(
                targetValue = if (active) c.accent else c.labelSecondary,
                animationSpec = tween(180),
                label = "railTint"
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(itemBg)
                    .then(
                        if (active) Modifier.border(0.75.dp, c.accent.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                        else Modifier
                    )
                    .clickable(role = Role.Tab) { onSelect(tab) }
                    .semantics {
                        this.selected = active
                        contentDescription = tab.label
                    }
                    .padding(vertical = 10.dp, horizontal = 4.dp)
                    .testTag("rail_tab_${tab.name.lowercase()}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = itemTint,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (tab == Tab.CONVERT && queueBadgeCount > 0) {
                        "${tab.label} ($queueBadgeCount)"
                    } else {
                        tab.label
                    },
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
