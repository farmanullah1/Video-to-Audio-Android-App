package com.example.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AudioEntity
import com.example.domain.QuoteCardAspect
import com.example.domain.QuoteCardTheme
import com.example.export.QuoteCardRenderer
import com.example.text.LrcCodec
import com.example.text.SrtCodec
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuoteCardExportSheet(
    record: AudioEntity,
    onExportedAndShare: (File, QuoteCardTheme, QuoteCardAspect) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val defaultExcerpt = remember(record.id, record.lyricsText, record.transcriptText) {
        val fromLyrics = LrcCodec.parse(record.lyricsText).firstOrNull { it.text.isNotBlank() }?.text
        val fromTranscript = SrtCodec.parse(record.transcriptText).firstOrNull { it.text.isNotBlank() }?.text
        (fromLyrics ?: fromTranscript ?: record.title).replace('\n', ' ').trim().take(180)
    }

    var quoteText by remember(record.id) { mutableStateOf(defaultExcerpt) }
    var selectedTheme by remember { mutableStateOf(QuoteCardTheme.AMBER_GLASS) }
    var selectedAspect by remember { mutableStateOf(QuoteCardAspect.SQUARE_1_1) }
    var isExporting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column {
                Text(
                    text = "Quote Card Maker",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Turn a lyric or transcript highlight into a crisp editorial PNG.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Live Preview Card
            val previewRatio = if (selectedAspect == QuoteCardAspect.SQUARE_1_1) 1f else 0.72f
            Box(
                modifier = Modifier
                    .fillMaxWidth(if (selectedAspect == QuoteCardAspect.SQUARE_1_1) 0.86f else 0.64f)
                    .aspectRatio(previewRatio)
                    .align(Alignment.CenterHorizontally)
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(selectedTheme.bgTopArgb), Color(selectedTheme.bgBottomArgb))
                        )
                    )
                    .border(
                        width = 1.dp,
                        color = Color(selectedTheme.accentArgb).copy(alpha = 0.5f),
                        shape = RoundedCornerShape(22.dp)
                    )
                    .padding(20.dp)
                    .testTag("quote_card_preview")
            ) {
                Column(
                    modifier = Modifier.align(Alignment.CenterStart),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "“",
                        color = Color(selectedTheme.accentArgb),
                        fontSize = 40.sp,
                        fontFamily = FontFamily.Serif,
                        lineHeight = 36.sp
                    )
                    Text(
                        text = quoteText.ifBlank { "Pure sound, crafted on-device." },
                        color = Color(selectedTheme.textArgb),
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = FontFamily.Serif,
                        fontStyle = FontStyle.Normal,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(modifier = Modifier.align(Alignment.BottomStart)) {
                    Text(
                        text = record.title,
                        color = Color(selectedTheme.textArgb),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = record.artist.ifBlank { "AuraExtract Studio" },
                        color = Color(selectedTheme.metaArgb),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            OutlinedTextField(
                value = quoteText,
                onValueChange = { quoteText = it.take(220) },
                label = { Text("Quote text") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quote_card_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuoteCardAspect.entries.forEach { aspect ->
                    FilterChip(
                        selected = selectedAspect == aspect,
                        onClick = { selectedAspect = aspect },
                        label = { Text(aspect.label) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("quote_aspect_${aspect.name.lowercase()}")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuoteCardTheme.entries.forEach { theme ->
                    val isSelected = theme == selectedTheme
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("quote_theme_${theme.name.lowercase()}")
                            .clickable { selectedTheme = theme },
                        shape = RoundedCornerShape(12.dp),
                        color = Color(theme.bgTopArgb),
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else Color(theme.accentArgb).copy(alpha = 0.45f)
                        )
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
                            Text(
                                text = theme.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(theme.textArgb)
                            )
                        }
                    }
                }
            }

            if (errorMessage != null) {
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    if (isExporting) return@Button
                    isExporting = true
                    errorMessage = null
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            QuoteCardRenderer.renderToPng(
                                context = context,
                                quoteText = quoteText,
                                trackTitle = record.title,
                                artistName = record.artist.ifBlank { "AuraExtract Studio" },
                                theme = selectedTheme,
                                aspect = selectedAspect
                            )
                        }
                        isExporting = false
                        result.onSuccess { file ->
                            onExportedAndShare(file, selectedTheme, selectedAspect)
                        }.onFailure { err ->
                            errorMessage = err.message ?: "Could not render Quote Card PNG."
                        }
                    }
                },
                enabled = !isExporting,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("quote_card_export_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                if (isExporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(Icons.Rounded.Share, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Export & Share PNG")
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
