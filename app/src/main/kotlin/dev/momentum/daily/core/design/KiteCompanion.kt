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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
 * Living idle animation: gentle bob/glide, soft wing-flap breathing, traveling ribbon-tail sway,
 * natural periodic eye blink, twinkling tail star, glowing halo, and interactive tap-to-flutter!
 * Honors [LocalReduceMotion] strictly.
 */
@Composable
fun KiteCompanion(
    pose: KitePose,
    modifier: Modifier = Modifier,
    size: Dp = 112.dp,
    celebrateTriggerKey: String? = null,
    showCharacter: Boolean = true,
    constellationCount: Int = 0,
    interactive: Boolean = true,
) {
    val extras = MomentumTheme.extras
    val reduceMotion = MomentumTheme.reduceMotion

    val entryProgress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val winProgress = remember { Animatable(0f) }
    var boopCount by remember { mutableIntStateOf(0) }
    val boopProgress = remember { Animatable(0f) }

    LaunchedEffect(Unit, reduceMotion) {
        if (reduceMotion) {
            entryProgress.snapTo(1f)
        } else {
            entryProgress.animateTo(1f, animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow))
        }
    }

    LaunchedEffect(celebrateTriggerKey, reduceMotion) {
        if (celebrateTriggerKey != null && !reduceMotion) {
            winProgress.snapTo(0f)
            winProgress.animateTo(1f, animationSpec = tween(1_150, easing = FastOutSlowInEasing))
        } else if (celebrateTriggerKey != null) {
            winProgress.snapTo(1f)
        }
    }

    LaunchedEffect(boopCount, reduceMotion) {
        if (boopCount > 0 && !reduceMotion) {
            boopProgress.snapTo(0f)
            boopProgress.animateTo(1f, animationSpec = tween(620, easing = FastOutSlowInEasing))
        }
    }

    // Continuous living idle rhythms
    val infinite = rememberInfiniteTransition(label = "kiteIdle")
    val idleFloatState = infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (pose == KitePose.RESTING) 5_200 else 3_600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "kiteFloat",
    )
    val blinkCycleState = infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4_600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "kiteBlink",
    )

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

    val interactionSource = remember { MutableInteractionSource() }
    val clickModifier = if (interactive) {
        Modifier.clickable(interactionSource = interactionSource, indication = null) { boopCount++ }
    } else {
        Modifier
    }

    Canvas(modifier = modifier.size(size).then(clickModifier)) {
        // Read idle animation states strictly in draw phase — zero recompositions per frame!
        val idlePhase = if (reduceMotion) 0f else idleFloatState.value
        val isBlinking = !reduceMotion && pose != KitePose.RESTING && blinkCycleState.value in 0.92f..0.965f
        val scale = this.size.minDimension / 240f
        if (!showCharacter) {
            drawMinimalConstellation(
                center = Offset(this.size.width / 2f, this.size.height / 2f),
                radius = 74f * scale,
                litPoints = constellationCount.coerceIn(0, 7),
                starGold = extras.starGold,
                trackColor = extras.kiteCloud,
                primary = extras.kiteWing,
                twinklePhase = idlePhase,
            )
            return@Canvas
        }

        val ep = entryProgress.value
        val wp = winProgress.value
        val bp = boopProgress.value

        val idleBob = sin(idlePhase) * (if (pose == KitePose.RESTING) 3.5f else 6.8f) * scale
        val idleWingFlap = sin(idlePhase * (if (pose == KitePose.GLIDING_ACTIVE) 2f else 1f) + 0.6f) *
            (if (pose == KitePose.RESTING) 3.2f else 7.5f)
        val idleTilt = cos(idlePhase) * 2.6f
        val idleTailWave = sin(idlePhase * 2f - 0.5f) * 9f * scale

        val boopWave = if (bp in 0.01f..0.99f) sin(bp * PI).toFloat() else 0f
        val boopBank = boopWave * 12f * sin(bp * 2f * PI).toFloat()
        val boopFlap = boopWave * -18f
        val boopHop = boopWave * -14f * scale

        val glideY = (1f - ep) * 22f * scale + idleBob + boopHop
        val winBank = if (wp in 0.01f..0.99f) sin(wp * PI).toFloat() * -12f else 0f
        val winWingBoost = if (wp in 0.01f..0.99f) sin(wp * 2f * PI).toFloat() * -16f else 0f

        val cx = this.size.width / 2f
        val cy = this.size.height / 2f

        // Ambient breathing glow aura behind Kite
        val auraColor = when (pose) {
            KitePose.PROUD_EARNED, KitePose.MILESTONE_CONSTELLATION -> extras.starGold
            KitePose.RESTING -> extras.restBright
            else -> extras.primaryBright
        }
        val auraRadius = (108f + sin(idlePhase) * 8f) * scale
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    auraColor.copy(alpha = if (extras.isDark) 0.28f else 0.22f),
                    Color.Transparent,
                ),
                center = Offset(cx, cy + idleBob * 0.4f),
                radius = auraRadius,
            ),
            center = Offset(cx, cy + idleBob * 0.4f),
            radius = auraRadius,
        )

        translate(left = cx - 120f * scale, top = cy - 120f * scale + glideY) {
            // Dynamic ground shadow shrinks softly as Kite rises
            val shadowFactor = 1f - (sin(idlePhase) * 0.08f) - boopWave * 0.16f
            drawOval(
                color = extras.kiteWing.copy(alpha = (if (extras.isDark) 0.18f else 0.12f) * shadowFactor),
                topLeft = Offset((120f - 58f * shadowFactor) * scale, (198f - glideY / scale * 0.35f) * scale),
                size = Size(116f * shadowFactor * scale, 18f * shadowFactor * scale),
            )

            // Milestone constellation ring behind Kite
            if (pose == KitePose.MILESTONE_CONSTELLATION || pose == KitePose.PROUD_EARNED) {
                drawMilestoneStars(scale, extras.starGold, wp, idlePhase, sparse = pose == KitePose.PROUD_EARNED)
            }

            // Protective cloud behind grace / returning states
            if (pose == KitePose.GRACE_CLOUD || pose == KitePose.RETURNING_CLOUD) {
                val cloudDrift = sin(idlePhase + 1.2f) * 5f * scale
                drawSoftCloud(scale, extras.kiteCloud, yOffset = if (pose == KitePose.GRACE_CLOUD) 118f else 132f, xShift = cloudDrift)
            }

            // Articulated Kite figure
            rotate(degrees = tilt + idleTilt + winBank + boopBank, pivot = Offset(120f * scale, 118f * scale)) {
                val finDelta = (wingLift + idleWingFlap + winWingBoost + boopFlap) * scale
                val tailSway = idleTailWave +
                    if (wp in 0.01f..0.99f) sin(wp * 3f * PI).toFloat() * 14f * scale else 0f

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

                // Twinkling tail tip gold four-point star
                val starCx = (130f * scale) + tailSway
                val starCy = (206f * scale) - if (wp in 0.2f..0.85f) sin(((wp - 0.2f) / 0.65f) * PI).toFloat() * 26f * scale else 0f
                val starPulse = 1f + sin(idlePhase * 2f) * 0.22f + boopWave * 0.45f
                drawCircle(
                    color = extras.starGold.copy(alpha = 0.28f),
                    radius = 18f * scale * starPulse,
                    center = Offset(starCx, starCy),
                )
                drawFourPointStar(Offset(starCx, starCy), 11.5f * scale * starPulse, extras.starGoldBright)
                drawFourPointStar(Offset(starCx, starCy), 7.5f * scale * starPulse, extras.starGold)

                // Left wing-fin with signature asymmetrical notch & gradient sheen
                val leftFin = Path().apply {
                    moveTo(104f * scale, 84f * scale)
                    cubicTo(
                        62f * scale, (64f * scale) + finDelta,
                        20f * scale, (80f * scale) + finDelta * 1.4f,
                        12f * scale, (108f * scale) + finDelta * 1.5f,
                    )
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
                drawPath(
                    leftFin,
                    brush = Brush.linearGradient(
                        colors = listOf(extras.primaryBright, extras.kiteWing),
                        start = Offset(14f * scale, 70f * scale),
                        end = Offset(110f * scale, 148f * scale),
                    ),
                )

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
                drawPath(
                    rightFin,
                    brush = Brush.linearGradient(
                        colors = listOf(extras.kiteWing, extras.kiteWingShade),
                        start = Offset(130f * scale, 80f * scale),
                        end = Offset(228f * scale, 128f * scale),
                    ),
                )

                // Body mantle with luminous crown highlight
                val body = Path().apply {
                    moveTo(120f * scale, 48f * scale)
                    cubicTo(146f * scale, 48f * scale, 160f * scale, 70f * scale, 157f * scale, 102f * scale)
                    cubicTo(154f * scale, 132f * scale, 138f * scale, 154f * scale, 120f * scale, 154f * scale)
                    cubicTo(102f * scale, 154f * scale, 86f * scale, 132f * scale, 83f * scale, 102f * scale)
                    cubicTo(80f * scale, 70f * scale, 94f * scale, 48f * scale, 120f * scale, 48f * scale)
                    close()
                }
                drawPath(
                    body,
                    brush = Brush.verticalGradient(
                        colors = listOf(extras.primaryBright, extras.kiteWing, extras.kiteWingShade),
                        startY = 48f * scale,
                        endY = 154f * scale,
                    ),
                )

                // Subtle specular forehead crescent
                drawOval(
                    color = Color.White.copy(alpha = 0.24f),
                    topLeft = Offset(102f * scale, 57f * scale),
                    size = Size(24f * scale, 9f * scale),
                )

                // Pale crescent belly
                val belly = Path().apply {
                    moveTo(94f * scale, 98f * scale)
                    cubicTo(104f * scale, 86f * scale, 136f * scale, 86f * scale, 146f * scale, 98f * scale)
                    cubicTo(148f * scale, 120f * scale, 136f * scale, 142f * scale, 120f * scale, 142f * scale)
                    cubicTo(104f * scale, 142f * scale, 92f * scale, 120f * scale, 94f * scale, 98f * scale)
                    close()
                }
                drawPath(belly, color = extras.kiteBelly)

                // Soft rosy cheek dots for warmth
                drawOval(
                    color = extras.starGold.copy(alpha = if (pose == KitePose.PROUD_EARNED || boopWave > 0.2f) 0.42f else 0.18f),
                    topLeft = Offset(94f * scale, 111f * scale),
                    size = Size(9f * scale, 5.5f * scale),
                )
                drawOval(
                    color = extras.starGold.copy(alpha = if (pose == KitePose.PROUD_EARNED || boopWave > 0.2f) 0.42f else 0.18f),
                    topLeft = Offset(137f * scale, 111f * scale),
                    size = Size(9f * scale, 5.5f * scale),
                )

                // Eyes & face expression (resting or natural blink)
                if (pose == KitePose.RESTING || isBlinking) {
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
                    drawCircle(Color.White, radius = 2.6f * scale, center = Offset(103.5f * scale, 99f * scale))
                    drawCircle(Color.White, radius = 2.6f * scale, center = Offset(133.5f * scale, 99f * scale))
                    drawCircle(Color.White.copy(alpha = 0.7f), radius = 1.2f * scale, center = Offset(106.5f * scale, 104f * scale))
                    drawCircle(Color.White.copy(alpha = 0.7f), radius = 1.2f * scale, center = Offset(136.5f * scale, 104f * scale))
                }

                // Gentle smile curve
                val smileDepth = when {
                    boopWave > 0.2f -> 128f
                    pose == KitePose.PROUD_EARNED || pose == KitePose.MILESTONE_CONSTELLATION -> 126f
                    else -> 122f
                }
                val smile = Path().apply {
                    moveTo(112f * scale, 117f * scale)
                    quadraticTo(120f * scale, smileDepth * scale, 128f * scale, 117f * scale)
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

                // Evening soft twinkling star accent
                if (pose == KitePose.STAR_EVENING) {
                    val pulse = 1f + sin(idlePhase * 2f) * 0.2f
                    drawFourPointStar(Offset(178f * scale, 72f * scale), 12f * scale * pulse, extras.starGold)
                }

                // Playful boop star pop
                if (boopWave > 0.1f) {
                    drawFourPointStar(
                        Offset(186f * scale, (68f - bp * 24f) * scale),
                        10f * scale * boopWave,
                        extras.starGold,
                    )
                    drawFourPointStar(
                        Offset(54f * scale, (62f - bp * 18f) * scale),
                        7.5f * scale * boopWave,
                        extras.starGoldBright,
                    )
                }
            }

            // Foreground gentle cloud tint on grace
            if (pose == KitePose.GRACE_CLOUD) {
                val cloudDrift = sin(idlePhase + 1.2f) * -4f * scale
                drawSoftCloud(scale, extras.kiteCloud.copy(alpha = 0.88f), yOffset = 148f, xShift = cloudDrift)
            }
        }
    }
}

private fun DrawScope.drawFourPointStar(center: Offset, radius: Float, color: Color) {
    val inner = radius * 0.28f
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

private fun DrawScope.drawSoftCloud(scale: Float, color: Color, yOffset: Float, xShift: Float = 0f) {
    drawRoundRect(
        color = color,
        topLeft = Offset(48f * scale + xShift, (yOffset + 12f) * scale),
        size = Size(144f * scale, 34f * scale),
        cornerRadius = CornerRadius(17f * scale),
    )
    drawCircle(color = color, radius = 22f * scale, center = Offset(86f * scale + xShift, (yOffset + 12f) * scale))
    drawCircle(color = color, radius = 28f * scale, center = Offset(122f * scale + xShift, (yOffset + 4f) * scale))
    drawCircle(color = color, radius = 20f * scale, center = Offset(158f * scale + xShift, (yOffset + 14f) * scale))
}

private fun DrawScope.drawMilestoneStars(
    scale: Float,
    gold: Color,
    progress: Float,
    idlePhase: Float,
    sparse: Boolean = false,
) {
    val pts = if (sparse) {
        listOf(
            Offset(36f, 56f) to 7.5f,
            Offset(202f, 54f) to 9f,
            Offset(206f, 150f) to 6.5f,
        )
    } else {
        listOf(
            Offset(34f, 64f) to 8f,
            Offset(196f, 52f) to 10f,
            Offset(206f, 154f) to 7f,
            Offset(40f, 168f) to 9f,
            Offset(118f, 22f) to 8f,
        )
    }
    pts.forEachIndexed { idx, (pt, r) ->
        val tw = 0.45f + 0.55f * (0.5f + 0.5f * sin(idlePhase * 2f + idx * 1.4f))
        val alpha = (tw * (0.65f + progress * 0.35f)).coerceIn(0f, 1f)
        drawFourPointStar(
            Offset(pt.x * scale, (pt.y + sin(idlePhase + idx) * 3f) * scale),
            r * scale * (0.85f + 0.25f * tw),
            gold.copy(alpha = alpha),
        )
    }
}

private fun DrawScope.drawMinimalConstellation(
    center: Offset,
    radius: Float,
    litPoints: Int,
    starGold: Color,
    trackColor: Color,
    primary: Color,
    twinklePhase: Float,
) {
    drawCircle(color = trackColor, radius = radius, center = center, style = Stroke(width = 8f))
    repeat(7) { i ->
        val angle = -PI / 2.0 + (i.toDouble() / 7.0) * 2.0 * PI
        val pt = Offset(
            center.x + (cos(angle) * radius).toFloat(),
            center.y + (sin(angle) * radius).toFloat(),
        )
        if (i < litPoints) {
            val pulse = 1f + sin(twinklePhase * 2f + i) * 0.14f
            drawFourPointStar(pt, 12f * pulse, starGold)
        } else {
            drawCircle(color = primary.copy(alpha = 0.35f), radius = 6f, center = pt)
        }
    }
}
