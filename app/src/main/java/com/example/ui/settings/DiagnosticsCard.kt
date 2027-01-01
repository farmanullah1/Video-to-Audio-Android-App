package com.example.ui.settings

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.SecondaryButton
import com.example.ui.components.StudioSwitch
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@Composable
fun DiagnosticsCard(
    openErrorCount: Int,
    totalErrorCount: Int,
    nonFatalCaptureEnabled: Boolean,
    onNonFatalCaptureChange: (Boolean) -> Unit,
    onOpenErrorLog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    val badgeColor = when {
        openErrorCount > 0 -> c.danger
        else -> c.success
    }
    val badgeText = if (openErrorCount > 0) {
        "$openErrorCount Open"
    } else {
        "All Clear"
    }

    GroupedCard(modifier = modifier) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.BugReport,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = Studio.formatSectionLabel("DIAGNOSTICS & ERROR LOG"),
                        style = Studio.type.sectionLabel,
                        color = c.labelSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(Studio.pill)
                        .background(badgeColor.copy(alpha = 0.14f))
                        .border(0.75.dp, badgeColor.copy(alpha = 0.4f), Studio.pill)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .testTag("diagnostics_status_badge")
                ) {
                    Text(
                        text = badgeText,
                        style = StudioType.caption,
                        fontWeight = FontWeight.SemiBold,
                        color = badgeColor,
                        maxLines = 1
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Local Rolling Log (200 max)",
                    style = StudioType.body,
                    color = c.label,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                )
                Text(
                    text = "$totalErrorCount / 200",
                    style = StudioType.mono,
                    color = c.labelSecondary,
                    maxLines = 1
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = c.accent,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Offline only. Emails, tokens, IPs & media paths are scrubbed before saving or sharing.",
                    style = StudioType.caption,
                    color = c.labelSecondary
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
                        onNonFatalCaptureChange(!nonFatalCaptureEnabled)
                    }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    Text(
                        text = "Capture Non-Fatal Errors",
                        style = StudioType.body,
                        color = c.label
                    )
                    Text(
                        text = "Log codec, AI, cloud & export failures automatically",
                        style = StudioType.caption,
                        color = c.labelSecondary
                    )
                }
                StudioSwitch(
                    checked = nonFatalCaptureEnabled,
                    onCheckedChange = onNonFatalCaptureChange,
                    modifier = Modifier.testTag("diagnostics_non_fatal_switch")
                )
            }

            SecondaryButton(
                text = if (totalErrorCount > 0) "Open Error Log ($totalErrorCount)" else "Open Error Log",
                icon = Icons.Default.BugReport,
                onClick = onOpenErrorLog,
                modifier = Modifier.testTag("open_error_log_button")
            )
        }
    }
}
