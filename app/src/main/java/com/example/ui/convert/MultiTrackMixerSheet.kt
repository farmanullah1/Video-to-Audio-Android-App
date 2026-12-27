package com.example.ui.convert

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import android.media.MediaPlayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.MultiTrackMixDraft
import com.example.data.MultiTrackMixDraftStore
import com.example.domain.OutputFormat
import com.example.dsp.MixLane
import com.example.dsp.MixLaneRole
import com.example.dsp.MultiTrackMixEngine
import com.example.dsp.MultiTrackMixMath
import com.example.dsp.MultiTrackMixSpec
import com.example.dsp.VoiceoverDuckingResult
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MultiTrackMixerSheet(
    libraryRecords: List<AudioEntity>,
    initialVoiceRecord: AudioEntity? = null,
    onMixComplete: (title: String, result: VoiceoverDuckingResult) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val lanes = remember(initialVoiceRecord?.id) {
        mutableStateListOf<MixLane>().apply {
            val primary = initialVoiceRecord ?: libraryRecords.firstOrNull()
            primary?.let { r ->
                add(
                    MixLane(
                        id = UUID.randomUUID().toString(),
                        title = r.title,
                        filePath = r.filePath,
                        durationMs = r.durationMs,
                        role = MixLaneRole.VOICE,
                        volumeDb = 0f
                    )
                )
            }
            val secondary = libraryRecords.firstOrNull { it.id != primary?.id }
            secondary?.let { r ->
                add(
                    MixLane(
                        id = UUID.randomUUID().toString(),
                        title = r.title,
                        filePath = r.filePath,
                        durationMs = r.durationMs,
                        role = MixLaneRole.MUSIC,
                        volumeDb = -6f,
                        loop = true,
                        duckAgainstVoice = true
                    )
                )
            }
        }
    }

    var mixTitle by remember { mutableStateOf("Studio Mix ${System.currentTimeMillis() % 1000}") }
    var format by remember { mutableStateOf(OutputFormat.M4A) }
    var masterGainDb by remember { mutableFloatStateOf(0f) }
    var isRendering by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var renderJob by remember { mutableStateOf<Job?>(null) }
    var showAddMenu by remember { mutableStateOf(false) }
    var drafts by remember { mutableStateOf<List<MultiTrackMixDraft>>(emptyList()) }
    var draftStatusNote by remember { mutableStateOf<String?>(null) }
    var isPreviewing by remember { mutableStateOf(false) }
    var isBuildingPreview by remember { mutableStateOf(false) }
    var previewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    val waveformsByPath = remember(libraryRecords) {
        libraryRecords.associate { it.filePath to it.waveformList }
    }

    fun stopPreview() {
        runCatching { previewPlayer?.stop() }
        runCatching { previewPlayer?.release() }
        previewPlayer = null
        isPreviewing = false
    }

    DisposableEffect(Unit) {
        onDispose {
            renderJob?.cancel()
            stopPreview()
        }
    }

    LaunchedEffect(Unit) {
        drafts = withContext(Dispatchers.IO) { MultiTrackMixDraftStore.listDrafts(context) }
    }

    val totalEstMs = remember(lanes.toList()) { MultiTrackMixMath.estimateTotalDurationMs(lanes) }

    ModalBottomSheet(
        onDismissRequest = {
            renderJob?.cancel()
            onDismiss()
        },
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
                .testTag("multi_track_mixer_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Multi-Track Mixer", style = StudioType.title, color = c.label)
                    Text(
                        text = "${lanes.size}/4 lanes • Est. ${AudioRepository.formatDuration(totalEstMs)}",
                        style = StudioType.caption,
                        color = c.labelSecondary
                    )
                }
                IconButton(
                    onClick = {
                        renderJob?.cancel()
                        onDismiss()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close mixer", tint = c.labelSecondary)
                }
            }

            OutlinedTextField(
                value = mixTitle,
                onValueChange = { mixTitle = it },
                label = { Text("Mix Title") },
                singleLine = true,
                colors = studioTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

            MixerDraftsBar(
                drafts = drafts,
                canSave = lanes.isNotEmpty(),
                onSaveDraft = {
                    val draft = MultiTrackMixDraft(
                        id = UUID.randomUUID().toString(),
                        name = mixTitle.trim().ifBlank { "Studio Mix" },
                        updatedAtMs = System.currentTimeMillis(),
                        masterGainDb = masterGainDb,
                        outputFormat = format,
                        lanes = lanes.toList()
                    )
                    scope.launch {
                        drafts = withContext(Dispatchers.IO) {
                            MultiTrackMixDraftStore.saveDraft(context, draft)
                        }
                        draftStatusNote = "Saved draft \"${draft.name}\""
                    }
                },
                onLoadDraft = { draft ->
                    mixTitle = draft.name
                    masterGainDb = draft.masterGainDb
                    format = draft.outputFormat
                    lanes.clear()
                    lanes.addAll(draft.lanes)
                    draftStatusNote = "Loaded draft \"${draft.name}\""
                },
                onDeleteDraft = { draft ->
                    scope.launch {
                        drafts = withContext(Dispatchers.IO) {
                            MultiTrackMixDraftStore.deleteDraft(context, draft.id)
                        }
                        draftStatusNote = "Deleted draft \"${draft.name}\""
                    }
                }
            )
            draftStatusNote?.let { note ->
                Text(text = note, style = StudioType.caption, color = c.accent)
            }

            // Visual multi-track timeline overview with real track waveforms
            MixerTimelineOverviewCard(
                lanes = lanes.toList(),
                totalEstMs = totalEstMs,
                waveformsByPath = waveformsByPath
            )

            // Pre-render master loudness & peak safety estimate
            val activeMixLanes = MultiTrackMixMath.activeLanes(lanes)
            if (activeMixLanes.isNotEmpty()) {
                val estLinearSum = activeMixLanes.sumOf { lane ->
                    val gain = Math.pow(10.0, (lane.clampedVolumeDb + masterGainDb) / 20.0)
                    val duckFactor = if (lane.role != MixLaneRole.VOICE && lane.duckAgainstVoice) 0.45 else 1.0
                    gain * duckFactor
                }
                val estPeakDb = (20.0 * kotlin.math.log10(estLinearSum.coerceAtLeast(0.01))).coerceIn(-40.0, 12.0)
                val hotRisk = estPeakDb > -0.5
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (hotRisk) c.danger.copy(alpha = 0.12f) else c.accentSoft)
                        .border(0.75.dp, if (hotRisk) c.danger.copy(alpha = 0.4f) else c.accent.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("mixer_loudness_estimate"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (hotRisk) "Headroom warning: lower gain" else "Mix headroom OK",
                        style = StudioType.caption,
                        color = if (hotRisk) c.danger else c.label
                    )
                    Text(
                        text = "Est. ${"%+.1f".format(estPeakDb)} dB peak",
                        style = StudioType.mono,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (hotRisk) c.danger else c.accent
                    )
                }
            }

            // Live audition preview toggle
            SecondaryButton(
                text = when {
                    isPreviewing -> "Stop Audition Preview"
                    isBuildingPreview -> "Rendering Preview..."
                    else -> "Audition Mix Preview"
                },
                icon = if (isPreviewing) Icons.Default.Stop else Icons.Default.PlayArrow,
                enabled = !isRendering && !isBuildingPreview && MultiTrackMixMath.activeLanes(lanes).isNotEmpty(),
                onClick = {
                    if (isPreviewing) {
                        stopPreview()
                    } else {
                        errorMessage = null
                        isBuildingPreview = true
                        val previewFile = File(context.cacheDir, "mixer_audition_preview.wav")
                        val spec = MultiTrackMixSpec(
                            lanes = lanes.toList(),
                            outFile = previewFile,
                            outputFormat = OutputFormat.WAV,
                            masterGainDb = masterGainDb
                        )
                        scope.launch {
                            val res = MultiTrackMixEngine.renderMix(context, spec) { _, _ -> }
                            isBuildingPreview = false
                            res.onSuccess {
                                stopPreview()
                                val mp = MediaPlayer()
                                runCatching {
                                    mp.setDataSource(previewFile.absolutePath)
                                    mp.setOnCompletionListener { stopPreview() }
                                    mp.prepare()
                                    mp.start()
                                    previewPlayer = mp
                                    isPreviewing = true
                                }.onFailure {
                                    runCatching { mp.release() }
                                    errorMessage = "Could not play audition preview."
                                }
                            }.onFailure { err ->
                                errorMessage = err.message ?: "Unable to render preview."
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("mixer_preview_btn")
            )

            // Lane cards
            lanes.forEachIndexed { idx, lane ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.surfaceElevated)
                        .border(0.75.dp, c.glassStroke, RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(lane.title, style = StudioType.footnote, fontWeight = FontWeight.SemiBold, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(AudioRepository.formatDuration(lane.durationMs), style = StudioType.mono, fontSize = 11.sp, color = c.labelSecondary)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (lanes.size > 1) {
                                IconButton(
                                    onClick = {
                                        if (idx > 0) {
                                            val item = lanes.removeAt(idx)
                                            lanes.add(idx - 1, item)
                                        }
                                    },
                                    enabled = idx > 0,
                                    modifier = Modifier.size(48.dp).testTag("mixer_lane_up_$idx")
                                ) {
                                    Icon(
                                        Icons.Default.ArrowUpward,
                                        contentDescription = "Move lane up",
                                        tint = if (idx > 0) c.labelSecondary else c.labelTertiary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (idx < lanes.lastIndex) {
                                            val item = lanes.removeAt(idx)
                                            lanes.add(idx + 1, item)
                                        }
                                    },
                                    enabled = idx < lanes.lastIndex,
                                    modifier = Modifier.size(48.dp).testTag("mixer_lane_down_$idx")
                                ) {
                                    Icon(
                                        Icons.Default.ArrowDownward,
                                        contentDescription = "Move lane down",
                                        tint = if (idx < lanes.lastIndex) c.labelSecondary else c.labelTertiary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            StudioFilterChip(
                                label = "M",
                                selected = lane.muted,
                                onClick = { lanes[idx] = lane.copy(muted = !lane.muted) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                            StudioFilterChip(
                                label = "S",
                                selected = lane.solo,
                                onClick = { lanes[idx] = lane.copy(solo = !lane.solo) },
                                modifier = Modifier.heightIn(min = 48.dp).padding(start = 4.dp)
                            )
                            IconButton(
                                onClick = { lanes.removeAt(idx) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove lane ${lane.title}", tint = c.danger, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        MixLaneRole.entries.forEach { role ->
                            StudioFilterChip(
                                label = role.label,
                                selected = lane.role == role,
                                onClick = { lanes[idx] = lane.copy(role = role) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }

                    // Volume & Pan sliders
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Volume", style = StudioType.caption, color = c.labelSecondary)
                        Text("${if (lane.clampedVolumeDb >= 0) "+" else ""}${lane.clampedVolumeDb.roundToInt()} dB", style = StudioType.mono, fontSize = 11.sp, color = c.accent)
                    }
                    Slider(
                        value = lane.clampedVolumeDb,
                        onValueChange = { lanes[idx] = lane.copy(volumeDb = it) },
                        valueRange = -24f..12f,
                        colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Pan (${if (lane.clampedPan < -0.08f) "L" else if (lane.clampedPan > 0.08f) "R" else "C"})", style = StudioType.caption, color = c.labelSecondary)
                        Text("Offset ${"%.1f".format(lane.clampedOffsetMs / 1000f)}s", style = StudioType.mono, fontSize = 11.sp, color = c.labelSecondary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Slider(
                            value = lane.clampedPan,
                            onValueChange = { lanes[idx] = lane.copy(pan = it) },
                            valueRange = -1f..1f,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
                        )
                        Slider(
                            value = (lane.clampedOffsetMs / 1000f).coerceIn(0f, 60f),
                            onValueChange = { lanes[idx] = lane.copy(offsetMs = (it * 1000f).toLong()) },
                            valueRange = 0f..60f,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(thumbColor = c.thirdParty, activeTrackColor = c.thirdParty)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Fine Nudge:", style = StudioType.caption, color = c.labelSecondary)
                        StudioFilterChip(
                            label = "−0.1s",
                            selected = false,
                            onClick = {
                                lanes[idx] = lane.copy(offsetMs = (lane.clampedOffsetMs - 100L).coerceAtLeast(0L))
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("mixer_offset_minus_$idx")
                        )
                        StudioFilterChip(
                            label = "+0.1s",
                            selected = false,
                            onClick = {
                                lanes[idx] = lane.copy(offsetMs = (lane.clampedOffsetMs + 100L).coerceAtMost(60_000L))
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("mixer_offset_plus_$idx")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Loop Track", style = StudioType.caption, color = c.label)
                        StudioSwitch(checked = lane.loop, onCheckedChange = { lanes[idx] = lane.copy(loop = it) })
                    }
                    if (lane.role != MixLaneRole.VOICE) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Auto-Duck Under Voice", style = StudioType.caption, color = c.label)
                            StudioSwitch(checked = lane.duckAgainstVoice, onCheckedChange = { lanes[idx] = lane.copy(duckAgainstVoice = it) })
                        }
                    }
                }
            }

            // Add lane button
            if (lanes.size < 4 && libraryRecords.isNotEmpty()) {
                Box {
                    SecondaryButton(
                        text = "Add Audio Lane (${lanes.size}/4)",
                        icon = Icons.Default.Add,
                        onClick = { showAddMenu = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                    DropdownMenu(expanded = showAddMenu, onDismissRequest = { showAddMenu = false }) {
                        libraryRecords.take(20).forEach { rec ->
                            DropdownMenuItem(
                                text = { Text("${rec.title} (${AudioRepository.formatDuration(rec.durationMs)})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                onClick = {
                                    showAddMenu = false
                                    lanes.add(
                                        MixLane(
                                            id = UUID.randomUUID().toString(),
                                            title = rec.title,
                                            filePath = rec.filePath,
                                            durationMs = rec.durationMs,
                                            role = MixLaneRole.SFX
                                        )
                                    )
                                }
                            )
                        }
                    }
                }
            }

            Hairline()

            // Master gain + format
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Master Output Gain", style = StudioType.footnote, color = c.label)
                Text("${if (masterGainDb >= 0) "+" else ""}${masterGainDb.roundToInt()} dB", style = StudioType.mono, fontSize = 12.sp, color = c.accent)
            }
            Slider(
                value = masterGainDb,
                onValueChange = { masterGainDb = it },
                valueRange = -12f..6f,
                colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(OutputFormat.M4A, OutputFormat.WAV).forEach { fmt ->
                    StudioFilterChip(
                        label = fmt.label,
                        selected = format == fmt,
                        onClick = { format = fmt },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            errorMessage?.let {
                Text(it, style = StudioType.caption, color = c.danger)
            }

            if (isRendering) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioProgress(progress)
                    Text(statusText, style = StudioType.caption, color = c.labelSecondary)
                    SecondaryButton(
                        text = "Cancel Bounce",
                        onClick = {
                            renderJob?.cancel()
                            isRendering = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                PrimaryButton(
                    text = "Bounce Mix to Library",
                    icon = Icons.Default.GraphicEq,
                    enabled = lanes.isNotEmpty() && MultiTrackMixMath.activeLanes(lanes).isNotEmpty(),
                    onClick = {
                        errorMessage = null
                        isRendering = true
                        progress = 0.02f
                        statusText = "Preparing lanes..."
                        val ext = if (format == OutputFormat.WAV) "wav" else "m4a"
                        val outDir = File(context.filesDir, "audio").apply { mkdirs() }
                        val safeName = mixTitle.replace(Regex("""[^\w.-]"""), "_").ifBlank { "studio_mix" }
                        val outFile = File(outDir, "${safeName}_${System.currentTimeMillis()}.$ext")
                        val spec = MultiTrackMixSpec(
                            lanes = lanes.toList(),
                            outFile = outFile,
                            outputFormat = format,
                            masterGainDb = masterGainDb
                        )
                        renderJob = scope.launch {
                            val res = MultiTrackMixEngine.renderMix(context, spec) { p, msg ->
                                progress = p
                                statusText = msg
                            }
                            isRendering = false
                            res.onSuccess { result ->
                                onMixComplete(mixTitle.ifBlank { "Studio Mix" }, result)
                            }.onFailure { err ->
                                errorMessage = err.message ?: "Unable to bounce mix."
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("bounce_mix_button")
                )
            }
        }
    }
}
