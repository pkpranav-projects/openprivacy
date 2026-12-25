package dev.momentum.daily.core.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Staggered gentle spring entrance for foreground cards and hero blocks.
 * Respects [MomentumTheme.reduceMotion].
 */
@Composable
fun StaggeredEntrance(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reduceMotion = MomentumTheme.reduceMotion
    val progress = remember { Animatable(if (reduceMotion) 1f else 0f) }

    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            progress.snapTo(1f)
        } else {
            delay((index.coerceAtMost(8) * 48L))
            progress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
    }

    Box(
        modifier = modifier.graphicsLayer {
            val p = progress.value
            alpha = p.coerceIn(0f, 1f)
            translationY = (1f - p) * 26.dp.toPx()
            val sc = 0.965f + 0.035f * p
            scaleX = sc
            scaleY = sc
        },
    ) {
        content()
    }
}

/**
 * Tactile spring press-scale feedback for buttons and interactive cards.
 */
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.965f,
): Modifier = composed {
    val reduceMotion = MomentumTheme.reduceMotion
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.55f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "pressScale",
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Calm concentric breathing ripple waves behind focus timer or Kite hero.
 */
@Composable
fun BreathingRippleHalo(
    color: Color,
    modifier: Modifier = Modifier,
    ringCount: Int = 3,
    active: Boolean = true,
) {
    val reduceMotion = MomentumTheme.reduceMotion
    val infinite = rememberInfiniteTransition(label = "rippleHalo")
    val progressState = infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4_800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "rippleProgress",
    )

    Canvas(modifier = modifier) {
        val p = if (reduceMotion || !active) 0.35f else progressState.value
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxR = size.minDimension / 2f
        val minR = maxR * 0.56f
        repeat(ringCount) { idx ->
            val phase = (p + idx.toFloat() / ringCount.toFloat()) % 1f
            val r = minR + (maxR - minR) * phase
            val a = ((1f - phase) * (1f - phase)) * 0.38f
            drawCircle(
                color = color.copy(alpha = a),
                radius = r,
                center = center,
                style = Stroke(width = 2.5.dp.toPx() * (1f - phase * 0.4f)),
            )
        }
    }
}

/**
 * Celebratory one-shot burst of golden four-point Kite stars + expanding halo ring.
 * Never runs continuously; respects [MomentumTheme.reduceMotion].
 */
@Composable
fun StarBurstOverlay(
    triggerKey: String?,
    modifier: Modifier = Modifier,
    originYFrac: Float = 0.28f,
) {
    val reduceMotion = MomentumTheme.reduceMotion
    val extras = MomentumTheme.extras
    val anim = remember { Animatable(0f) }

    LaunchedEffect(triggerKey, reduceMotion) {
        if (triggerKey != null && !reduceMotion) {
            anim.snapTo(0f)
            anim.animateTo(1f, animationSpec = tween(durationMillis = 1_150, easing = FastOutSlowInEasing))
        }
    }

    val t = anim.value
    if (triggerKey == null || reduceMotion || t <= 0f || t >= 1f) return

    val particles = remember {
        List(14) { i ->
            val angle = (i.toDouble() / 14.0) * 2.0 * PI + (if (i % 2 == 0) 0.1 else -0.08)
            val dist = 0.22f + (i % 3) * 0.11f
            Triple(angle, dist, i % 3 == 0)
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val origin = Offset(size.width / 2f, size.height * originYFrac)
        val fade = (1f - t).coerceIn(0f, 1f)

        // Expanding soft gold ripple
        drawCircle(
            color = extras.starGold.copy(alpha = fade * 0.42f),
            radius = (40f + 220f * t) * density,
            center = origin,
            style = Stroke(width = (5f * (1f - t) + 1f) * density),
        )

        particles.forEachIndexed { idx, (angle, distFrac, isPrimary) ->
            val r = size.minDimension * distFrac * t
            val pt = Offset(
                x = origin.x + (cos(angle) * r).toFloat(),
                y = origin.y + (sin(angle) * r).toFloat() - 28f * t * density + 32f * t * t * density,
            )
            val starSize = (if (idx % 2 == 0) 11f else 7.5f) * density * (0.4f + 0.8f * sin(t * PI).toFloat())
            val col = if (isPrimary) extras.kiteWing.copy(alpha = fade) else extras.starGold.copy(alpha = fade)
            drawTinySparkle(pt, starSize, col)
        }
    }
}
