package com.example.ui.library

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CoverAspectPreset
import com.example.data.CoverArtManager
import com.example.data.CoverEditParams
import com.example.data.CoverFilterPreset
import com.example.data.CoverImageProcessor
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.SheetDragHandle
import com.example.ui.components.StudioFilterChip
import com.example.ui.theme.LocalReduceTransparency
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CoverCropFilterSheet(
    albumArtUri: String?,
    onSaveEditedBitmap: (Bitmap) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var params by remember { mutableStateOf(CoverEditParams()) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(albumArtUri) {
        sourceBitmap = withContext(Dispatchers.IO) {
            CoverArtManager.loadBitmapForSession(context, albumArtUri)
                ?: runCatching {
                    CoverArtManager.decodeSampledResource(context, R.drawable.img_studio_cover, 640)
                }.getOrNull()
        }
    }

    LaunchedEffect(sourceBitmap, params) {
        val src = sourceBitmap ?: return@LaunchedEffect
        val rendered = withContext(Dispatchers.Default) {
            CoverImageProcessor.renderEditedCover(src, params, outMaxDim = 360)
        }
        previewBitmap = rendered
    }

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Studio.screenPadding)
                .padding(bottom = 32.dp)
                .testTag("cover_crop_filter_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Crop & Color Studio", style = StudioType.title, color = c.label)
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close cover editor", tint = c.labelSecondary)
                }
            }

            // Live graded preview frame
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(c.surfaceHighlight)
                    .border(0.75.dp, c.glassStroke, RoundedCornerShape(18.dp))
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewBitmap
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Edited cover art preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth(0.78f)
                            .aspectRatio(params.aspect.ratio)
                            .clip(RoundedCornerShape(14.dp))
                    )
                } else {
                    Box(modifier = Modifier.fillMaxWidth(0.7f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                        Text("Loading artwork…", style = StudioType.caption, color = c.labelSecondary)
                    }
                }
            }

            // Aspect + Rotate/Flip row
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CoverAspectPreset.entries.forEach { aspect ->
                    StudioFilterChip(
                        label = aspect.label,
                        selected = params.aspect == aspect,
                        onClick = { params = params.copy(aspect = aspect) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
                IconButton(
                    onClick = { params = params.copy(rotationQuarters = params.normalizedRotation + 1) },
                    modifier = Modifier.size(48.dp).testTag("cover_rotate_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate 90 degrees", tint = c.label)
                }
                IconButton(
                    onClick = { params = params.copy(flipHorizontal = !params.flipHorizontal) },
                    modifier = Modifier.size(48.dp).testTag("cover_flip_btn")
                ) {
                    Icon(Icons.Default.Flip, contentDescription = "Flip horizontally", tint = if (params.flipHorizontal) c.accent else c.label)
                }
            }

            // Filter presets
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CoverFilterPreset.entries.forEach { preset ->
                    StudioFilterChip(
                        label = preset.label,
                        selected = params.preset == preset,
                        onClick = {
                            params = params.copy(
                                preset = preset,
                                brightness = preset.brightness,
                                contrast = preset.contrast,
                                saturation = preset.saturation,
                                warmth = preset.warmth,
                                vignette = preset.vignette
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            CoverSliderRow("Zoom", "${"%.2f".format(params.clampedZoom)}×", params.clampedZoom, 1f..3f) {
                params = params.copy(zoom = it)
            }
            CoverSliderRow("Brightness", "${(params.brightness * 100).roundToInt()}", params.brightness, -0.4f..0.4f) {
                params = params.copy(brightness = it)
            }
            CoverSliderRow("Contrast", "${(params.contrast * 100).roundToInt()}%", params.contrast, 0.6f..1.6f) {
                params = params.copy(contrast = it)
            }
            CoverSliderRow("Saturation", "${(params.saturation * 100).roundToInt()}%", params.saturation, 0f..1.8f) {
                params = params.copy(saturation = it)
            }
            CoverSliderRow("Warmth", "${(params.warmth * 100).roundToInt()}", params.warmth, -0.5f..0.5f) {
                params = params.copy(warmth = it)
            }
            CoverSliderRow("Vignette", "${(params.vignette * 100).roundToInt()}%", params.vignette, 0f..0.75f) {
                params = params.copy(vignette = it)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                SecondaryButton(
                    text = "Reset",
                    onClick = { params = CoverEditParams() },
                    modifier = Modifier.weight(1f)
                )
                PrimaryButton(
                    text = if (isSaving) "Saving..." else "Save Cover",
                    icon = Icons.Default.Check,
                    enabled = sourceBitmap != null && !isSaving,
                    onClick = {
                        val src = sourceBitmap ?: return@PrimaryButton
                        isSaving = true
                        scope.launch {
                            val full = withContext(Dispatchers.Default) {
                                CoverImageProcessor.renderEditedCover(src, params, outMaxDim = 768)
                            }
                            isSaving = false
                            onSaveEditedBitmap(full)
                        }
                    },
                    modifier = Modifier.weight(1.4f).testTag("save_edited_cover_btn")
                )
            }
        }
    }
}

@Composable
private fun CoverSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    val c = Studio.colors
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = StudioType.caption, color = c.labelSecondary)
            Text(valueText, style = StudioType.mono, fontSize = 11.sp, color = c.accent)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
        )
    }
}
