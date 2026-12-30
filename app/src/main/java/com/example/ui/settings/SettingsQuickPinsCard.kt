package com.example.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.PinnedToolKey
import com.example.ui.components.GroupedCard
import com.example.ui.components.SecondaryButton
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@Composable
internal fun SettingsQuickPinsCard(
    pinnedTools: List<PinnedToolKey>,
    onCustomizeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    GroupedCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PushPin,
                    contentDescription = null,
                    tint = c.accent
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Studio Quick Pin Bar",
                        style = StudioType.subhead,
                        fontWeight = FontWeight.SemiBold,
                        color = c.label
                    )
                    Text(
                        text = pinnedTools.joinToString(" · ") { it.label }.ifBlank { "Default shortcuts" },
                        style = StudioType.caption,
                        color = c.labelSecondary
                    )
                }
            }
            SecondaryButton(
                text = "Customize Pinned Tools",
                onClick = onCustomizeClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_customize_pins_btn")
            )
        }
    }
}
