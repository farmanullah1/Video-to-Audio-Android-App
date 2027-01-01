package com.example.ui.library

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CoverArtManager
import com.example.domain.AudioEnergyMeter
import com.example.domain.CardTiltMath
import com.example.domain.PeakHoldTracker
import com.example.domain.PlayerArtworkStyle
import com.example.ui.components.AlbumCoverArt
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalReduceTransparency
import com.example.ui.theme.LocalStudioCustomization
import com.example.ui.theme.Studio
import com.example.ui.theme.hardwareBlur
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full-bleed softly blurred cover art wash behind the Audio Detail Player stage.
 * Uses hardware RenderEffect blur on Android 12+ and smoothly fades into the app canvas.
 */
@Composable
internal fun BlurredArtworkBackdrop(
    albumArtUri: String?,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val reduceTransparency = LocalReduceTransparency.current
    if (reduceTransparency) return

    val context = LocalContext.current
    var bitmap by remember(albumArtUri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(albumArtUri) {
        bitmap = withContext(Dispatchers.IO) {
            val raw = CoverArtManager.loadBitmapForSession(context, albumArtUri)
                ?: runCatching {
                    CoverArtManager.decodeSampledResource(context, R.drawable.img_studio_cover, 160)
                }.getOrNull()
            if (raw != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                com.example.export.AudiogramBackgroundHelper.blurBitmapCompat(raw, 22f, 180, 240)
            } else {
                raw
            }
        }
    }

    val loaded = bitmap ?: return
    if (loaded.isRecycled) return

    Box(modifier = modifier.fillMaxSize()) {
        Image(
            bitmap = loaded.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (c.isDark) 0.34f else 0.22f)
                .hardwareBlur(32.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to c.background.copy(alpha = if (c.isDark) 0.42f else 0.56f),
                            0.45f to c.background.copy(alpha = if (c.isDark) 0.78f else 0.85f),
                            1.0f to c.background
                        )
                    )
                )
        )
    }
}

/**
 * Centerpiece player stage supporting Vinyl Disc (grooves + pivoting tonearm + rotation),
 * interactive 3D Tilt Sleeve with specular sheen, or Classic rounded cover art,
 * optionally encircled by a live Radial Spectrum ring.
 */
@Composable
internal fun PlayerCenterpieceArtwork(
    albumArtUri: String?,
    title: String,
    isPlaying: Boolean,
    spectrumBands: List<Float>,
    style: PlayerArtworkStyle,
    showRadialVisualizer: Boolean,
    accentRingGlowOverride: Boolean = true,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val reduceMotion = LocalReduceMotion.current
    val custom = LocalStudioCustomization.current
    val showPeakHold = custom.visualizerPeakHold
    val energy = remember(spectrumBands, isPlaying) {
        AudioEnergyMeter.computeEnergy(spectrumBands, isPlaying)
    }
    val smoothEnergy by animateFloatAsState(
        targetValue = if (reduceMotion) 0f else energy,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 260f),
        label = "player_halo_energy"
    )

    val stageSize = if (showRadialVisualizer) 224.dp else 188.dp

    Box(
        modifier = modifier
            .size(stageSize)
            .testTag("player_centerpiece_${style.name.lowercase()}"),
        contentAlignment = Alignment.Center
    ) {
        // GPU-cached acoustic calibration dial ring echoing the studio medallion
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val minDim = size.minDimension
                    val outerRing = minDim * 0.485f
                    val innerRing = minDim * 0.435f
                    val tickOuter = minDim * 0.478f
                    val tickMinorInner = minDim * 0.456f
                    val tickMajorInner = minDim * 0.440f
                    val subtleColor = c.labelSecondary.copy(alpha = if (c.isDark) 0.16f else 0.18f)
                    val majorColor = c.accent.copy(alpha = if (c.isDark) 0.44f else 0.36f)
                    val ringStroke = Stroke(width = 0.85.dp.toPx())
                    val minorStroke = 0.75.dp.toPx()
                    val majorStroke = 1.25.dp.toPx()

                    onDrawBehind {
                        val centerPt = Offset(cx, cy)
                        drawCircle(color = subtleColor, radius = outerRing, center = centerPt, style = ringStroke)
                        drawCircle(color = subtleColor.copy(alpha = subtleColor.alpha * 0.55f), radius = innerRing, center = centerPt, style = ringStroke)
                        val tickCount = 72
                        for (i in 0 until tickCount) {
                            val angleRad = (i * (360.0 / tickCount)) * (PI / 180.0)
                            val isCardinal = i % 18 == 0
                            val isMajor = i % 6 == 0
                            val rIn = when {
                                isCardinal -> tickMajorInner - 2.dp.toPx()
                                isMajor -> tickMajorInner
                                else -> tickMinorInner
                            }
                            val cosA = cos(angleRad).toFloat()
                            val sinA = sin(angleRad).toFloat()
                            drawLine(
                                color = if (isMajor) majorColor else subtleColor,
                                start = Offset(cx + cosA * rIn, cy + sinA * rIn),
                                end = Offset(cx + cosA * tickOuter, cy + sinA * tickOuter),
                                strokeWidth = if (isCardinal) majorStroke * 1.25f else if (isMajor) majorStroke else minorStroke,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }
        )

        // Beat-reactive soft radial halo behind the centerpiece
        if (accentRingGlowOverride) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val haloAlpha = (if (c.isDark) 0.28f else 0.16f) * (0.65f + smoothEnergy * 0.9f)
                val haloRadius = (size.minDimension * 0.46f) * (0.95f + smoothEnergy * 0.14f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(c.accent.copy(alpha = haloAlpha.coerceIn(0f, 0.55f)), Color.Transparent),
                        center = center,
                        radius = haloRadius
                    ),
                    radius = haloRadius,
                    center = center
                )
            }
        }

        if (showRadialVisualizer) {
            RadialSpectrumRing(
                isPlaying = isPlaying,
                bands = spectrumBands,
                showPeakHold = showPeakHold,
                modifier = Modifier.fillMaxSize()
            )
        }

        when (style) {
            PlayerArtworkStyle.VINYL_DISC -> VinylDiscPlayerArt(
                albumArtUri = albumArtUri,
                title = title,
                isPlaying = isPlaying,
                reduceMotion = reduceMotion,
                size = 152.dp
            )
            PlayerArtworkStyle.TILT_CARD -> TiltCardCoverArt(
                albumArtUri = albumArtUri,
                title = title,
                reduceMotion = reduceMotion,
                size = 148.dp
            )
            PlayerArtworkStyle.CLASSIC -> Box(
                modifier = Modifier
                    .size(144.dp)
                    .shadow(
                        elevation = 14.dp,
                        shape = RoundedCornerShape(26.dp),
                        spotColor = c.accent.copy(alpha = 0.35f)
                    )
            ) {
                AlbumCoverArt(
                    albumArtUri = albumArtUri,
                    title = title,
                    size = 144.dp,
                    cornerRadius = 26.dp
                )
            }
        }
    }
}

@Composable
private fun VinylDiscPlayerArt(
    albumArtUri: String?,
    title: String,
    isPlaying: Boolean,
    reduceMotion: Boolean,
    size: androidx.compose.ui.unit.Dp
) {
    val c = Studio.colors
    val rpm = LocalStudioCustomization.current.zenTurntableRpm
    var rotationDeg by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying, reduceMotion, rpm) {
        if (!isPlaying || reduceMotion || rpm.rotationDurationMs <= 0) return@LaunchedEffect
        val degPerSec = 360f / (rpm.rotationDurationMs / 1000f)
        var lastMs = 0L
        while (isActive) {
            withFrameMillis { nowMs ->
                val dt = if (lastMs == 0L) 0.016f else ((nowMs - lastMs).coerceIn(1L, 64L) / 1000f)
                lastMs = nowMs
                rotationDeg = (rotationDeg + dt * degPerSec) % 360f
            }
        }
    }

    val tonearmAngle by animateFloatAsState(
        targetValue = if (isPlaying) 24f else -2f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 190f),
        label = "tonearm_angle"
    )

    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = rotationDeg }
                .shadow(16.dp, CircleShape, spotColor = Color.Black.copy(alpha = 0.55f))
                .clip(CircleShape)
                .background(Color(0xFF0E0E14)),
            contentAlignment = Alignment.Center
        ) {
            // Concentric vinyl micro-grooves + anisotropic sheen sweep
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = this.size.minDimension / 2f
                val grooveCount = 18
                for (g in 1..grooveCount) {
                    val gr = r * (0.42f + (g.toFloat() / grooveCount) * 0.54f)
                    val alpha = if (g % 3 == 0) 0.14f else 0.06f
                    drawCircle(
                        color = Color.White.copy(alpha = alpha),
                        radius = gr,
                        center = center,
                        style = Stroke(width = 1.1f)
                    )
                }
                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to Color.Transparent,
                        0.12f to Color.White.copy(alpha = 0.15f),
                        0.22f to Color.Transparent,
                        0.56f to Color.Transparent,
                        0.66f to c.accent.copy(alpha = 0.18f),
                        0.76f to Color.Transparent,
                        1.0f to Color.Transparent
                    ),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = true
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.22f),
                    radius = r - 1.5f,
                    center = center,
                    style = Stroke(width = 2.2f)
                )
            }

            // Center album-art label
            Box(
                modifier = Modifier
                    .size(size * 0.44f)
                    .clip(CircleShape)
                    .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                AlbumCoverArt(
                    albumArtUri = albumArtUri,
                    title = title,
                    size = size * 0.44f,
                    cornerRadius = size * 0.22f
                )
                // Spindle hole
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(c.background)
                        .border(1.2.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                )
            }
        }

        // Brushed-aluminum pivoting tonearm overlay
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pivot = Offset(this.size.width * 0.90f, this.size.height * 0.11f)
            rotate(degrees = tonearmAngle, pivot = pivot) {
                val armEnd = Offset(pivot.x - this.size.width * 0.08f, pivot.y + this.size.height * 0.56f)
                drawLine(
                    color = Color(0xFFDDE3EE),
                    start = pivot,
                    end = armEnd,
                    strokeWidth = 5f,
                    cap = StrokeCap.Round
                )
                // Headshell cartridge
                drawRect(
                    color = c.accent,
                    topLeft = Offset(armEnd.x - 6f, armEnd.y - 4f),
                    size = Size(12f, 16f)
                )
            }
            // Pivot housing
            drawCircle(color = Color(0xFF2B2E3A), radius = 12f, center = pivot)
            drawCircle(color = Color(0xFFE5EAF2), radius = 5f, center = pivot)
        }
    }
}

@Composable
private fun TiltCardCoverArt(
    albumArtUri: String?,
    title: String,
    reduceMotion: Boolean,
    size: androidx.compose.ui.unit.Dp
) {
    val c = Studio.colors
    var rawNormX by remember { mutableFloatStateOf(0f) }
    var rawNormY by remember { mutableFloatStateOf(0f) }

    val animX by animateFloatAsState(
        targetValue = if (reduceMotion) 0f else rawNormX,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 240f),
        label = "tilt_norm_x"
    )
    val animY by animateFloatAsState(
        targetValue = if (reduceMotion) 0f else rawNormY,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 240f),
        label = "tilt_norm_y"
    )

    val (rotX, rotY) = CardTiltMath.tiltAngles(animX, animY)
    val shape = RoundedCornerShape(26.dp)

    Box(
        modifier = Modifier
            .size(size)
            .pointerInput(reduceMotion) {
                if (reduceMotion) return@pointerInput
                detectDragGestures(
                    onDragEnd = { rawNormX = 0f; rawNormY = 0f },
                    onDragCancel = { rawNormX = 0f; rawNormY = 0f },
                    onDrag = { change, _ ->
                        change.consume()
                        val w = this.size.width.toFloat().coerceAtLeast(1f)
                        val h = this.size.height.toFloat().coerceAtLeast(1f)
                        rawNormX = ((change.position.x / w) * 2f - 1f).coerceIn(-1f, 1f)
                        rawNormY = ((change.position.y / h) * 2f - 1f).coerceIn(-1f, 1f)
                    }
                )
            }
            .graphicsLayer {
                rotationX = rotX
                rotationY = rotY
                cameraDistance = 14f * density
            }
            .shadow(18.dp, shape, spotColor = c.accent.copy(alpha = 0.42f))
            .clip(shape)
    ) {
        AlbumCoverArt(
            albumArtUri = albumArtUri,
            title = title,
            size = size,
            cornerRadius = 26.dp
        )
        // Dynamic specular glass sheen responding to tilt angle
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sheenCenter = Offset(
                x = this.size.width * (0.5f + animX * 0.35f),
                y = this.size.height * (0.35f + animY * 0.35f)
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.24f), Color.Transparent),
                    center = sheenCenter,
                    radius = this.size.maxDimension * 0.72f
                )
            )
        }
    }
}

@Composable
private fun RadialSpectrumRing(
    isPlaying: Boolean,
    bands: List<Float>,
    showPeakHold: Boolean,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val reduceMotion = LocalReduceMotion.current
    val spokeCount = 40
    val smoothed = remember { FloatArray(spokeCount) { 0.1f } }
    val tracker = remember { PeakHoldTracker(spokeCount) }
    val latestBands by rememberUpdatedState(bands)
    var tick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isPlaying, reduceMotion) {
        if (reduceMotion) {
            for (i in 0 until spokeCount) {
                smoothed[i] = if (isPlaying) 0.32f else 0.08f
            }
            tracker.reset()
            tick++
            return@LaunchedEffect
        }
        var phase = 0.0
        var lastMs = 0L
        while (isActive) {
            withFrameMillis { nowMs ->
                val dt = if (lastMs == 0L) 0.016f else ((nowMs - lastMs).coerceIn(1L, 64L) / 1000f)
                lastMs = nowMs
                phase = (phase + dt * 4.6) % (PI * 2.0)
                val alpha = (dt * 12f).coerceIn(0.1f, 0.45f)
                val currentBands = latestBands
                for (i in 0 until spokeCount) {
                    val target = if (!isPlaying) {
                        0.08f
                    } else if (currentBands.isNotEmpty()) {
                        val idx = (i * currentBands.size / spokeCount).coerceIn(0, currentBands.lastIndex)
                        currentBands[idx].coerceIn(0.08f, 1f)
                    } else {
                        val n = i / spokeCount.toFloat()
                        ((sin(phase + n * PI * 4.0) + 1.0) * 0.35 + 0.18).toFloat().coerceIn(0.12f, 0.92f)
                    }
                    smoothed[i] += (target - smoothed[i]) * alpha
                }
                tracker.update(smoothed, dt)
                tick = nowMs
            }
            if (!isPlaying && smoothed.all { it < 0.095f }) break
        }
    }

    Canvas(modifier = modifier) {
        @Suppress("UNUSED_EXPRESSION")
        tick
        val innerR = size.minDimension * 0.37f
        val maxLen = size.minDimension * 0.115f
        for (i in 0 until spokeCount) {
            val angle = (i.toFloat() / spokeCount) * 2.0 * PI - PI / 2.0
            val amp = smoothed[i].coerceIn(0.06f, 1f)
            val len = (amp * maxLen).coerceAtLeast(3f)
            val cosA = cos(angle).toFloat()
            val sinA = sin(angle).toFloat()
            val start = Offset(center.x + cosA * innerR, center.y + sinA * innerR)
            val end = Offset(center.x + cosA * (innerR + len), center.y + sinA * (innerR + len))
            drawLine(
                color = c.accent.copy(alpha = 0.38f + amp * 0.62f),
                start = start,
                end = end,
                strokeWidth = 3.2f,
                cap = StrokeCap.Round
            )
            if (showPeakHold && !reduceMotion && isPlaying) {
                val p = tracker.peakAt(i).coerceIn(amp, 1f)
                val pOffset = innerR + p * maxLen + 3.5f
                drawCircle(
                    color = c.label.copy(alpha = 0.7f),
                    radius = 1.8f,
                    center = Offset(center.x + cosA * pOffset, center.y + sinA * pOffset)
                )
            }
        }
    }
}
