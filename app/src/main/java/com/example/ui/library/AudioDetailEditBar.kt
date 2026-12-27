package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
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
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

/**
 * Compact Undo/Redo bar displayed beneath the detail tabs whenever non-destructive edits exist.
 */
@Composable
internal fun AudioDetailEditBar(
    canUndo: Boolean,
    undoLabel: String?,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Studio.screenPadding)
            .padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (canUndo) c.surfaceElevated else c.surfaceHighlight)
                .clickable(enabled = canUndo) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onUndo()
                }
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("detail_undo_btn"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Undo,
                contentDescription = "Undo edit",
                tint = if (canUndo) c.accent else c.labelTertiary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (canUndo) "Undo: ${undoLabel ?: "Edit"}" else "Undo",
                style = StudioType.caption,
                fontWeight = FontWeight.Medium,
                color = if (canUndo) c.label else c.labelTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (canRedo) c.surfaceElevated else c.surfaceHighlight)
                .clickable(enabled = canRedo) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onRedo()
                }
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .testTag("detail_redo_btn"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Redo,
                contentDescription = "Redo edit",
                tint = if (canRedo) c.accent else c.labelTertiary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Redo",
                style = StudioType.caption,
                fontWeight = FontWeight.Medium,
                color = if (canRedo) c.label else c.labelTertiary
            )
        }
    }
}
