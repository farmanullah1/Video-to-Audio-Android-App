package com.example.ui.library

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Tactile retro-modern Cassette Deck centerpiece for Zen Player with dual rotating spools,
 * dynamic tape-remaining pack radius, and glass tape-head window.
 */
@Composable
internal fun CassetteDeckArtwork(
    title: String,
    artist: String,
    progress: Float,
    isPlaying: Boolean,
    bassEnergy: Float = 0f,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val custom = com.example.ui.theme.LocalStudioCustomization.current
    val reduceMotion = LocalReduceMotion.current
    val safeProgress = progress.coerceIn(0f, 1f)
    val rpm = custom.zenTurntableRpm
    val spoolDurationMs = if (rpm.rotationDurationMs <= 0) 0 else (rpm.rotationDurationMs * 0.30f).toInt().coerceAtLeast(1500)

    val reelTransition = rememberInfiniteTransition(label = "cassette_reels")
    val spinAngle by if (isPlaying && !reduceMotion && spoolDurationMs > 0) {
        reelTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = spoolDurationMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "spool_rotation"
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    }

    val shellShape = RoundedCornerShape(20.dp)
    val shellTop = if (c.isDark) Color(0xFF1F1D19) else Color(0xFF2E2A24)
    val shellBottom = if (c.isDark) Color(0xFF12100E) else Color(0xFF1B1814)
    val labelCream = if (c.isDark) Color(0xFFF3EAD8) else Color(0xFFFFFBF2)
    val accentGlow = if (custom.zenAccentRingGlow) {
        c.accent.copy(alpha = (0.14f + bassEnergy.coerceIn(0f, 1f) * 0.22f).coerceIn(0.10f, 0.36f))
    } else Color.Transparent

    Box(
        modifier = modifier
            .widthIn(max = 310.dp)
            .fillMaxWidth()
            .height(204.dp)
            .shadow(18.dp, shellShape, spotColor = accentGlow)
            .clip(shellShape)
            .background(Brush.verticalGradient(listOf(shellTop, shellBottom)))
            .border(1.2.dp, c.accent.copy(alpha = 0.42f), shellShape)
            .padding(14.dp)
            .testTag("zen_cassette_deck")
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Cassette Label Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(labelCream)
                    .border(0.75.dp, Color.Black.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SIDE A · C-90",
                        style = StudioType.mono,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF7B6B52)
                    )
                    Text(
                        text = if (isPlaying) "REC/PLAY ●" else "READY",
                        style = StudioType.mono,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isPlaying) lerp(c.accent, Color(0xFFB45309), 0.35f) else Color(0xFF7B6B52)
                    )
                }
                Text(
                    text = title.ifBlank { "Untitled Tape" },
                    style = StudioType.subhead,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1A1612),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = artist.ifBlank { "AuraExtract Studio" },
                    style = StudioType.caption,
                    color = Color(0xFF5C5042),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Glass Tape Window with Dual Spools
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0A0908))
                    .border(1.dp, c.accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val leftCenter = Offset(size.width * 0.28f, size.height * 0.50f)
                    val rightCenter = Offset(size.width * 0.72f, size.height * 0.50f)
                    val hubRadius = size.height * 0.21f
                    val minPack = hubRadius + 3f
                    val maxPack = size.height * 0.43f

                    // Left spool shrinks as track plays; right spool grows
                    val leftPack = maxPack - (maxPack - minPack) * safeProgress
                    val rightPack = minPack + (maxPack - minPack) * safeProgress

                    // Tape bridge ribbon between spools
                    drawLine(
                        color = Color(0xFF47311E),
                        start = Offset(leftCenter.x, leftCenter.y + leftPack * 0.72f),
                        end = Offset(rightCenter.x, rightCenter.y + rightPack * 0.72f),
                        strokeWidth = 3f
                    )

                    // Outer dark brown magnetic tape packs
                    drawCircle(color = Color(0xFF3A2414), radius = leftPack, center = leftCenter)
                    drawCircle(color = Color(0xFF3A2414), radius = rightPack, center = rightCenter)

                    // Subtle center tape level window markers
                    val winW = size.width * 0.22f
                    val winX = (size.width - winW) / 2f
                    drawRoundRect(
                        color = c.accent.copy(alpha = 0.14f),
                        topLeft = Offset(winX, size.height * 0.28f),
                        size = Size(winW, size.height * 0.44f),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                    for (tick in 0..4) {
                        val tx = winX + (winW * tick / 4f)
                        drawLine(
                            color = c.accent.copy(alpha = 0.42f),
                            start = Offset(tx, size.height * 0.62f),
                            end = Offset(tx, size.height * 0.72f),
                            strokeWidth = 1.5f
                        )
                    }

                    // Rotating hubs + 6 teeth each
                    listOf(leftCenter, rightCenter).forEach { center ->
                        rotate(degrees = spinAngle, pivot = center) {
                            drawCircle(color = Color(0xFFEDE4D2), radius = hubRadius, center = center)
                            drawCircle(color = Color(0xFF14110E), radius = hubRadius * 0.62f, center = center)
                            for (i in 0 until 6) {
                                val ang = (i * 60.0) * PI / 180.0
                                val inner = hubRadius * 0.62f
                                val outer = hubRadius * 0.90f
                                drawLine(
                                    color = Color(0xFF14110E),
                                    start = Offset(
                                        center.x + (cos(ang) * inner).toFloat(),
                                        center.y + (sin(ang) * inner).toFloat()
                                    ),
                                    end = Offset(
                                        center.x + (cos(ang) * outer).toFloat(),
                                        center.y + (sin(ang) * outer).toFloat()
                                    ),
                                    strokeWidth = 3.2f
                                )
                            }
                            drawCircle(
                                color = c.accent.copy(alpha = 0.75f),
                                radius = hubRadius,
                                center = center,
                                style = Stroke(width = 1.2f)
                            )
                        }
                    }
                }
            }

            // Bottom mechanical trapezoid rim indicator
            Row(
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .height(14.dp)
                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                    .background(Color.Black.copy(alpha = 0.52f))
                    .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(4) {
                    Box(
                        modifier = Modifier
                            .height(5.dp)
                            .fillMaxWidth(0.11f)
                            .clip(RoundedCornerShape(2.dp))
                            .background(c.accent.copy(alpha = 0.35f))
                    )
                }
            }
        }
    }
}
