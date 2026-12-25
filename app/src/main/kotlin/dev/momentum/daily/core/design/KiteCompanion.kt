package dev.momentum.daily.core.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.momentum.daily.domain.WidgetPriorityState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class KitePose {
    NEUTRAL,
    CURIOUS_MORNING,
    PLAN_AFTERNOON,
    STAR_EVENING,
    RESTING,
    PROUD_EARNED,
    GLIDING_ACTIVE,
    GRACE_CLOUD,
    RETURNING_CLOUD,
    MILESTONE_CONSTELLATION,
    PEEKING_NEW,
}

fun WidgetPriorityState.toKitePose(): KitePose = when (this) {
    WidgetPriorityState.BEFORE_UNLOCK_OR_EMPTY -> KitePose.GRACE_CLOUD
    WidgetPriorityState.ACTIVE_SESSION -> KitePose.GLIDING_ACTIVE
    WidgetPriorityState.MILESTONE_ACHIEVED -> KitePose.MILESTONE_CONSTELLATION
    WidgetPriorityState.EARNED_TODAY -> KitePose.PROUD_EARNED
    WidgetPriorityState.RETURNING_AFTER_GAP -> KitePose.RETURNING_CLOUD
    WidgetPriorityState.GRACE_USED_YESTERDAY -> KitePose.GRACE_CLOUD
    WidgetPriorityState.INCOMPLETE_MORNING -> KitePose.CURIOUS_MORNING
    WidgetPriorityState.INCOMPLETE_AFTERNOON -> KitePose.PLAN_AFTERNOON
    WidgetPriorityState.INCOMPLETE_EVENING -> KitePose.STAR_EVENING
    WidgetPriorityState.NO_HISTORY -> KitePose.PEEKING_NEW
}

/**
 * Articulated original Kite sky manta companion (§07).
 * Uses separate Bézier layers: leftFin (with asymmetrical notch), rightFin, body, belly,
 * eyes, face, ribbon tail, four-point gold star, cloud & milestone constellation.
 * Never bitmap-stretches; honors [LocalReduceMotion].
 */
@Composable
fun KiteCompanion(
    pose: KitePose,
    modifier: Modifier = Modifier,
    size: Dp = 112.dp,
    celebrateTriggerKey: String? = null,
    showCharacter: Boolean = true,
    constellationCount: Int = 0,
) {
    val extras = MomentumTheme.extras
    val reduceMotion = MomentumTheme.reduceMotion

    val entryProgress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val winProgress = remember { Animatable(0f) }

    LaunchedEffect(Unit, reduceMotion) {
        if (reduceMotion) {
            entryProgress.snapTo(1f)
        } else {
            entryProgress.animateTo(1f, animationSpec = tween(420, easing = FastOutSlowInEasing))
        }
    }

    LaunchedEffect(celebrateTriggerKey, reduceMotion) {
        if (celebrateTriggerKey != null && !reduceMotion) {
            winProgress.snapTo(0f)
            winProgress.animateTo(1f, animationSpec = tween(1050, easing = FastOutSlowInEasing))
        } else if (celebrateTriggerKey != null) {
            winProgress.snapTo(1f)
        }
    }

    val targetWingLift = when (pose) {
        KitePose.PROUD_EARNED, KitePose.MILESTONE_CONSTELLATION -> -11f
        KitePose.CURIOUS_MORNING, KitePose.GLIDING_ACTIVE -> -5f
        KitePose.RESTING, KitePose.GRACE_CLOUD -> 6f
        KitePose.PEEKING_NEW -> -3f
        else -> 0f
    }
    val wingLift by animateFloatAsState(
        targetValue = targetWingLift,
        animationSpec = if (reduceMotion) tween(0) else spring(stiffness = Spring.StiffnessLow),
        label = "wingLift",
    )

    val targetTilt = when (pose) {
        KitePose.CURIOUS_MORNING -> -6f
        KitePose.PLAN_AFTERNOON -> 5f
        KitePose.PROUD_EARNED -> -4f
        KitePose.GLIDING_ACTIVE -> -8f
        else -> 0f
    }
    val tilt by animateFloatAsState(
        targetValue = targetTilt,
        animationSpec = if (reduceMotion) tween(0) else spring(stiffness = Spring.StiffnessLow),
        label = "tilt",
    )

    Canvas(modifier = modifier.size(size)) {
        val scale = this.size.minDimension / 240f
        if (!showCharacter) {
            // Minimal character-free constellation star mark
            drawMinimalConstellation(
                center = Offset(this.size.width / 2f, this.size.height / 2f),
                radius = 74f * scale,
                litPoints = constellationCount.coerceIn(0, 7),
                starGold = extras.starGold,
                trackColor = extras.kiteCloud,
                primary = extras.kiteWing,
            )
            return@Canvas
        }

        val ep = entryProgress.value
        val wp = winProgress.value
        val glideY = (1f - ep) * 18f * scale
        val winBank = if (wp in 0.01f..0.99f) sin(wp * PI).toFloat() * -10f else 0f
        val winWingBoost = if (wp in 0.01f..0.99f) sin(wp * PI).toFloat() * -16f else 0f

        translate(left = this.size.width / 2f - 120f * scale, top = this.size.height / 2f - 120f * scale + glideY) {
            // Shadow layer
            drawOval(
                color = extras.kiteWing.copy(alpha = 0.12f),
                topLeft = Offset(58f * scale, 196f * scale),
                size = Size(124f * scale, 20f * scale),
            )

            // Milestone constellation ring behind Kite
            if (pose == KitePose.MILESTONE_CONSTELLATION) {
                drawMilestoneStars(scale, extras.starGold, wp)
            }

            // Protective cloud behind grace / returning states
            if (pose == KitePose.GRACE_CLOUD || pose == KitePose.RETURNING_CLOUD) {
                drawSoftCloud(scale, extras.kiteCloud, yOffset = if (pose == KitePose.GRACE_CLOUD) 118f else 132f)
            }

            // Articulated Kite figure
            rotate(degrees = tilt + winBank, pivot = Offset(120f * scale, 118f * scale)) {
                val finDelta = (wingLift + winWingBoost) * scale
                val tailSway = if (wp in 0.01f..0.99f) sin(wp * 2f * PI).toFloat() * 14f * scale else 0f

                // Ribbon tail layer
                val tailPath = Path().apply {
                    moveTo(120f * scale, 148f * scale)
                    cubicTo(
                        104f * scale, 174f * scale,
                        136f * scale + tailSway, 184f * scale,
                        126f * scale + tailSway, 202f * scale,
                    )
                    cubicTo(
                        123f * scale + tailSway, 208f * scale,
                        129f * scale + tailSway, 210f * scale,
                        133f * scale + tailSway, 203f * scale,
                    )
                    cubicTo(
                        144f * scale + tailSway, 180f * scale,
                        116f * scale, 170f * scale,
                        128f * scale, 148f * scale,
                    )
                    close()
                }
                drawPath(tailPath, color = extras.kiteWingShade)

                // Tail tip gold four-point star (travels subtly upward during win)
                val starCx = (130f * scale) + tailSway
                val starCy = (206f * scale) - if (wp in 0.25f..0.85f) sin(((wp - 0.25f) / 0.6f) * PI).toFloat() * 24f * scale else 0f
                drawFourPointStar(Offset(starCx, starCy), 11.5f * scale, extras.starGold)

                // Left wing-fin with signature asymmetrical notch
                val leftFin = Path().apply {
                    moveTo(104f * scale, 84f * scale)
                    cubicTo(
                        62f * scale, (64f * scale) + finDelta,
                        20f * scale, (80f * scale) + finDelta * 1.4f,
                        12f * scale, (108f * scale) + finDelta * 1.5f,
                    )
                    // Signature notch cut on left trailing edge
                    cubicTo(
                        26f * scale, (112f * scale) + finDelta,
                        38f * scale, (116f * scale) + finDelta,
                        46f * scale, (124f * scale) + finDelta * 0.6f,
                    )
                    lineTo(40f * scale, (132f * scale) + finDelta * 0.5f)
                    lineTo(54f * scale, (134f * scale) + finDelta * 0.5f)
                    cubicTo(
                        68f * scale, 146f * scale,
                        90f * scale, 148f * scale,
                        110f * scale, 140f * scale,
                    )
                    close()
                }
                drawPath(leftFin, color = extras.kiteWing)

                // Right wing-fin (broad curved sweep)
                val rightFin = Path().apply {
                    moveTo(136f * scale, 84f * scale)
                    cubicTo(
                        178f * scale, (64f * scale) + finDelta,
                        220f * scale, (80f * scale) + finDelta * 1.4f,
                        228f * scale, (108f * scale) + finDelta * 1.5f,
                    )
                    cubicTo(
                        208f * scale, (122f * scale) + finDelta * 0.5f,
                        188f * scale, 142f * scale,
                        130f * scale, 140f * scale,
                    )
                    close()
                }
                drawPath(rightFin, color = extras.kiteWingShade)

                // Body mantle
                val body = Path().apply {
                    moveTo(120f * scale, 48f * scale)
                    cubicTo(146f * scale, 48f * scale, 160f * scale, 70f * scale, 157f * scale, 102f * scale)
                    cubicTo(154f * scale, 132f * scale, 138f * scale, 154f * scale, 120f * scale, 154f * scale)
                    cubicTo(102f * scale, 154f * scale, 86f * scale, 132f * scale, 83f * scale, 102f * scale)
                    cubicTo(80f * scale, 70f * scale, 94f * scale, 48f * scale, 120f * scale, 48f * scale)
                    close()
                }
                drawPath(body, color = extras.kiteWing)

                // Pale crescent belly
                val belly = Path().apply {
                    moveTo(94f * scale, 98f * scale)
                    cubicTo(104f * scale, 86f * scale, 136f * scale, 86f * scale, 146f * scale, 98f * scale)
                    cubicTo(148f * scale, 120f * scale, 136f * scale, 142f * scale, 120f * scale, 142f * scale)
                    cubicTo(104f * scale, 142f * scale, 92f * scale, 120f * scale, 94f * scale, 98f * scale)
                    close()
                }
                drawPath(belly, color = extras.kiteBelly)

                // Eyes & face expression
                if (pose == KitePose.RESTING) {
                    // Closed calm curved resting eyes
                    val eyeStroke = Stroke(width = 4.2f * scale, cap = StrokeCap.Round)
                    val leftEye = Path().apply {
                        moveTo(99f * scale, 103f * scale)
                        quadraticTo(105f * scale, 109f * scale, 111f * scale, 103f * scale)
                    }
                    val rightEye = Path().apply {
                        moveTo(129f * scale, 103f * scale)
                        quadraticTo(135f * scale, 109f * scale, 141f * scale, 103f * scale)
                    }
                    drawPath(leftEye, color = extras.kiteEye, style = eyeStroke)
                    drawPath(rightEye, color = extras.kiteEye, style = eyeStroke)
                } else {
                    drawOval(
                        color = extras.kiteEye,
                        topLeft = Offset(100f * scale, 95f * scale),
                        size = Size(10f * scale, 14f * scale),
                    )
                    drawOval(
                        color = extras.kiteEye,
                        topLeft = Offset(130f * scale, 95f * scale),
                        size = Size(10f * scale, 14f * scale),
                    )
                    drawCircle(Color.White, radius = 2.4f * scale, center = Offset(103.5f * scale, 99f * scale))
                    drawCircle(Color.White, radius = 2.4f * scale, center = Offset(133.5f * scale, 99f * scale))
                }

                // Gentle smile curve
                val smile = Path().apply {
                    moveTo(112f * scale, 117f * scale)
                    quadraticTo(
                        120f * scale,
                        if (pose == KitePose.PROUD_EARNED || pose == KitePose.MILESTONE_CONSTELLATION) 125f * scale else 122f * scale,
                        128f * scale,
                        117f * scale,
                    )
                }
                drawPath(smile, color = extras.kiteEye, style = Stroke(width = 3.2f * scale, cap = StrokeCap.Round))

                // Afternoon folded paper plan prop
                if (pose == KitePose.PLAN_AFTERNOON) {
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(164f * scale, 134f * scale),
                        size = Size(30f * scale, 22f * scale),
                        cornerRadius = CornerRadius(4f * scale),
                    )
                    drawLine(
                        color = extras.kiteWing,
                        start = Offset(170f * scale, 142f * scale),
                        end = Offset(188f * scale, 142f * scale),
                        strokeWidth = 2.6f * scale,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = extras.kiteWing.copy(alpha = 0.6f),
                        start = Offset(170f * scale, 149f * scale),
                        end = Offset(184f * scale, 149f * scale),
                        strokeWidth = 2.4f * scale,
                        cap = StrokeCap.Round,
                    )
                }

                // Evening soft star accent
                if (pose == KitePose.STAR_EVENING) {
                    drawFourPointStar(Offset(178f * scale, 72f * scale), 12f * scale, extras.starGold)
                }
            }

            // Foreground gentle cloud tint on grace
            if (pose == KitePose.GRACE_CLOUD) {
                drawSoftCloud(scale, extras.kiteCloud.copy(alpha = 0.86f), yOffset = 148f)
            }
        }
    }
}

private fun DrawScope.drawFourPointStar(center: Offset, radius: Float, color: Color) {
    val inner = radius * 0.3f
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

private fun DrawScope.drawSoftCloud(scale: Float, color: Color, yOffset: Float) {
    drawRoundRect(
        color = color,
        topLeft = Offset(48f * scale, (yOffset + 12f) * scale),
        size = Size(144f * scale, 34f * scale),
        cornerRadius = CornerRadius(17f * scale),
    )
    drawCircle(color = color, radius = 22f * scale, center = Offset(86f * scale, (yOffset + 12f) * scale))
    drawCircle(color = color, radius = 28f * scale, center = Offset(122f * scale, (yOffset + 4f) * scale))
    drawCircle(color = color, radius = 20f * scale, center = Offset(158f * scale, (yOffset + 14f) * scale))
}

private fun DrawScope.drawMilestoneStars(scale: Float, gold: Color, progress: Float) {
    val alpha = (0.35f + progress * 0.65f).coerceIn(0f, 1f)
    val pts = listOf(
        Offset(34f, 64f) to 8f,
        Offset(196f, 52f) to 10f,
        Offset(206f, 154f) to 7f,
        Offset(40f, 168f) to 9f,
        Offset(118f, 22f) to 8f,
    )
    pts.forEach { (pt, r) ->
        drawFourPointStar(Offset(pt.x * scale, pt.y * scale), r * scale, gold.copy(alpha = alpha))
    }
}

private fun DrawScope.drawMinimalConstellation(
    center: Offset,
    radius: Float,
    litPoints: Int,
    starGold: Color,
    trackColor: Color,
    primary: Color,
) {
    drawCircle(color = trackColor, radius = radius, center = center, style = Stroke(width = 8f))
    repeat(7) { i ->
        val angle = -PI / 2.0 + (i.toDouble() / 7.0) * 2.0 * PI
        val pt = Offset(
            center.x + (cos(angle) * radius).toFloat(),
            center.y + (sin(angle) * radius).toFloat(),
        )
        if (i < litPoints) {
            drawFourPointStar(pt, 12f, starGold)
        } else {
            drawCircle(color = primary.copy(alpha = 0.35f), radius = 6f, center = pt)
        }
    }
}
