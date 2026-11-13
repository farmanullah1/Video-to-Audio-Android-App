package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val pillShape = RoundedCornerShape(percent = 50)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 12.dp)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .shadow(
                    elevation = if (c.isDark) 16.dp else 8.dp,
                    shape = pillShape,
                    spotColor = Color.Black.copy(alpha = if (c.isDark) 0.6f else 0.12f)
                )
                .glass(pillShape, opaque = reduceTransparency)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Tab.values().forEach { tab ->
                val active = tab == selected
                val icon = when (tab) {
                    Tab.CONVERT -> if (active) Icons.Filled.VideoLibrary else Icons.Outlined.VideoLibrary
                    Tab.LIBRARY -> if (active) Icons.Filled.Audiotrack else Icons.Outlined.Audiotrack
                    Tab.SETTINGS -> if (active) Icons.Filled.Settings else Icons.Outlined.Settings
                }

                Box(
                    modifier = Modifier
                        .heightIn(min = 50.dp)
                        .padding(horizontal = 16.dp)
                        .then(
                            if (active) Modifier.glass(pillShape, opaque = reduceTransparency) else Modifier
                        )
                        .clickable(role = Role.Tab) { onSelect(tab) }
                        .semantics {
                            this.selected = active
                            contentDescription = tab.label
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (active) c.accent else c.labelSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = tab.label,
                            style = StudioType.subhead,
                            fontSize = 14.sp,
                            color = if (active) c.accent else c.labelSecondary
                        )
                    }
                }
            }
        }
    }
}
