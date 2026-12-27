package com.example.ui.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.dsp.ChapterMarker
import com.example.export.TrackSpecReportExporter
import com.example.text.CueTimingMath
import com.example.ui.components.GroupedCard
import com.example.ui.components.SecondaryButton
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Exports a shareable Markdown (.md) or standalone HTML (.html) mastering & spec summary card.
 */
@Composable
internal fun SpecReportExportCard(
    record: AudioEntity,
    chapters: List<ChapterMarker>,
    versionTag: String,
    note: String,
    onResultMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val safeName = CueTimingMath.sanitizeExportFileName(record.title, "track")

    val mdLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val md = TrackSpecReportExporter.buildMarkdown(record, chapters, versionTag, note)
                val ok = runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(md.toByteArray(Charsets.UTF_8)) } != null
                }.getOrDefault(false)
                withContext(Dispatchers.Main) {
                    onResultMessage(if (ok) "Saved Markdown spec report." else "Could not save spec report.")
                }
            }
        }
    }

    val htmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val html = TrackSpecReportExporter.buildHtml(record, chapters, versionTag, note)
                val ok = runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(html.toByteArray(Charsets.UTF_8)) } != null
                }.getOrDefault(false)
                withContext(Dispatchers.Main) {
                    onResultMessage(if (ok) "Saved HTML spec card." else "Could not save HTML spec card.")
                }
            }
        }
    }

    GroupedCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "MASTERING SPEC REPORT",
                style = StudioType.sectionLabel,
                color = c.labelSecondary
            )
            Text(
                text = "Save audio specs, loudness estimates, chapters, and notes as a shareable Markdown or styled HTML card.",
                style = StudioType.caption,
                color = c.labelSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SecondaryButton(
                    text = "Save .MD",
                    onClick = { mdLauncher.launch("${safeName}_spec.md") },
                    modifier = Modifier.weight(1f).testTag("export_spec_md_btn")
                )
                SecondaryButton(
                    text = "Save .HTML",
                    onClick = { htmlLauncher.launch("${safeName}_spec.html") },
                    modifier = Modifier.weight(1f).testTag("export_spec_html_btn")
                )
            }
        }
    }
}
