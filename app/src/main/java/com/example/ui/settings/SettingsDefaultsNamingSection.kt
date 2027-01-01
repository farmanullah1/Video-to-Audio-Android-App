package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.OutputFormat
import com.example.domain.Preset
import com.example.engine.CapabilityProber
import com.example.engine.EngineRouter
import com.example.naming.NamingEngine
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsDefaultsCard(
    defaultPreset: Preset,
    defaultFormat: OutputFormat,
    haptic: HapticFeedback,
    onDefaultPresetChange: (Preset) -> Unit,
    onDefaultFormatChange: (OutputFormat) -> Unit
) {
    val c = Studio.colors
    GroupedCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(imageVector = Icons.Default.Tune, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                Text(text = Studio.formatSectionLabel("DEFAULT CONVERSION PRESET"), style = Studio.type.sectionLabel, color = c.labelSecondary)
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Preset.entries.forEach { p ->
                    val active = p == defaultPreset
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (active) c.accent else c.surfaceElevated)
                            .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDefaultPresetChange(p)
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("settings_preset_${p.name}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = p.label,
                            style = StudioType.caption,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) Studio.onAccent else c.label
                        )
                    }
                }
            }

            Hairline()

            Text(text = Studio.formatSectionLabel("DEFAULT OUTPUT FORMAT"), style = Studio.type.sectionLabel, color = c.labelSecondary)

            val capsForFormats = remember { CapabilityProber.probe() }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutputFormat.entries.forEach { fmt ->
                    val active = fmt == defaultFormat
                    val isFallback = EngineRouter.isFallbackToM4a(fmt, capsForFormats)
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (active) c.accent else c.surfaceElevated)
                            .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDefaultFormatChange(fmt)
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("settings_format_${fmt.name}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isFallback) "${fmt.label}*" else fmt.label,
                            style = StudioType.caption,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) Studio.onAccent else c.label
                        )
                    }
                }
            }
            if (EngineRouter.isFallbackToM4a(defaultFormat, capsForFormats)) {
                Text(
                    text = "*Device lacks native ${defaultFormat.name} encoder — automatically saves M4A (AAC).",
                    style = StudioType.caption,
                    color = c.warning
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsNamingCard(
    templateField: TextFieldValue,
    defaultFormat: OutputFormat,
    namingPreview: String,
    haptic: HapticFeedback,
    onTemplateFieldChange: (TextFieldValue) -> Unit,
    onNamingTemplateChange: (String) -> Unit
) {
    val c = Studio.colors
    val namingTokens = remember {
        listOf(
            "{title}",
            "{artist}",
            "{source_name_clean}",
            "{date}",
            "{format}",
            "{sequence}"
        )
    }
    val previewExt = defaultFormat.ext.ifBlank { "m4a" }
    GroupedCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = Studio.formatSectionLabel("FILE NAMING TEMPLATE"), style = Studio.type.sectionLabel, color = c.labelSecondary)
                if (templateField.text != NamingEngine.DEFAULT_TEMPLATE) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val def = NamingEngine.DEFAULT_TEMPLATE
                                onTemplateFieldChange(TextFieldValue(def, TextRange(def.length)))
                                onNamingTemplateChange(def)
                            }
                            .padding(horizontal = 8.dp)
                            .testTag("naming_token_reset"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.RestartAlt,
                            contentDescription = "Reset naming template",
                            tint = c.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Default",
                            style = StudioType.caption,
                            fontWeight = FontWeight.SemiBold,
                            color = c.accent
                        )
                    }
                }
            }

            OutlinedTextField(
                value = templateField,
                onValueChange = { updated ->
                    onTemplateFieldChange(updated)
                    onNamingTemplateChange(updated.text)
                },
                label = { Text("Template Pattern") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("naming_template_input"),
                colors = studioTextFieldColors()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surfaceHighlight)
                    .border(0.75.dp, c.separator, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Preview",
                    style = StudioType.caption,
                    fontWeight = FontWeight.SemiBold,
                    color = c.labelSecondary
                )
                Text(
                    text = "$namingPreview.$previewExt",
                    style = StudioType.mono,
                    color = c.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = "Tap a token to insert at cursor",
                style = StudioType.caption,
                color = c.labelSecondary
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                namingTokens.forEach { token ->
                    val cleanTagId = token.trim('{', '}')
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(c.surfaceElevated)
                            .border(0.75.dp, c.separator, Studio.pill)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val updated = insertNamingToken(templateField, token)
                                onTemplateFieldChange(updated)
                                onNamingTemplateChange(updated.text)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("naming_token_$cleanTagId"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = token,
                            style = StudioType.mono,
                            color = c.label,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

private fun insertNamingToken(current: TextFieldValue, token: String): TextFieldValue {
    val text = current.text
    val start = current.selection.start.coerceIn(0, text.length)
    val end = current.selection.end.coerceIn(0, text.length)
    val minIdx = minOf(start, end)
    val maxIdx = maxOf(start, end)

    val before = text.substring(0, minIdx)
    val after = text.substring(maxIdx)

    val needsLeadingUnderscore = before.isNotEmpty() && !before.endsWith("_") && !before.endsWith("-") && !before.endsWith(" ")
    val needsTrailingUnderscore = after.isNotEmpty() && !after.startsWith("_") && !after.startsWith("-") && !after.startsWith(" ")

    val insertion = buildString {
        if (needsLeadingUnderscore) append('_')
        append(token)
        if (needsTrailingUnderscore) append('_')
    }
    val newText = before + insertion + after
    val newCursor = before.length + insertion.length - (if (needsTrailingUnderscore) 1 else 0)
    return TextFieldValue(
        text = newText,
        selection = TextRange(newCursor.coerceIn(0, newText.length))
    )
}
