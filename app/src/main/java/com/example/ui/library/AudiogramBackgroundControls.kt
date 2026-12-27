package com.example.ui.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.export.AudiogramBackgroundHelper
import com.example.export.AudiogramBackgroundMode
import com.example.export.AudiogramStyleConfig
import com.example.ui.components.SecondaryButton
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
internal fun AudiogramBackgroundControls(
    backgroundMode: AudiogramBackgroundMode,
    backgroundImagePath: String?,
    blurRadius: Float,
    dimAlpha: Float,
    enabled: Boolean,
    onModeChange: (AudiogramBackgroundMode) -> Unit,
    onImagePathChange: (String?) -> Unit,
    onBlurRadiusChange: (Float) -> Unit,
    onDimAlphaChange: (Float) -> Unit
) {
    val c = Studio.colors
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val cached = AudiogramBackgroundHelper.copyPhotoToCache(context, uri)
                if (cached != null) {
                    onImagePathChange(cached)
                    onModeChange(AudiogramBackgroundMode.CUSTOM_PHOTO)
                }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(text = "BACKGROUND LAYER", style = StudioType.sectionLabel, color = c.labelSecondary)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AudiogramBackgroundMode.entries.forEach { mode ->
                val active = mode == backgroundMode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .background(if (active) c.accent else c.surfaceElevated)
                        .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                        .clickable(enabled = enabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onModeChange(mode)
                        }
                        .padding(horizontal = 8.dp)
                        .testTag("audiogram_bg_mode_${mode.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mode.label,
                        style = StudioType.caption,
                        fontWeight = FontWeight.SemiBold,
                        color = if (active) Studio.onAccent else c.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (backgroundMode == AudiogramBackgroundMode.CUSTOM_PHOTO) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SecondaryButton(
                    text = if (backgroundImagePath != null) "Change Photo" else "Choose Photo",
                    icon = Icons.Default.Image,
                    enabled = enabled,
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("audiogram_pick_photo_button")
                )
                if (backgroundImagePath != null) {
                    IconButton(
                        onClick = { onImagePathChange(null) },
                        enabled = enabled,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("audiogram_clear_photo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear custom background photo",
                            tint = c.labelSecondary
                        )
                    }
                }
            }
        }

        if (backgroundMode != AudiogramBackgroundMode.THEME) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Blur Strength", style = StudioType.caption, color = c.labelSecondary)
                    Text(
                        text = "${blurRadius.roundToInt()} px",
                        style = StudioType.mono,
                        color = c.label
                    )
                }
                Slider(
                    value = blurRadius,
                    onValueChange = onBlurRadiusChange,
                    enabled = enabled,
                    valueRange = AudiogramStyleConfig.MIN_BLUR_RADIUS..AudiogramStyleConfig.MAX_BLUR_RADIUS,
                    colors = SliderDefaults.colors(
                        thumbColor = c.accent,
                        activeTrackColor = c.accent,
                        inactiveTrackColor = c.separator
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("audiogram_bg_blur_slider")
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Background Dim", style = StudioType.caption, color = c.labelSecondary)
                    Text(
                        text = "${(dimAlpha * 100f).roundToInt()}%",
                        style = StudioType.mono,
                        color = c.label
                    )
                }
                Slider(
                    value = dimAlpha,
                    onValueChange = onDimAlphaChange,
                    enabled = enabled,
                    valueRange = AudiogramStyleConfig.MIN_DIM_ALPHA..AudiogramStyleConfig.MAX_DIM_ALPHA,
                    colors = SliderDefaults.colors(
                        thumbColor = c.accent,
                        activeTrackColor = c.accent,
                        inactiveTrackColor = c.separator
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("audiogram_bg_dim_slider")
                )
            }
            Spacer(modifier = Modifier.width(0.dp))
        }
    }
}
