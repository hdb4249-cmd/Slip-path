package com.example.ui.components

import android.animation.ValueAnimator
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.ui.theme.LocalSlipPathPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Immutable
private data class AmbientMote(
    val xFrac: Float,
    val yOffset: Float,
    val speed: Float,
    val radiusDp: Float,
    val swayAmp: Float,
    val swayFreq: Float,
    val isDiamond: Boolean,
    val alpha: Float,
    val colorSlot: Int
)

/**
 * Shared atmospheric backdrop.
 * - On Home (`animate = true`), gently drifts glowing orbs and motes (respecting system Remove Animations).
 * - During active Gameplay (`animate = false`), draws a cached static radial glow to eliminate continuous GPU overdraw.
 */
@Composable
fun AmbientBackdrop(
    modifier: Modifier = Modifier,
    intensity: Float = 1f,
    animate: Boolean = true,
    content: @Composable () -> Unit
) {
    val palette = LocalSlipPathPalette.current
    val animationsEnabled = rememberAnimationsEnabled()

    val shouldAnimate = animate && animationsEnabled

    if (!shouldAnimate) {
        val orbAlphaPrimary = (if (palette.isDark) 0.16f else 0.10f) * intensity
        val orbAlphaSecondary = (if (palette.isDark) 0.12f else 0.08f) * intensity
        val orbAlphaTertiary = (if (palette.isDark) 0.08f else 0.06f) * intensity

        Box(
            modifier = modifier
                .fillMaxSize()
                .background(palette.background)
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val minDim = size.minDimension
                    val c1 = Offset(w * 0.36f, h * 0.22f)
                    val r1 = minDim * 0.85f
                    val b1 = Brush.radialGradient(
                        colors = listOf(palette.primary.copy(alpha = orbAlphaPrimary), Color.Transparent),
                        center = c1,
                        radius = r1
                    )
                    val c2 = Offset(w * 0.72f, h * 0.74f)
                    val r2 = minDim * 0.78f
                    val b2 = Brush.radialGradient(
                        colors = listOf(palette.arrowRight.copy(alpha = orbAlphaSecondary), Color.Transparent),
                        center = c2,
                        radius = r2
                    )
                    val c3 = Offset(w * 0.18f, h * 0.62f)
                    val r3 = minDim * 0.60f
                    val b3 = Brush.radialGradient(
                        colors = listOf(palette.portalA.copy(alpha = orbAlphaTertiary), Color.Transparent),
                        center = c3,
                        radius = r3
                    )
                    onDrawBehind {
                        drawCircle(brush = b1, center = c1, radius = r1)
                        drawCircle(brush = b2, center = c2, radius = r2)
                        drawCircle(brush = b3, center = c3, radius = r3)
                    }
                }
        ) {
            content()
        }
        return
    }

    val transition = rememberInfiniteTransition(label = "ambient_backdrop")
    val driftPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ambient_drift"
    )

    val motes = remember {
        List(18) { i ->
            val seed = (i * 2654435761L and 0xFFFFL).toFloat() / 65535f
            AmbientMote(
                xFrac = ((i * 0.173f + seed * 0.31f) % 1f).coerceIn(0.05f, 0.95f),
                yOffset = (i * 0.089f + 0.11f) % 1f,
                speed = 0.65f + (i % 5) * 0.22f,
                radiusDp = 2.5f + (i % 4) * 1.8f,
                swayAmp = 0.018f + (i % 3) * 0.012f,
                swayFreq = 1f + (i % 3),
                isDiamond = i % 4 == 0,
                alpha = 0.10f + (i % 3) * 0.05f,
                colorSlot = i % 3
            )
        }
    }

    val diamondPath = remember { Path() }
    val orbAlphaPrimary = (if (palette.isDark) 0.20f else 0.13f) * intensity
    val orbAlphaSecondary = (if (palette.isDark) 0.15f else 0.10f) * intensity
    val orbAlphaTertiary = (if (palette.isDark) 0.11f else 0.08f) * intensity

    val orbBrush1 = remember(palette.primary, orbAlphaPrimary) {
        Brush.radialGradient(
            colors = listOf(palette.primary.copy(alpha = orbAlphaPrimary), Color.Transparent),
            center = Offset.Zero,
            radius = 1f
        )
    }
    val orbBrush2 = remember(palette.arrowRight, orbAlphaSecondary) {
        Brush.radialGradient(
            colors = listOf(palette.arrowRight.copy(alpha = orbAlphaSecondary), Color.Transparent),
            center = Offset.Zero,
            radius = 1f
        )
    }
    val orbBrush3 = remember(palette.portalA, orbAlphaTertiary) {
        Brush.radialGradient(
            colors = listOf(palette.portalA.copy(alpha = orbAlphaTertiary), Color.Transparent),
            center = Offset.Zero,
            radius = 1f
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val minDim = size.minDimension
            val angle = driftPhase * 2f * PI.toFloat()

            val orb1Center = Offset(
                x = w * (0.36f + 0.18f * cos(angle)),
                y = h * (0.24f + 0.06f * sin(angle))
            )
            val orb1Radius = minDim * 0.85f
            withTransform({
                translate(orb1Center.x, orb1Center.y)
                scale(orb1Radius, orb1Radius, pivot = Offset.Zero)
            }) {
                drawCircle(brush = orbBrush1, center = Offset.Zero, radius = 1f)
            }

            val orb2Center = Offset(
                x = w * (0.72f - 0.16f * sin(angle * 0.9f)),
                y = h * (0.72f + 0.08f * cos(angle))
            )
            val orb2Radius = minDim * 0.78f
            withTransform({
                translate(orb2Center.x, orb2Center.y)
                scale(orb2Radius, orb2Radius, pivot = Offset.Zero)
            }) {
                drawCircle(brush = orbBrush2, center = Offset.Zero, radius = 1f)
            }

            val orb3Center = Offset(
                x = w * (0.18f + 0.10f * sin(angle + 1.4f)),
                y = h * (0.62f - 0.09f * cos(angle + 0.6f))
            )
            val orb3Radius = minDim * 0.62f
            withTransform({
                translate(orb3Center.x, orb3Center.y)
                scale(orb3Radius, orb3Radius, pivot = Offset.Zero)
            }) {
                drawCircle(brush = orbBrush3, center = Offset.Zero, radius = 1f)
            }

            val densityScale = density
            for (mote in motes) {
                val rawY = (mote.yOffset - driftPhase * mote.speed) % 1f
                val yFrac = if (rawY < 0f) rawY + 1f else rawY
                val xFrac = mote.xFrac + sin(angle * mote.swayFreq + mote.yOffset * 12f) * mote.swayAmp
                val center = Offset(xFrac * w, yFrac * h)

                val edgeFade = when {
                    yFrac < 0.12f -> yFrac / 0.12f
                    yFrac > 0.88f -> (1f - yFrac) / 0.12f
                    else -> 1f
                }.coerceIn(0f, 1f)

                val color = when (mote.colorSlot) {
                    0 -> palette.primary
                    1 -> palette.arrowRight
                    else -> palette.warning
                }.copy(alpha = mote.alpha * edgeFade * intensity * (if (palette.isDark) 1.15f else 0.85f))

                val r = mote.radiusDp * densityScale
                if (mote.isDiamond) {
                    diamondPath.reset()
                    diamondPath.moveTo(center.x, center.y - r * 1.4f)
                    diamondPath.lineTo(center.x + r, center.y)
                    diamondPath.lineTo(center.x, center.y + r * 1.4f)
                    diamondPath.lineTo(center.x - r, center.y)
                    diamondPath.close()
                    drawPath(path = diamondPath, color = color)
                } else {
                    drawCircle(color = color, radius = r, center = center)
                }
            }
        }
        content()
    }
}
