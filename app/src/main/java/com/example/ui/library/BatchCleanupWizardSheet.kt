package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.AiBatchMetadataAssistant
import com.example.data.AudioEntity
import com.example.domain.BatchCaseMode
import com.example.domain.BatchCleanupPreviewItem
import com.example.domain.BatchCleanupRuleSet
import com.example.domain.BatchMetadataEngine
import com.example.ui.components.Hairline
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.SheetDragHandle
import com.example.ui.components.StudioFilterChip
import com.example.ui.components.StudioProgress
import com.example.ui.components.StudioSwitch
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.LocalReduceTransparency
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BatchCleanupWizardSheet(
    records: List<AudioEntity>,
    onApplyUpdates: (List<BatchCleanupPreviewItem>) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val fieldColors = studioTextFieldColors()

    var step by remember { mutableIntStateOf(0) } // 0 = Rules, 1 = Preview
    var rules by remember { mutableStateOf(BatchCleanupRuleSet()) }
    var aiSuggestions by remember { mutableStateOf<List<BatchCleanupPreviewItem>?>(null) }
    var isAiBusy by remember { mutableStateOf(false) }
    var aiError by remember { mutableStateOf<String?>(null) }

    val rulePreview = remember(records, rules) { BatchMetadataEngine.buildPreview(records, rules) }
    val activePreview = aiSuggestions ?: rulePreview
    val changedCount = activePreview.count { it.hasChanged }
    val collisionCount = activePreview.count { it.hasCollision }
    val regexError = rulePreview.firstOrNull()?.regexError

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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Studio.screenPadding)
                .padding(bottom = 32.dp)
                .testTag("batch_cleanup_wizard_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Batch Rename & Tag Wizard", style = StudioType.title, color = c.label)
                    Text(
                        text = "${records.size} selected tracks • Step ${step + 1} of 2",
                        style = StudioType.caption,
                        color = c.labelSecondary
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close wizard", tint = c.labelSecondary)
                }
            }

            if (step == 0) {
                OutlinedTextField(
                    value = rules.patternTemplate,
                    onValueChange = {
                        aiSuggestions = null
                        rules = rules.copy(patternTemplate = it)
                    },
                    label = { Text("Rename Pattern") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BatchMetadataEngine.AVAILABLE_TOKENS.forEach { (token, label) ->
                        StudioFilterChip(
                            label = "$label $token",
                            selected = false,
                            onClick = {
                                aiSuggestions = null
                                rules = rules.copy(patternTemplate = "${rules.patternTemplate} $token".trim())
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                // v23 Quick Rename Presets
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val numberedActive = rules.patternTemplate.startsWith("{index}")
                    StudioFilterChip(
                        label = "01 - Number",
                        selected = numberedActive,
                        onClick = {
                            aiSuggestions = null
                            val digits = if (records.size >= 100) 3 else 2
                            rules = rules.copy(
                                patternTemplate = if (numberedActive) "{title}" else "{index} - {title}",
                                padDigits = digits
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("batch_preset_number")
                    )
                    StudioFilterChip(
                        label = "Strip [Tags]",
                        selected = rules.stripBracketedTags,
                        onClick = {
                            aiSuggestions = null
                            rules = rules.copy(stripBracketedTags = !rules.stripBracketedTags)
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("batch_preset_strip_tags")
                    )
                    StudioFilterChip(
                        label = "Clean All",
                        selected = numberedActive && rules.stripBracketedTags && rules.stripUnderscoresAndDots,
                        onClick = {
                            aiSuggestions = null
                            val digits = if (records.size >= 100) 3 else 2
                            rules = rules.copy(
                                patternTemplate = "{index} - {title}",
                                padDigits = digits,
                                stripBracketedTags = true,
                                stripUnderscoresAndDots = true
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("batch_preset_clean_all")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = rules.findText,
                        onValueChange = { aiSuggestions = null; rules = rules.copy(findText = it) },
                        label = { Text("Find") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = rules.replaceText,
                        onValueChange = { aiSuggestions = null; rules = rules.copy(replaceText = it) },
                        label = { Text("Replace") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (regexError != null) {
                    Text("Regex error: $regexError", style = StudioType.caption, color = c.danger)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Use Regex", style = StudioType.footnote, color = c.label)
                    StudioSwitch(checked = rules.useRegex, onCheckedChange = { aiSuggestions = null; rules = rules.copy(useRegex = it) })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Clean underscores & dots", style = StudioType.footnote, color = c.label)
                    StudioSwitch(checked = rules.stripUnderscoresAndDots, onCheckedChange = { aiSuggestions = null; rules = rules.copy(stripUnderscoresAndDots = it) })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Strip [brackets] & (tags)", style = StudioType.footnote, color = c.label)
                    StudioSwitch(checked = rules.stripBracketedTags, onCheckedChange = { aiSuggestions = null; rules = rules.copy(stripBracketedTags = it) })
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BatchCaseMode.entries.forEach { mode ->
                        StudioFilterChip(
                            label = mode.label,
                            selected = rules.caseMode == mode,
                            onClick = { aiSuggestions = null; rules = rules.copy(caseMode = mode) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Hairline()

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = rules.artistOverride,
                        onValueChange = { aiSuggestions = null; rules = rules.copy(artistOverride = it) },
                        label = { Text("Artist (optional)") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = rules.genreOverride,
                        onValueChange = { aiSuggestions = null; rules = rules.copy(genreOverride = it) },
                        label = { Text("Genre (optional)") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                }

                PrimaryButton(
                    text = "Preview Changes ($changedCount)",
                    enabled = regexError == null,
                    onClick = { step = 1 },
                    modifier = Modifier.fillMaxWidth().testTag("batch_wizard_preview_btn")
                )
            } else {
                // Step 2: Live Before -> After Preview + optional AI Suggest
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$changedCount updated" + if (collisionCount > 0) " • $collisionCount duplicate names" else "",
                        style = StudioType.caption,
                        color = if (collisionCount > 0) c.warning else c.accent,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (aiSuggestions != null) {
                        StudioFilterChip(
                            label = "Use Rules",
                            selected = false,
                            onClick = { aiSuggestions = null },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                SecondaryButton(
                    text = if (isAiBusy) "Asking AI..." else "AI Suggest Clean Tags (Metadata Only)",
                    icon = Icons.Default.AutoAwesome,
                    enabled = !isAiBusy,
                    onClick = {
                        isAiBusy = true
                        aiError = null
                        scope.launch {
                            val res = AiBatchMetadataAssistant.suggestCleanMetadata(records)
                            isAiBusy = false
                            res.onSuccess { items ->
                                val byId = items.associateBy { it.recordId }
                                aiSuggestions = records.map { r ->
                                    val s = byId[r.id]
                                    val nt = s?.title?.ifBlank { r.title } ?: r.title
                                    val na = s?.artist?.ifBlank { r.artist } ?: r.artist
                                    val ng = s?.genre?.ifBlank { r.genre } ?: r.genre
                                    BatchCleanupPreviewItem(
                                        recordId = r.id,
                                        oldTitle = r.title,
                                        newTitle = nt,
                                        newArtist = na,
                                        newAlbum = r.album,
                                        newGenre = ng,
                                        newCollection = r.collectionName,
                                        hasChanged = nt != r.title || na != r.artist || ng != r.genre,
                                        hasCollision = false
                                    )
                                }
                            }.onFailure { err ->
                                aiError = err.message ?: "AI metadata suggestion unavailable right now."
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("batch_wizard_ai_suggest_btn")
                )

                if (isAiBusy) StudioProgress(null)
                aiError?.let { Text(it, style = StudioType.caption, color = c.danger) }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    activePreview.take(40).forEach { item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.surfaceElevated)
                                .border(
                                    0.75.dp,
                                    if (item.hasCollision) c.warning.copy(alpha = 0.6f) else c.glassStroke,
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(item.oldTitle, style = StudioType.caption, color = c.labelTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "→ ${item.newTitle}",
                                style = StudioType.footnote,
                                fontWeight = if (item.hasChanged) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (item.hasCollision) c.warning else if (item.hasChanged) c.accent else c.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${item.newArtist} • ${item.newGenre}",
                                style = StudioType.mono,
                                fontSize = 10.sp,
                                color = c.labelSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    SecondaryButton(text = "Back", onClick = { step = 0 }, modifier = Modifier.weight(1f))
                    PrimaryButton(
                        text = "Apply ($changedCount)",
                        icon = Icons.Default.Check,
                        enabled = changedCount > 0,
                        onClick = { onApplyUpdates(activePreview.filter { it.hasChanged }) },
                        modifier = Modifier.weight(1.4f).testTag("batch_wizard_apply_btn")
                    )
                }
            }
        }
    }
}
