package dev.momentum.daily.feature.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.momentum.daily.app.AppContainer
import dev.momentum.daily.core.design.MomentumPanel
import dev.momentum.daily.core.design.MomentumProgressBar
import dev.momentum.daily.core.design.MomentumSecondaryButton
import dev.momentum.daily.core.design.MomentumTheme
import dev.momentum.daily.core.design.StaggeredEntrance
import dev.momentum.daily.domain.ActivityCategory
import dev.momentum.daily.domain.BenefitLedger
import dev.momentum.daily.domain.DayStatus
import dev.momentum.daily.domain.InsightsMetricsCalculator
import dev.momentum.daily.domain.RewardTriggerType
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * Progress, Insights, Skill Levels, Real-World Rewards Shelf & Optional Earned Entertainment (§04, §12, §16).
 * Clearly separates observed usage, manual timers, and self-reported activity. Never invents savings.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProgressScreen(container: AppContainer) {
    val scope = rememberCoroutineScope()
    val prefs by container.repository.preferences.collectAsStateWithLifecycle(initialValue = dev.momentum.daily.domain.UserPreferences())
    val streak by container.repository.streakProjection.collectAsStateWithLifecycle(initialValue = dev.momentum.daily.domain.StreakProjection())
    val events by container.repository.activityEvents.collectAsStateWithLifecycle(initialValue = emptyList())
    val ledger by container.repository.ledgerEntries.collectAsStateWithLifecycle(initialValue = emptyList())
    val rewards by container.repository.realWorldRewards.collectAsStateWithLifecycle(initialValue = emptyList())
    val metrics by container.repository.observedMetrics.collectAsStateWithLifecycle(initialValue = emptyList())
    val feedback by container.repository.feedbackHistory.collectAsStateWithLifecycle(initialValue = emptyList())
    val caps by container.signalSource.capabilities.collectAsStateWithLifecycle()

    var rangeIdx by remember { mutableIntStateOf(0) } // 0 Week, 1 Month, 2 All
    var showAddReward by remember { mutableStateOf(false) }
    var newRewardTitle by remember { mutableStateOf("") }
    var newRewardTarget by remember { mutableStateOf("4") }

    val now = container.clock.now()
    val today = now.atZone(runCatching { ZoneId.of(prefs.homeZoneId) }.getOrDefault(ZoneId.systemDefault())).toLocalDate()
    val cutoffDate = when (rangeIdx) {
        0 -> today.minusDays(6).toString()
        1 -> today.minusDays(29).toString()
        else -> "0000-01-01"
    }

    val filteredEvents = events.filter { !it.isReversed && it.isQualifying && it.dateLabel >= cutoffDate }
    val outputsCount = filteredEvents.count {
        it.category == ActivityCategory.TASK_OUTPUT || it.category == ActivityCategory.APPLIED_LEARNING
    }
    val focusedMin = filteredEvents.filter { it.category == ActivityCategory.FOCUS_INTERVAL }.sumOf { it.activeSeconds } / 60
    val recoveryCount = filteredEvents.count {
        it.category == ActivityCategory.RECOVERY_TIMED || it.category == ActivityCategory.RECOVERY_NONTIMED
    }

    val skill = BenefitLedger.skillLevel(ledger)
    val focusSecondsToday = events
        .filter { !it.isReversed && it.dateLabel == today.toString() && it.category == ActivityCategory.FOCUS_INTERVAL }
        .sumOf { it.activeSeconds }
    val earnedBalance = BenefitLedger.earnedBalanceForDay(
        ledger, today.toString(), focusSecondsToday, prefs.earnedEntertainmentPolicy,
    )
    val insightsReport = remember(metrics, feedback, caps.usageAccessGranted) {
        InsightsMetricsCalculator.compute(
            sessions = metrics,
            feedback = feedback,
            overrideCount = 0,
            hasUsageCoverage = caps.usageAccessGranted,
        )
    }

    if (showAddReward) {
        AlertDialog(
            onDismissRequest = { showAddReward = false },
            title = { Text("Add a personal treat") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newRewardTitle,
                        onValueChange = { newRewardTitle = it },
                        label = { Text("Treat (e.g., Movie night)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = newRewardTarget,
                        onValueChange = { newRewardTarget = it.filter { c -> c.isDigit() }.take(3) },
                        label = { Text("Small actions needed") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val title = newRewardTitle.trim()
                    val count = newRewardTarget.toIntOrNull()?.coerceIn(1, 365) ?: 4
                    if (title.isNotEmpty()) {
                        scope.launch {
                            container.repository.addRealWorldReward(title, "", RewardTriggerType.SMALL_ACTIONS_COUNT, count)
                            newRewardTitle = ""
                            showAddReward = false
                        }
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddReward = false }) { Text("Cancel") } },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Progress", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Week", "Month", "All time").forEachIndexed { idx, label ->
                FilterChip(selected = rangeIdx == idx, onClick = { rangeIdx = idx }, label = { Text(label) })
            }
        }

        // Core summary (always truthful with explicit denominators)
        StaggeredEntrance(index = 0) {
            MomentumPanel(tintColor = MaterialTheme.colorScheme.primary) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Real progress", style = MaterialTheme.typography.titleMedium)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatCell("Current", "${streak.currentStreak}d", MomentumTheme.extras.starGold, Modifier.weight(1f))
                        StatCell("Best", "${streak.bestStreak}d", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                        StatCell("Protected", "${streak.totalProtectedDays}d", MomentumTheme.extras.restAccent, Modifier.weight(1f))
                        StatCell("Grace", "${streak.graceBalance}", MomentumTheme.extras.success, Modifier.weight(1f))
                    }
                    Text(
                        "$outputsCount saved ${if (outputsCount == 1) "output" else "outputs"} · $focusedMin min manual focus · $recoveryCount recovery ${if (recoveryCount == 1) "action" else "actions"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Honest measurement & insights
        StaggeredEntrance(index = 1) {
            MomentumPanel {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Observed sessions & break quality", style = MaterialTheme.typography.titleMedium)
                    Text(insightsReport.coverageNote, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (insightsReport.eligibleObservedCount > 0) {
                        Text(
                            "Intention success: ${insightsReport.withinPlanCount}/${insightsReport.eligibleObservedCount} sessions · " +
                                "Extensions: ${insightsReport.extensionCount} · Unknown endings: ${insightsReport.unknownEndingCount}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        insightsReport.medianOverrunSeconds?.let { med ->
                            Text("Median overrun: ${med}s (n=${insightsReport.overrunSampleCount})", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (insightsReport.totalFeedbackResponses > 0) {
                        Text(
                            "Helpful breaks: ${insightsReport.helpfulFeedbackCount}/${insightsReport.totalFeedbackResponses} rated (${insightsReport.missingFeedbackCount} skipped)",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }

        // Calendar detail strip (last 14 days with accessible legend)
        StaggeredEntrance(index = 2) {
            MomentumPanel {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Recent calendar", style = MaterialTheme.typography.titleMedium)
                    val byDate = streak.days.associateBy { it.dateLabel }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        (13 downTo 0).forEach { off ->
                            val d = today.minusDays(off.toLong())
                            val st = byDate[d.toString()]?.status ?: if (off == 0) DayStatus.OPEN else DayStatus.MISSED
                            val brush = when (st) {
                                DayStatus.EARNED -> Brush.verticalGradient(listOf(MomentumTheme.extras.starGoldBright, MomentumTheme.extras.starGold))
                                DayStatus.PROTECTED -> Brush.verticalGradient(listOf(MomentumTheme.extras.kiteCloud, MomentumTheme.extras.kiteCloud.copy(alpha = 0.7f)))
                                DayStatus.OPEN -> Brush.verticalGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)))
                                else -> Brush.verticalGradient(listOf(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)))
                            }
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(28.dp)
                                    .then(
                                        if (st == DayStatus.EARNED) Modifier.shadow(4.dp, RoundedCornerShape(8.dp), ambientColor = MomentumTheme.extras.starGold, spotColor = MomentumTheme.extras.starGold)
                                        else Modifier,
                                    )
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(brush)
                                    .then(
                                        if (off == 0 && st != DayStatus.EARNED) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
                                        else Modifier,
                                    ),
                            )
                        }
                    }
                    Text("Gold = earned · Blue cloud = protected · Light = open · Faint = empty", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // XP & Skill level (independently hideable)
        if (prefs.showXpAndLevels) {
            StaggeredEntrance(index = 3) {
                MomentumPanel(tintColor = MomentumTheme.extras.starGold) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Level ${skill.level} · ${skill.totalXp} XP", style = MaterialTheme.typography.titleMedium)
                        MomentumProgressBar(
                            progress = skill.xpIntoLevel.toFloat() / skill.xpPerLevel.toFloat(),
                            height = 12.dp,
                            useGold = true,
                        )
                        Text(skill.explanation, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Optional Earned Entertainment (disabled by default)
        if (prefs.earnedEntertainmentPolicy.enabled) {
            MomentumPanel {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Earned entertainment (today)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Available: ${earnedBalance.availableSeconds / 60}m ${earnedBalance.availableSeconds % 60}s · " +
                            "Accrued: ${earnedBalance.accruedSeconds / 60}m · Spent: ${earnedBalance.spentSeconds / 60}m · " +
                            "Expired: ${earnedBalance.expiredSeconds / 60}m",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "5 min per 15 active focus min · Daily cap ${prefs.earnedEntertainmentPolicy.dailyIssuanceCapSeconds / 60} min · No debt, no carryover.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Real-world rewards shelf
        MomentumPanel {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Personal rewards shelf", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { showAddReward = true }) { Text("+ Add") }
                }
                if (rewards.isEmpty()) {
                    Text("Add a real-world treat (e.g., movie night after 4 small actions). Progress stays even if entertainment earning is off.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    rewards.forEach { rw ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(rw.title, style = MaterialTheme.typography.bodyLarge)
                                Text("${rw.currentProgress}/${rw.targetCount}", style = MaterialTheme.typography.labelMedium)
                            }
                            MomentumProgressBar(
                                progress = (rw.currentProgress.toFloat() / rw.targetCount.coerceAtLeast(1)).coerceIn(0f, 1f),
                                height = 9.dp,
                                useRest = true,
                            )
                            if (rw.isAvailable) {
                                MomentumSecondaryButton("Mark enjoyed", onClick = {
                                    scope.launch { container.repository.markRewardEnjoyed(rw.id) }
                                })
                            } else if (rw.isEnjoyed) {
                                Text("Enjoyed", style = MaterialTheme.typography.labelMedium, color = MomentumTheme.extras.success)
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun StatCell(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(accent.copy(alpha = if (MomentumTheme.extras.isDark) 0.16f else 0.12f))
            .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
        )
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}
