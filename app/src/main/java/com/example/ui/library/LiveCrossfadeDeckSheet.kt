package com.example.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.domain.CrossfadeCurve
import com.example.domain.CrossfadeDeckMath
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveCrossfadeDeckSheet(
    records: List<AudioEntity>,
    initialTrackA: AudioEntity?,
    initialTrackB: AudioEntity?,
    onPlayTrack: (AudioEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var trackA by remember(initialTrackA, records) {
        mutableStateOf(initialTrackA ?: records.firstOrNull())
    }
    var trackB by remember(initialTrackB, records) {
        mutableStateOf(
            initialTrackB
                ?: records.firstOrNull { it.id != trackA?.id }
                ?: records.firstOrNull()
        )
    }
    var crossfadePos by remember { mutableFloatStateOf(0.5f) }
    var curve by remember { mutableStateOf(CrossfadeCurve.EQUAL_POWER) }
    var menuAOpen by remember { mutableStateOf(false) }
    var menuBOpen by remember { mutableStateOf(false) }

    val gains = remember(crossfadePos, curve) {
        CrossfadeDeckMath.computeGains(crossfadePos, curve)
    }
    val tempoRatio = remember(trackA, trackB) {
        CrossfadeDeckMath.tempoRatioLabel(trackA?.durationMs ?: 0L, trackB?.durationMs ?: 0L)
    }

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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Live A/B Crossfader",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Compare transitions with dual level meters & curve control.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = tempoRatio,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (records.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Text(
                        text = "Extract or import at least two audio tracks to audition live crossfades.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DeckChannelCard(
                        deckTag = "DECK A",
                        record = trackA,
                        gainFraction = gains.gainA,
                        meterColor = Color(0xFFF5A623),
                        onPickClick = { menuAOpen = true },
                        onPlayClick = { trackA?.let(onPlayTrack) },
                        menuExpanded = menuAOpen,
                        onDismissMenu = { menuAOpen = false },
                        menuOptions = records,
                        onSelectRecord = {
                            trackA = it
                            menuAOpen = false
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("crossfade_deck_a")
                    )
                    DeckChannelCard(
                        deckTag = "DECK B",
                        record = trackB,
                        gainFraction = gains.gainB,
                        meterColor = Color(0xFF2EBD85),
                        onPickClick = { menuBOpen = true },
                        onPlayClick = { trackB?.let(onPlayTrack) },
                        menuExpanded = menuBOpen,
                        onDismissMenu = { menuBOpen = false },
                        menuOptions = records,
                        onSelectRecord = {
                            trackB = it
                            menuBOpen = false
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("crossfade_deck_b")
                    )
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "A ${(gains.gainA * 100f).roundToInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFF5A623)
                            )
                            Text(
                                text = curve.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "B ${(gains.gainB * 100f).roundToInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF2EBD85)
                            )
                        }

                        Slider(
                            value = crossfadePos,
                            onValueChange = { crossfadePos = it },
                            valueRange = 0f..1f,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("crossfade_fader_slider")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CrossfadeCurve.entries.forEach { opt ->
                                FilterChip(
                                    selected = curve == opt,
                                    onClick = { curve = opt },
                                    label = { Text(opt.label) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("crossfade_curve_${opt.name.lowercase()}")
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            OutlinedButton(
                                onClick = {
                                    val tmp = trackA
                                    trackA = trackB
                                    trackB = tmp
                                    crossfadePos = 1f - crossfadePos
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("crossfade_swap_button")
                            ) {
                                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Swap")
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        val dominant = if (gains.gainA >= gains.gainB) trackA else trackB
                        dominant?.let(onPlayTrack)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("crossfade_audition_dominant"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (gains.gainA >= gains.gainB) "Audition Deck A" else "Audition Deck B"
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun DeckChannelCard(
    deckTag: String,
    record: AudioEntity?,
    gainFraction: Float,
    meterColor: Color,
    onPickClick: () -> Unit,
    onPlayClick: () -> Unit,
    menuExpanded: Boolean,
    onDismissMenu: () -> Unit,
    menuOptions: List<AudioEntity>,
    onSelectRecord: (AudioEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, meterColor.copy(alpha = 0.25f + 0.55f * gainFraction))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = deckTag,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = meterColor
            )
            Box {
                OutlinedButton(
                    onClick = onPickClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = record?.title ?: "Select track",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = onDismissMenu
                ) {
                    menuOptions.take(12).forEach { item ->
                        DropdownMenuItem(
                            text = { Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            onClick = { onSelectRecord(item) }
                        )
                    }
                }
            }
            // Live gain meter bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(gainFraction.coerceIn(0.02f, 1f))
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(meterColor)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${(gainFraction * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onPlayClick,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Play $deckTag", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
