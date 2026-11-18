package com.example.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * Minimalist glass styling: subtle translucent or solid surface + crisp hairline stroke.
 * When "reduce transparency" is enabled, [opaque] = true uses the solid elevated surface.
 */
@Composable
fun Modifier.glass(shape: Shape, opaque: Boolean = false): Modifier {
    val c = Studio.colors
    return this
        .clip(shape)
        .background(if (opaque) c.surfaceElevated else c.glass)
        .border(0.75.dp, c.glassStroke, shape)
}
