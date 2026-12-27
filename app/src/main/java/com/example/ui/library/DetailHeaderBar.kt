package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.ui.components.AnimatedPlayingEqualizerBars
import com.example.ui.components.SleepTimerChip
import com.example.ui.components.StudioFilterChip
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

/**
 * Sticky header bar for [AudioDetailScreen] containing navigation, title, quick controls,
 * scrollable detail tab chips, and the undo/redo bar.
 */
@Composable
internal fun DetailHeaderBar(
    record: AudioEntity,
    isPlaying: Boolean,
    showBackButton: Boolean,
    sleepTimerRemainingSeconds: Long?,
    activeTab: DetailTab,
    headerBackdrop: Color,
    showEditBar: Boolean,
    canUndo: Boolean,
    undoLabel: String?,
    canRedo: Boolean,
    onBack: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onToggleFavorite: (Boolean) -> Unit,
    onSelectTab: (DetailTab) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(headerBackdrop)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Studio.topHeaderSpacing, start = 8.dp, end = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (showBackButton) {
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBack()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("detail_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = c.label
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(12.dp))
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (showBackButton) Arrangement.Center else Arrangement.Start
            ) {
                if (isPlaying) {
                    AnimatedPlayingEqualizerBars(
                        isPlaying = true,
                        tint = c.accent,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(width = 14.dp, height = 14.dp)
                            .testTag("detail_playing_bars")
                    )
                }
                Text(
                    text = record.title,
                    style = StudioType.headline,
                    color = c.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = if (showBackButton) TextAlign.Center else TextAlign.Start
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (sleepTimerRemainingSeconds != null && sleepTimerRemainingSeconds > 0L) {
                    SleepTimerChip(
                        remainingSeconds = sleepTimerRemainingSeconds,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenSleepTimer()
                        },
                        modifier = Modifier.testTag("active_sleep_timer_chip")
                    )
                } else {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenSleepTimer()
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bedtime,
                            contentDescription = "Sleep Timer",
                            tint = c.labelSecondary
                        )
                    }
                }
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenEqualizer()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Equalizer",
                        tint = c.accent
                    )
                }
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleFavorite(!record.favorite)
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (record.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = if (record.favorite) "Remove from Favorites" else "Add to Favorites",
                        tint = if (record.favorite) c.danger else c.labelSecondary
                    )
                }
            }
        }

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            contentPadding = PaddingValues(horizontal = Studio.screenPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(DetailTab.entries, key = { it.name }) { tab ->
                StudioFilterChip(
                    label = tab.label,
                    selected = tab == activeTab,
                    onClick = { onSelectTab(tab) },
                    modifier = Modifier.testTag("detail_tab_${tab.name.lowercase()}")
                )
            }
        }

        if (showEditBar) {
            AudioDetailEditBar(
                canUndo = canUndo,
                undoLabel = undoLabel,
                canRedo = canRedo,
                onUndo = onUndo,
                onRedo = onRedo
            )
        }
    }
}
