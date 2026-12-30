package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.PinnedToolKey
import com.example.domain.PinnedToolsCodec
import com.example.ui.theme.LocalReduceTransparency
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.rememberStudioHaptics

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickPinsEditorSheet(
    currentPins: List<PinnedToolKey>,
    onSavePins: (List<PinnedToolKey>) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    val haptics = rememberStudioHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draftPins by remember(currentPins) {
        mutableStateOf(currentPins.distinct().take(PinnedToolsCodec.MAX_PINS))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (LocalReduceTransparency.current) c.surfaceElevated else c.glassHighlight,
        shape = Studio.sheetShape,
        dragHandle = { SheetDragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Studio.screenPadding)
                .padding(bottom = 28.dp)
                .testTag("quick_pins_editor_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Customize Quick Pins", style = StudioType.title, color = c.label)
                    Text(
                        text = "Choose up to ${PinnedToolsCodec.MAX_PINS} shortcuts for Studio home (${draftPins.size}/${PinnedToolsCodec.MAX_PINS}).",
                        style = StudioType.caption,
                        color = c.labelSecondary
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close quick pins editor", tint = c.labelSecondary)
                }
            }

            PinnedToolKey.entries.forEach { tool ->
                val selectedIndex = draftPins.indexOf(tool)
                val isSelected = selectedIndex >= 0
                val atLimit = draftPins.size >= PinnedToolsCodec.MAX_PINS && !isSelected

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSelected) c.accentSoft else c.surfaceElevated)
                        .border(
                            width = if (isSelected) 1.25.dp else 0.75.dp,
                            color = if (isSelected) c.accent else c.glassStroke,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable(
                            enabled = !atLimit || isSelected,
                            role = Role.Checkbox
                        ) {
                            haptics.tick()
                            draftPins = if (isSelected) {
                                if (draftPins.size > 1) draftPins - tool else draftPins
                            } else {
                                (draftPins + tool).take(PinnedToolsCodec.MAX_PINS)
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("pin_option_${tool.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) c.accent else c.surfaceHighlight),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = pinnedToolIcon(tool),
                            contentDescription = null,
                            tint = if (isSelected) Studio.onAccent else c.labelSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tool.label,
                            style = StudioType.subhead,
                            fontWeight = FontWeight.SemiBold,
                            color = if (atLimit) c.labelTertiary else c.label
                        )
                        Text(
                            text = tool.shortHint,
                            style = StudioType.caption,
                            color = c.labelSecondary
                        )
                    }
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(c.accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${selectedIndex + 1}",
                                style = StudioType.mono,
                                color = Studio.onAccent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SecondaryButton(
                    text = "Reset",
                    onClick = {
                        haptics.tick()
                        draftPins = PinnedToolsCodec.DEFAULT_PINS
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_pins_reset_btn")
                )
                PrimaryButton(
                    text = "Save (${draftPins.size})",
                    icon = Icons.Default.Check,
                    enabled = draftPins.isNotEmpty(),
                    onClick = {
                        haptics.confirm()
                        onSavePins(draftPins)
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1.6f)
                        .testTag("quick_pins_save_btn")
                )
            }
        }
    }
}

internal fun pinnedToolIcon(tool: PinnedToolKey): ImageVector = when (tool) {
    PinnedToolKey.RECORD -> Icons.Default.Mic
    PinnedToolKey.SOUNDSCAPE -> Icons.Default.GraphicEq
    PinnedToolKey.TUNER -> Icons.Rounded.Speed
    PinnedToolKey.MIXER -> Icons.Default.Tune
    PinnedToolKey.DUCK -> Icons.Default.RecordVoiceOver
    PinnedToolKey.SAMPLE -> Icons.Default.PlayCircleOutline
}
