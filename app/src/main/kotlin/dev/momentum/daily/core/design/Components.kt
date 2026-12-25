package dev.momentum.daily.core.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.momentum.daily.R
import dev.momentum.daily.domain.DayStatus
import dev.momentum.daily.domain.SevenDayCell

/** Calm primary CTA: 54dp height, accessible full-width option, never fixed text clipping. */
@Composable
fun MomentumPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 54.dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(vertical = 4.dp),
        )
    }
}

@Composable
fun MomentumSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 50.dp),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MomentumTheme.extras.subtleBorder),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun MomentumPanel(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MomentumTheme.extras.elevatedCard,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, MomentumTheme.extras.subtleBorder),
    ) {
        content()
    }
}

/** Accessible protection status pill; tapping opens Diagnostics. */
@Composable
fun ProtectionStatusChip(
    label: String,
    needsAttention: Boolean,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = MomentumTheme.extras
    val bg = when {
        needsAttention -> extras.warningContainer
        isActive -> extras.successContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = when {
        needsAttention -> extras.starInk
        isActive -> extras.success
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(100.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Protection status: $label. Tap for diagnostics." },
        shape = RoundedCornerShape(100.dp),
        color = bg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_shield),
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
            )
        }
    }
}

/**
 * Accessible seven-day strip (§05, §15): distinct shapes + non-color cues + readable TalkBack summary.
 */
@Composable
fun SevenDayStatusStrip(
    cells: List<SevenDayCell>,
    modifier: Modifier = Modifier,
) {
    val extras = MomentumTheme.extras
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
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val (bg, symbol, symColor) = when (cell.status) {
                    DayStatus.EARNED -> Triple(extras.starGold, "★", extras.starInk)
                    DayStatus.PROTECTED -> Triple(extras.kiteCloud, "☁", MaterialTheme.colorScheme.primary)
                    DayStatus.OPEN -> Triple(MaterialTheme.colorScheme.surfaceVariant, "○", MaterialTheme.colorScheme.primary)
                    DayStatus.MISSED -> Triple(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), "·", MaterialTheme.colorScheme.onSurfaceVariant)
                    DayStatus.FUTURE -> Triple(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f), "", MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(bg)
                        .then(
                            if (cell.isToday && cell.status != DayStatus.EARNED) {
                                Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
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
                Spacer(Modifier.height(4.dp))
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

fun formatDurationMmSs(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "%d:%02d".format(mins, secs)
}
