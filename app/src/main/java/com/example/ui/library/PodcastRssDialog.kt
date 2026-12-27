package com.example.ui.library

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.export.PodcastRssExporter
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Editable Podcast RSS 2.0 + iTunes XML feed dialog with both Share and SAF `.xml` file export.
 */
@Composable
fun PodcastRssDialog(
    initialTitle: String,
    initialAuthor: String,
    episodes: List<AudioEntity>,
    onShareIntent: (Intent) -> Unit,
    onResultMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var channelTitle by remember(initialTitle) { mutableStateOf(initialTitle.ifBlank { "My Studio Podcast" }) }
    var channelDescription by remember { mutableStateOf("Episodes produced on-device with Video to Audio Tool.") }
    var author by remember(initialAuthor) { mutableStateOf(initialAuthor.ifBlank { "Creator" }) }
    var baseUrl by remember { mutableStateOf("https://example.com/episodes/") }

    fun buildXml(): String = PodcastRssExporter.buildFeedXml(
        channelTitle = channelTitle,
        channelDescription = channelDescription,
        author = author,
        episodes = episodes,
        baseEnclosureUrl = baseUrl.ifBlank { "https://example.com/episodes/" }
    )

    val saveXmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/rss+xml")
    ) { uri ->
        if (uri != null) {
            val xml = buildXml()
            scope.launch(Dispatchers.IO) {
                val res = runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { os ->
                        os.write(xml.toByteArray(Charsets.UTF_8))
                    } ?: error("Could not open output file.")
                }
                withContext(Dispatchers.Main) {
                    res.onSuccess {
                        onResultMessage("Saved RSS XML (${episodes.size} episodes).")
                        onDismiss()
                    }.onFailure { err ->
                        onResultMessage("Save failed: ${err.localizedMessage ?: "Write error"}")
                    }
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceElevated,
        shape = Studio.cardShape,
        title = {
            Text(
                text = "Podcast RSS Feed (${episodes.size})",
                style = StudioType.title,
                color = c.label
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = channelTitle,
                    onValueChange = { channelTitle = it },
                    label = { Text("Feed Title") },
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("rss_title_input")
                )
                OutlinedTextField(
                    value = author,
                    onValueChange = { author = it },
                    label = { Text("Author / Host") },
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("rss_author_input")
                )
                OutlinedTextField(
                    value = channelDescription,
                    onValueChange = { channelDescription = it },
                    label = { Text("Show Description") },
                    minLines = 2,
                    maxLines = 4,
                    colors = studioTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("rss_desc_input")
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base Episode URL") },
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("rss_base_url_input")
                )
                Text(
                    text = "Includes RSS 2.0 + iTunes durations, MIME types, and GUIDs for all ${episodes.size} episode${if (episodes.size == 1) "" else "s"}.",
                    style = StudioType.caption,
                    color = c.labelSecondary
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = {
                        val safeName = channelTitle.replace(Regex("""[^\w.-]"""), "_").ifBlank { "podcast" }
                        saveXmlLauncher.launch("${safeName}_feed.xml")
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("rss_save_file_btn")
                ) {
                    Text("Save .XML", color = c.accent)
                }
                TextButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/xml"
                            putExtra(Intent.EXTRA_SUBJECT, "$channelTitle RSS Feed")
                            putExtra(Intent.EXTRA_TEXT, buildXml())
                        }
                        onShareIntent(intent)
                        onDismiss()
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("rss_share_btn")
                ) {
                    Text("Share", color = c.accent)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel", color = c.labelSecondary)
            }
        }
    )
}
