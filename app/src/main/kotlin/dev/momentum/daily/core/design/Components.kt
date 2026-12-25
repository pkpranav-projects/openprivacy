package dev.momentum.daily.core.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.momentum.daily.R
import dev.momentum.daily.domain.DayStatus
import dev.momentum.daily.domain.SevenDayCell

/** Calm dimensional gradient CTA with spring press bounce & subtle top sheen. */
@Composable
fun MomentumPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    useRestAccent: Boolean = false,
) {
    val extras = MomentumTheme.extras
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(20.dp)
    val startCol = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant
        useRestAccent -> extras.restAccent
        else -> MaterialTheme.colorScheme.primary
    }
    val endCol = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant
        useRestAccent -> extras.restBright
        else -> extras.primaryBright
    }
    val textCol = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
        useRestAccent && !extras.isDark -> Color.White
        else -> MaterialTheme.colorScheme.onPrimary
    }

    Box(
        modifier = modifier
            .pressScale(interaction)
            .heightIn(min = 56.dp)
            .shadow(
                elevation = if (enabled && !extras.isDark) 8.dp else 0.dp,
                shape = shape,
                ambientColor = startCol.copy(alpha = 0.35f),
                spotColor = startCol.copy(alpha = 0.32f),
            )
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(startCol, endCol)))
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (enabled) 0.34f else 0.08f),
                        Color.Transparent,
                    ),
                ),
                shape = shape,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = textCol,
        )
    }
}

/** Frosted translucent glass secondary CTA with spring press bounce. */
@Composable
fun MomentumSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val extras = MomentumTheme.extras
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(20.dp)

    Box(
        modifier = modifier
            .pressScale(interaction)
            .heightIn(min = 52.dp)
            .clip(shape)
            .background(extras.elevatedCard.copy(alpha = if (extras.isDark) 0.72f else 0.80f))
            .border(BorderStroke(1.dp, extras.subtleBorder.copy(alpha = 0.9f)), shape = shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Frosted glass elevated panel with delicate luminous vertical sheen, crisp rim border,
 * and optional glowing tint wash for hero/featured cards.
 */
@Composable
fun MomentumPanel(
    modifier: Modifier = Modifier,
    tintColor: Color? = null,
    borderColor: Color? = null,
    content: @Composable () -> Unit,
) {
    val extras = MomentumTheme.extras
    val shape = MaterialTheme.shapes.large
    val topBg = tintColor?.copy(alpha = if (extras.isDark) 0.22f else 0.14f) ?: extras.elevatedCard
    val bottomBg = if (tintColor != null) {
        extras.cardBottomTint.copy(alpha = 0.90f)
    } else {
        extras.cardBottomTint
    }
    val rimBrush = if (borderColor != null) {
        Brush.verticalGradient(listOf(borderColor, borderColor.copy(alpha = 0.45f)))
    } else {
        Brush.verticalGradient(listOf(extras.cardBorderTop, extras.subtleBorder.copy(alpha = 0.85f)))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (extras.isDark) 0.dp else 10.dp,
                shape = shape,
                ambientColor = Color(0xFF4267A8).copy(alpha = 0.14f),
                spotColor = Color(0xFF2855A5).copy(alpha = 0.11f),
            )
            .clip(shape)
            .background(Brush.verticalGradient(listOf(topBg, bottomBg)))
            .border(width = 1.dp, brush = rimBrush, shape = shape),
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            content()
        }
    }
}

/** Accessible protection status pill with softly pulsing status dot; tapping opens Diagnostics. */
@Composable
fun ProtectionStatusChip(
    label: String,
    needsAttention: Boolean,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = MomentumTheme.extras
    val reduceMotion = MomentumTheme.reduceMotion
    val interaction = remember { MutableInteractionSource() }
    val bg = when {
        needsAttention -> extras.warningContainer
        isActive -> extras.successContainer
        else -> extras.elevatedCard.copy(alpha = 0.82f)
    }
    val fg = when {
        needsAttention -> extras.starInk
        isActive -> extras.success
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val dotCol = when {
        needsAttention -> Color(0xFFE09112)
        isActive -> extras.success
        else -> MaterialTheme.colorScheme.primary
    }

    val infinite = rememberInfiniteTransition(label = "chipPulse")
    val pulseState = infinite.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1_600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "chipAlpha",
    )

    Surface(
        modifier = modifier
            .pressScale(interaction)
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(100.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = "Protection status: $label. Tap for diagnostics." },
        shape = RoundedCornerShape(100.dp),
        color = bg,
        border = BorderStroke(1.dp, extras.subtleBorder.copy(alpha = 0.7f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .graphicsLayer { alpha = if (reduceMotion) 1f else pulseState.value }
                    .clip(CircleShape)
                    .background(dotCol),
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                painter = painterResource(R.drawable.ic_shield),
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
            )
        }
    }
}

/** Smooth animated gradient progress capsule. */
@Composable
fun MomentumProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 10.dp,
    useGold: Boolean = false,
    useRest: Boolean = false,
) {
    val extras = MomentumTheme.extras
    val reduceMotion = MomentumTheme.reduceMotion
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = if (reduceMotion) tween(0) else spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow),
        label = "barProgress",
    )
    val startCol = when {
        useGold -> extras.starGold
        useRest -> extras.restAccent
        else -> MaterialTheme.colorScheme.primary
    }
    val endCol = when {
        useGold -> extras.starGoldBright
        useRest -> extras.restBright
        else -> extras.primaryBright
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(100.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)),
    ) {
        if (animated > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animated.coerceAtLeast(0.03f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(100.dp))
                    .background(Brush.horizontalGradient(listOf(startCol, endCol))),
            )
        }
    }
}

/**
 * Accessible seven-day strip (§05, §15): glowing earned gold stars, soft pulsing ring on today,
 * distinct shapes + non-color cues + readable TalkBack summary.
 */
@Composable
fun SevenDayStatusStrip(
    cells: List<SevenDayCell>,
    modifier: Modifier = Modifier,
) {
    val extras = MomentumTheme.extras
    val reduceMotion = MomentumTheme.reduceMotion
    val infinite = rememberInfiniteTransition(label = "todayRing")
    val ringGlowState = infinite.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1_800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ringGlow",
    )
    val primaryColor = MaterialTheme.colorScheme.primary

    val spokenSummary = cells.joinToString(", ") { cell ->
        val dayWord = if (cell.isToday) "Today" else cell.dateLabel
        val statusWord = when (cell.status) {
            DayStatus.EARNED -> "completed"
            DayStatus.PROTECTED -> "protected by grace day"
            DayStatus.MISSED -> "missed"
            DayStatus.OPEN -> "open"
            DayStatus.FUTURE -> "upcoming"
        }
        "$dayWord $statusWord"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = "Last seven days: $spokenSummary" },
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        cells.forEach { cell ->
            val earnedScale by animateFloatAsState(
                targetValue = if (cell.status == DayStatus.EARNED) 1.06f else 1f,
                animationSpec = if (reduceMotion) tween(0) else spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow),
                label = "dayScale",
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val (bgBrush, symbol, symColor) = when (cell.status) {
                    DayStatus.EARNED -> Triple(
                        Brush.verticalGradient(listOf(extras.starGoldBright, extras.starGold)),
                        "★",
                        extras.starInk,
                    )
                    DayStatus.PROTECTED -> Triple(
                        Brush.verticalGradient(listOf(extras.kiteCloud, extras.kiteCloud.copy(alpha = 0.75f))),
                        "☁",
                        MaterialTheme.colorScheme.primary,
                    )
                    DayStatus.OPEN -> Triple(
                        Brush.verticalGradient(listOf(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))),
                        "○",
                        MaterialTheme.colorScheme.primary,
                    )
                    DayStatus.MISSED -> Triple(
                        Brush.verticalGradient(listOf(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))),
                        "·",
                        MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    DayStatus.FUTURE -> Triple(
                        Brush.verticalGradient(listOf(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f), MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f))),
                        "",
                        MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .graphicsLayer {
                            scaleX = earnedScale
                            scaleY = earnedScale
                        }
                        .then(
                            if (cell.status == DayStatus.EARNED) {
                                Modifier.shadow(6.dp, CircleShape, ambientColor = extras.starGold, spotColor = extras.starGold)
                            } else {
                                Modifier
                            },
                        )
                        .clip(CircleShape)
                        .background(bgBrush)
                        .then(
                            if (cell.isToday && cell.status != DayStatus.EARNED) {
                                Modifier.drawBehind {
                                    val a = if (reduceMotion) 0.9f else ringGlowState.value
                                    drawCircle(
                                        color = primaryColor.copy(alpha = a),
                                        radius = size.minDimension / 2f - 1.dp.toPx(),
                                        style = Stroke(width = 2.dp.toPx()),
                                    )
                                }
                            } else if (cell.status == DayStatus.EARNED) {
                                Modifier.border(1.5.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = symbol,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (cell.isToday || cell.status == DayStatus.EARNED) FontWeight.Bold else FontWeight.Normal,
                        ),
                        color = symColor,
                    )
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    text = cell.dayOfWeekShort,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (cell.isToday) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (cell.isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

data class DockDestination(
    val id: String,
    val label: String,
    val iconRes: Int,
)

/**
 * Floating frosted pill bottom dock hovering cleanly over the live sky backdrop.
 */
@Composable
fun MomentumBottomDock(
    items: List<DockDestination>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = MomentumTheme.extras
    val reduceMotion = MomentumTheme.reduceMotion
    val dockShape = RoundedCornerShape(28.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = if (extras.isDark) 0.dp else 16.dp,
                    shape = dockShape,
                    ambientColor = Color(0xFF1D4189).copy(alpha = 0.22f),
                    spotColor = Color(0xFF1D4189).copy(alpha = 0.16f),
                )
                .clip(dockShape)
                .background(extras.navDockColor)
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(listOf(extras.cardBorderTop, extras.subtleBorder)),
                    shape = dockShape,
                )
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item ->
                val selected = item.id == selectedId
                val pillBg by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = if (extras.isDark) 0.24f else 0.14f) else Color.Transparent,
                    animationSpec = tween(if (reduceMotion) 0 else 240),
                    label = "dockPill",
                )
                val iconTint by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(if (reduceMotion) 0 else 200),
                    label = "dockTint",
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (selected && !reduceMotion) 1.12f else 1f,
                    animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
                    label = "dockScale",
                )
                val hPad by animateDpAsState(
                    targetValue = if (selected) 16.dp else 10.dp,
                    animationSpec = tween(if (reduceMotion) 0 else 220),
                    label = "dockPad",
                )
                val interaction = remember { MutableInteractionSource() }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .pressScale(interaction, 0.94f)
                        .clip(RoundedCornerShape(22.dp))
                        .background(pillBg)
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Tab,
                            onClick = { onSelect(item.id) },
                        )
                        .padding(horizontal = hPad, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        painter = painterResource(item.iconRes),
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            },
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = iconTint,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

fun formatDurationMmSs(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "%d:%02d".format(mins, secs)
}
