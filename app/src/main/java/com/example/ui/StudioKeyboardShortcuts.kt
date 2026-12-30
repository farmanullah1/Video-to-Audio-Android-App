package com.example.ui

import android.view.View
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.example.data.AudioEntity

/**
 * Hardware keyboard shortcuts for desktop, tablet, and ChromeOS playback control.
 */
internal fun handleStudioKeyboardShortcut(
    event: KeyEvent,
    localView: View,
    uiState: StudioUiState,
    libraryRecords: List<AudioEntity>,
    viewModel: ExtractionViewModel,
    onOpenCommandPalette: (() -> Unit)? = null
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val isTextInputFocused = localView.findFocus()?.onCheckIsTextEditor() == true
    val hasPrimaryMod = event.isCtrlPressed || event.isMetaPressed
    if (hasPrimaryMod && event.key == Key.K && onOpenCommandPalette != null) {
        onOpenCommandPalette()
        return true
    }
    if (hasPrimaryMod && event.key == Key.F) {
        viewModel.bumpLibrarySearchFocus()
        return true
    }
    if (isTextInputFocused || hasPrimaryMod) return false

    val activeTrack = uiState.currentlyPlayingRecord ?: uiState.selectedDetailRecord
    return when (event.key) {
        Key.Spacebar -> {
            val target = activeTrack ?: libraryRecords.firstOrNull()
            if (target != null) {
                viewModel.togglePlayRecord(target)
                true
            } else false
        }
        Key.DirectionLeft -> {
            if (event.isShiftPressed) {
                viewModel.skipToPrevious()
                true
            } else if (uiState.currentlyPlayingRecord != null) {
                viewModel.skipPlayback(-uiState.customizationConfig.clampedSkipIntervalSec * 1000L)
                true
            } else false
        }
        Key.DirectionRight -> {
            if (event.isShiftPressed) {
                viewModel.skipToNext()
                true
            } else if (uiState.currentlyPlayingRecord != null) {
                viewModel.skipPlayback(uiState.customizationConfig.clampedSkipIntervalSec * 1000L)
                true
            } else false
        }
        Key.L -> {
            if (activeTrack != null) {
                viewModel.toggleAbLoop()
                true
            } else false
        }
        Key.M -> {
            val playing = uiState.currentlyPlayingRecord
            if (playing != null) {
                viewModel.togglePlayRecord(playing)
                true
            } else false
        }
        else -> false
    }
}
