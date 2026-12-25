package dev.momentum.daily.core.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Atmospheric mood that smoothly cross-fades the living sky behind every screen. */
enum class SkyMood {
    DAYLIGHT,
    MORNING,
    FOCUS,
    REST,
    CELEBRATION,
}

private data class StarSpec(
    val xFrac: Float,
    val yFrac: Float,
    val radius: Float,
    val phase: Float,
    val speed: Float,
    val isCrossStar: Boolean,
)

private data class MoteSpec(
    val xFrac: Float,
    val baseYFrac: Float,
    val radius: Float,
    val driftAmp: Float,
    val phase: Float,
    val tintGold: Boolean,
)

/**
 * Living atmospheric sky backdrop with:
 * - Multi-stop mood-reactive gradient wash (smoothly cross-faded)
 * - Soft radial breathing aurora orbs
 * - Slow parallax cloud ribbons
 * - Twinkling 4-point Kite-motif stars (dark sky) & drifting sunlit motes (light sky)
 *
 * Completely GPU-composited inside a single Canvas; renders serene static layers when
 * [MomentumTheme.reduceMotion] is true.
 */
@Composable
fun SkyBackdrop(
    mood: SkyMood,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val extras = MomentumTheme.extras
    val reduceMotion = MomentumTheme.reduceMotion

    val targetTop = when {
        extras.isDark && mood == SkyMood.FOCUS -> Color(0xFF060E1F)
        extras.isDark && mood == SkyMood.REST -> Color(0xFF071A1F)
        extras.isDark && mood == SkyMood.CELEBRATION -> Color(0xFF0B1830)
        extras.isDark -> Color(0xFF071022)
        mood == SkyMood.FOCUS -> Color(0xFFDCE8FF)
        mood == SkyMood.REST -> Color(0xFFD6F0EE)
        mood == SkyMood.CELEBRATION -> Color(0xFFFFF4DC)
        mood == SkyMood.MORNING -> Color(0xFFDDEAFF)
        else -> Color(0xFFE3EEFF)
    }
    val targetMid = when {
        extras.isDark && mood == SkyMood.FOCUS -> Color(0xFF0E2142)
        extras.isDark && mood == SkyMood.REST -> Color(0xFF0E2F35)
        extras.isDark && mood == SkyMood.CELEBRATION -> Color(0xFF132645)
        extras.isDark -> Color(0xFF0D1D38)
        mood == SkyMood.FOCUS -> Color(0xFFEEF3FF)
        mood == SkyMood.REST -> Color(0xFFECF8F7)
        mood == SkyMood.CELEBRATION -> Color(0xFFF6F8FE)
        else -> Color(0xFFF2F6FE)
    }
    val targetBottom = when {
        extras.isDark && mood == SkyMood.REST -> Color(0xFF0A1F26)
        extras.isDark -> Color(0xFF0A162B)
        mood == SkyMood.REST -> Color(0xFFE0F2F1)
        mood == SkyMood.CELEBRATION -> Color(0xFFE7EFFD)
        else -> Color(0xFFE4EEFB)
    }
    val targetAuroraA = when {
        extras.isDark && mood == SkyMood.REST -> Color(0xFF2CB5B0).copy(alpha = 0.24f)
        extras.isDark && mood == SkyMood.CELEBRATION -> Color(0xFFFFC15E).copy(alpha = 0.18f)
        extras.isDark && mood == SkyMood.FOCUS -> Color(0xFF4A82F5).copy(alpha = 0.26f)
        extras.isDark -> Color(0xFF3E72DF).copy(alpha = 0.20f)
        mood == SkyMood.REST -> Color(0xFF56C2BB).copy(alpha = 0.24f)
        mood == SkyMood.CELEBRATION -> Color(0xFFFFC65C).copy(alpha = 0.26f)
        mood == SkyMood.FOCUS -> Color(0xFF6B9BFF).copy(alpha = 0.24f)
        else -> Color(0xFF78A6FF).copy(alpha = 0.22f)
    }
    val targetAuroraB = when {
        extras.isDark && mood == SkyMood.REST -> Color(0xFF688EF5).copy(alpha = 0.16f)
        extras.isDark && mood == SkyMood.CELEBRATION -> Color(0xFF5C92FF).copy(alpha = 0.22f)
        extras.isDark -> Color(0xFF2FB8B4).copy(alpha = 0.15f)
        mood == SkyMood.REST -> Color(0xFF8AB8FF).copy(alpha = 0.18f)
        mood == SkyMood.CELEBRATION -> Color(0xFF74A8FF).copy(alpha = 0.22f)
        else -> Color(0xFF5EC4BD).copy(alpha = 0.16f)
    }

    val colorSpec = tween<Color>(durationMillis = if (reduceMotion) 0 else 700)
    val top by animateColorAsState(targetTop, colorSpec, label = "skyTop")
    val mid by animateColorAsState(targetMid, colorSpec, label = "skyMid")
    val bottom by animateColorAsState(targetBottom, colorSpec, label = "skyBottom")
    val auroraA by animateColorAsState(targetAuroraA, colorSpec, label = "auroraA")
    val auroraB by animateColorAsState(targetAuroraB, colorSpec, label = "auroraB")

    val infinite = rememberInfiniteTransition(label = "skyAmbient")
    val phaseState = infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 22_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "skyPhase",
    )
    val breatheState = infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6_500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skyBreathe",
    )

    val stars = remember {
        List(28) { i ->
            val seed = (i * 97 + 31) % 100
            StarSpec(
                xFrac = ((i * 53 + 17) % 94 + 3) / 100f,
                yFrac = ((i * 29 + 11) % 80 + 2) / 100f,
                radius = 2.2f + (seed % 4) * 1.25f,
                phase = (i * 1.37f),
                speed = 1f + (i % 3) * 0.55f,
                isCrossStar = i % 3 == 0,
            )
        }
    }
    val motes = remember {
        List(12) { i ->
            MoteSpec(
                xFrac = ((i * 61 + 9) % 92 + 4) / 100f,
                baseYFrac = ((i * 37 + 14) % 78 + 8) / 100f,
                radius = 3.5f + (i % 4) * 2.2f,
                driftAmp = 0.025f + (i % 3) * 0.012f,
                phase = i * 0.9f,
                tintGold = i % 4 == 0,
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read animation states strictly in draw phase — ZERO recompositions per frame!
            val phase = if (reduceMotion) 0.4f else phaseState.value
            val breathe = if (reduceMotion) 0.5f else breatheState.value
            val w = size.width
            val h = size.height

            // 1. Smooth vertical sky wash
            drawRect(
                brush = Brush.verticalGradient(
                    0f to top,
                    0.52f to mid,
                    1f to bottom,
                ),
            )

            // 2. Drifting radial aurora glows (depth & warmth)
            val orb1Center = Offset(
                x = w * (0.22f + 0.14f * cos(phase)),
                y = h * (0.14f + 0.04f * sin(phase * 1.5f)),
            )
            val orb1Radius = w * (0.68f + 0.10f * breathe)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(auroraA, Color.Transparent),
                    center = orb1Center,
                    radius = orb1Radius,
                ),
                center = orb1Center,
                radius = orb1Radius,
            )

            val orb2Center = Offset(
                x = w * (0.82f + 0.12f * sin(phase * 0.8f + 1.2f)),
                y = h * (0.46f + 0.06f * cos(phase)),
            )
            val orb2Radius = w * (0.62f + 0.12f * (1f - breathe))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(auroraB, Color.Transparent),
                    center = orb2Center,
                    radius = orb2Radius,
                ),
                center = orb2Center,
                radius = orb2Radius,
            )

            val orb3Center = Offset(
                x = w * (0.35f + 0.18f * sin(phase * 0.6f + 2.4f)),
                y = h * 0.92f,
            )
            val orb3Radius = w * 0.65f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(auroraA.copy(alpha = auroraA.alpha * 0.72f), Color.Transparent),
                    center = orb3Center,
                    radius = orb3Radius,
                ),
                center = orb3Center,
                radius = orb3Radius,
            )

            // 3. Soft drifting parallax cloud ribbons (subtle so text stays razor sharp)
            val cloudTint = if (extras.isDark) {
                Color(0xFF4F79B3).copy(alpha = 0.13f)
            } else {
                Color.White.copy(alpha = 0.36f)
            }
            val cloudHighlight = if (extras.isDark) {
                Color(0xFF9AC2FF).copy(alpha = 0.08f)
            } else {
                Color.White.copy(alpha = 0.48f)
            }
            val c1x = ((phase / (2f * PI.toFloat())) * (w + w * 0.8f) - w * 0.4f)
            drawAmbientCloud(center = Offset(c1x, h * 0.16f), width = w * 0.56f, color = cloudTint, highlight = cloudHighlight)

            val c2x = w - (((phase + 2.1f) / (2f * PI.toFloat())) % 1f) * (w + w * 0.9f) + w * 0.45f
            drawAmbientCloud(center = Offset(c2x, h * 0.58f), width = w * 0.68f, color = cloudTint.copy(alpha = cloudTint.alpha * 0.8f), highlight = cloudHighlight.copy(alpha = cloudHighlight.alpha * 0.7f))

            val c3x = (((phase + 4.4f) / (2f * PI.toFloat())) % 1f) * (w + w * 0.7f) - w * 0.35f
            drawAmbientCloud(center = Offset(c3x, h * 0.83f), width = w * 0.48f, color = cloudTint.copy(alpha = cloudTint.alpha * 0.7f), highlight = cloudHighlight.copy(alpha = cloudHighlight.alpha * 0.5f))

            // 4. Gentle twinkling stars in dark sky / sunlit drifting motes in light sky
            if (extras.isDark) {
                stars.forEach { s ->
                    val tw = 0.25f + 0.75f * (0.5f + 0.5f * sin(phase * s.speed * 3f + s.phase))
                    val c = Offset(s.xFrac * w, s.yFrac * h + sin(phase + s.phase) * 6f)
                    val col = if (s.isCrossStar && mood == SkyMood.CELEBRATION) {
                        extras.starGold.copy(alpha = tw * 0.92f)
                    } else if (s.isCrossStar) {
                        Color(0xFFE4F0FF).copy(alpha = tw * 0.80f)
                    } else {
                        Color(0xFFC8E0FF).copy(alpha = tw * 0.62f)
                    }
                    if (s.isCrossStar) {
                        drawTinySparkle(c, s.radius * 2.2f * (0.8f + 0.25f * tw), col)
                    } else {
                        drawCircle(color = col, radius = s.radius * density * 0.45f, center = c)
                    }
                }
            } else {
                motes.forEach { m ->
                    val wave = sin(phase * 2f + m.phase)
                    val alpha = (0.22f + 0.30f * (0.5f + 0.5f * cos(phase * 3f + m.phase)))
                    val c = Offset(
                        x = (m.xFrac + wave * m.driftAmp) * w,
                        y = (m.baseYFrac + cos(phase * 1.5f + m.phase) * 0.03f) * h,
                    )
                    val color = if (m.tintGold || mood == SkyMood.CELEBRATION) {
                        extras.starGold.copy(alpha = alpha * 0.75f)
                    } else {
                        Color.White.copy(alpha = alpha * 0.9f)
                    }
                    drawCircle(color = color, radius = m.radius * density * 0.45f, center = c)
                }
            }

            // 5. Soft rolling horizon hill silhouette at very bottom for depth
            val horizonPath = Path().apply {
                moveTo(0f, h)
                lineTo(0f, h * 0.90f)
                cubicTo(
                    w * 0.28f, h * (0.85f + 0.015f * sin(phase)),
                    w * 0.70f, h * (0.94f - 0.015f * cos(phase)),
                    w, h * 0.88f,
                )
                lineTo(w, h)
                close()
            }
            drawPath(
                path = horizonPath,
                color = if (extras.isDark) {
                    Color(0xFF1A3155).copy(alpha = 0.28f)
                } else {
                    Color(0xFFBCD4F8).copy(alpha = 0.32f)
                },
            )
        }
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            content()
        }
    }
}

private fun DrawScope.drawAmbientCloud(center: Offset, width: Float, color: Color, highlight: Color) {
    val h = width * 0.24f
    val left = center.x - width / 2f
    val top = center.y
    drawRoundRect(
        color = color,
        topLeft = Offset(left, top),
        size = Size(width, h),
        cornerRadius = CornerRadius(h / 2f, h / 2f),
    )
    drawCircle(color = highlight, radius = h * 0.62f, center = Offset(center.x - width * 0.20f, top + h * 0.08f))
    drawCircle(color = highlight, radius = h * 0.82f, center = Offset(center.x + width * 0.02f, top - h * 0.10f))
    drawCircle(color = color, radius = h * 0.52f, center = Offset(center.x + width * 0.26f, top + h * 0.14f))
}

internal fun DrawScope.drawTinySparkle(center: Offset, radius: Float, color: Color) {
    val inner = radius * 0.26f
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + inner, center.y - inner)
        lineTo(center.x + radius, center.y)
        lineTo(center.x + inner, center.y + inner)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - inner, center.y + inner)
        lineTo(center.x - radius, center.y)
        lineTo(center.x - inner, center.y - inner)
        close()
    }
    drawPath(path, color = color)
}
