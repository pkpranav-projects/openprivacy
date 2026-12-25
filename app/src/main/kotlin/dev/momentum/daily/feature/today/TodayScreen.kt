package dev.momentum.daily.feature.today

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.momentum.daily.app.AppContainer
import dev.momentum.daily.core.design.KiteCompanion
import dev.momentum.daily.core.design.KitePose
import dev.momentum.daily.core.design.MomentumPanel
import dev.momentum.daily.core.design.MomentumPrimaryButton
import dev.momentum.daily.core.design.MomentumSecondaryButton
import dev.momentum.daily.core.design.MomentumTheme
import dev.momentum.daily.core.design.ProtectionStatusChip
import dev.momentum.daily.core.design.SevenDayStatusStrip
import dev.momentum.daily.core.design.formatDurationMmSs
import dev.momentum.daily.core.design.toKitePose
import dev.momentum.daily.domain.ActivityCategory
import dev.momentum.daily.domain.DayPolicy
import dev.momentum.daily.domain.EnergyBand
import dev.momentum.daily.domain.Project
import dev.momentum.daily.domain.SessionPhase
import dev.momentum.daily.domain.StarterTemplates
import dev.momentum.daily.domain.StreakCalculator
import dev.momentum.daily.domain.WidgetPrivacyMode
import dev.momentum.daily.domain.WidgetStateResolver
import dev.momentum.daily.domain.WidgetStyle
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodayScreen(
    container: AppContainer,
    onOpenDiagnostics: () -> Unit,
    onOpenBreakChoice: () -> Unit,
    onOpenFocus: () -> Unit,
    onOpenProjects: () -> Unit,
    onOpenTaskSheetRequest: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val prefs by container.repository.preferences.collectAsStateWithLifecycle(initialValue = dev.momentum.daily.domain.UserPreferences())
    val streak by container.repository.streakProjection.collectAsStateWithLifecycle(initialValue = dev.momentum.daily.domain.StreakProjection())
    val projects by container.repository.projects.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeSession by container.repository.activeSession.collectAsStateWithLifecycle(initialValue = null)
    val caps by container.signalSource.capabilities.collectAsStateWithLifecycle()
    val events by container.repository.activityEvents.collectAsStateWithLifecycle(initialValue = emptyList())

    val now = container.clock.now()
    val zone = remember(prefs.homeZoneId) { runCatching { ZoneId.of(prefs.homeZoneId) }.getOrDefault(ZoneId.systemDefault()) }
    val todayDate = now.atZone(zone).toLocalDate()
    val dateHeader = remember(todayDate) { todayDate.format(DateTimeFormatter.ofPattern("EEEE, MMM d")) }

    val activeProject: Project? = projects.firstOrNull { it.id == prefs.activeProjectId } ?: projects.firstOrNull { it.status == dev.momentum.daily.domain.ProjectStatus.ACTIVE }
    var preferredEnergy by remember { mutableStateOf(EnergyBand.LOW) }
    val suggestedTask = remember(activeProject, preferredEnergy) {
        activeProject?.tasks
            ?.filter { !it.isDone }
            ?.sortedWith(compareBy<dev.momentum.daily.domain.ProjectTask> { if (it.energy == preferredEnergy) 0 else 1 }.thenBy { it.orderIndex })
            ?.firstOrNull()
    }

    var showSaveDialog by remember { mutableStateOf(onOpenTaskSheetRequest) }
    var showEnergyPicker by remember { mutableStateOf(false) }
    var draftOutput by remember { mutableStateOf("") }
    var draftError by remember { mutableStateOf<String?>(null) }
    var savingInFlight by remember { mutableStateOf(false) }
    var pendingOccurrenceId by remember { mutableStateOf<String?>(null) }
    var celebrateKey by remember { mutableStateOf<String?>(null) }
    var lastWinBanner by remember { mutableStateOf<String?>(null) }
    var offlineConfirmMode by remember { mutableStateOf(false) }

    val resolvedWidget = remember(streak, activeSession, prefs, suggestedTask, activeProject) {
        WidgetStateResolver.resolve(
            isLockedOrSafeDataMissing = false,
            activeSession = activeSession,
            streak = streak,
            now = now,
            zoneId = prefs.homeZoneId,
            nextTaskTitle = suggestedTask?.title,
            nextTaskId = suggestedTask?.id,
            nextTaskMinutes = suggestedTask?.minutes,
            projectProgressText = activeProject?.let { "${it.completedTaskCount}/${it.totalTaskCount}" },
            privacyMode = WidgetPrivacyMode.STANDARD,
            style = WidgetStyle.KITE_ILLUSTRATED,
            isQuietHours = prefs.quietHoursEnabled && DayPolicy.isInQuietHours(
                now, prefs.homeZoneId,
                prefs.quietStartHour, prefs.quietStartMinute,
                prefs.quietEndHour, prefs.quietEndMinute,
            ),
        )
    }

    val sevenDayCells = remember(streak, todayDate) {
        StreakCalculator.sevenDayStrip(streak, todayDate)
    }

    val todayCompletedEvent = events.firstOrNull { !it.isReversed && it.isQualifying && it.dateLabel == todayDate.toString() }

    val reduceMotionNow = MomentumTheme.reduceMotion
    // One-time celebration trigger keyed strictly by committed event ID.
    LaunchedEffect(lastWinBanner, reduceMotionNow) {
        if (lastWinBanner != null && prefs.hapticsEnabled && !reduceMotionNow) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    if (showSaveDialog) {
        val taskTitle = suggestedTask?.title ?: "Two-minute quick win"
        val taskOutputHint = suggestedTask?.expectedOutput ?: "One sentence or concrete note"
        AlertDialog(
            onDismissRequest = { if (!savingInFlight) showSaveDialog = false },
            title = { Text(taskTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Expected output: $taskOutputHint", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    suggestedTask?.smallerOption?.let { mini ->
                        Text("Smaller version: $mini", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !offlineConfirmMode,
                            onClick = { offlineConfirmMode = false },
                            label = { Text("Save note") },
                        )
                        FilterChip(
                            selected = offlineConfirmMode,
                            onClick = { offlineConfirmMode = true },
                            label = { Text("I did this offline") },
                        )
                    }
                    if (!offlineConfirmMode) {
                        OutlinedTextField(
                            value = draftOutput,
                            onValueChange = {
                                draftOutput = it
                                draftError = null
                            },
                            label = { Text("Your result") },
                            isError = draftError != null,
                            supportingText = draftError?.let { { Text(it) } },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !savingInFlight,
                    onClick = {
                        if (!offlineConfirmMode && draftOutput.trim().isEmpty()) {
                            draftError = "Write a short result, or choose “I did this offline”."
                            return@TextButton
                        }
                        val occId = pendingOccurrenceId ?: "occ-${suggestedTask?.id ?: "quick"}-${todayDate}-${UUID.randomUUID()}"
                        pendingOccurrenceId = occId
                        savingInFlight = true
                        scope.launch {
                            val res = container.repository.completeAction(
                                occurrenceId = occId,
                                category = if (offlineConfirmMode) ActivityCategory.OFFLINE_CONFIRMATION else ActivityCategory.TASK_OUTPUT,
                                title = taskTitle,
                                outputText = if (offlineConfirmMode) "" else draftOutput,
                                explicitConfirmation = true,
                                projectId = activeProject?.id,
                                taskId = suggestedTask?.id,
                            )
                            savingInFlight = false
                            res.onSuccess { out ->
                                showSaveDialog = false
                                draftOutput = ""
                                pendingOccurrenceId = null
                                val showCelebration = out.newlyEarnedDay && container.getCelebratedEventOnce(out.eventId)
                                if (showCelebration) celebrateKey = out.eventId
                                lastWinBanner = if (out.newlyEarnedDay) {
                                    "Saved! Day ${out.streakAfter.currentStreak} recorded."
                                } else {
                                    "Saved to your project."
                                }
                            }.onFailure { err ->
                                draftError = err.message
                            }
                        }
                    },
                ) { Text(if (savingInFlight) "Saving..." else "Save") }
            },
            dismissButton = {
                TextButton(enabled = !savingInFlight, onClick = { showSaveDialog = false }) { Text("Cancel") }
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header row: local date, selected goal, protection badge (taps → Diagnostics)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(dateHeader, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = activeProject?.title ?: "Today",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                    maxLines = 1,
                )
            }
            ProtectionStatusChip(
                label = caps.statusLabel,
                needsAttention = caps.statusLabel == "Needs attention",
                isActive = caps.statusLabel == "Monitoring active" || caps.statusLabel == "Usage insights active",
                onClick = onOpenDiagnostics,
            )
        }

        // Clock anomaly or grace explanation notices (gentle, never accusatory)
        if (streak.clockAnomalyDetected) {
            MomentumPanel {
                Text(
                    "Your phone clock moved backward recently. Momentum reconciled your days safely without deleting any saved work.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }
        if (streak.graceUsedYesterday && !prefs.graceExplanationShown) {
            MomentumPanel {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Your streak stayed safe yesterday using your free grace day.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { scope.launch { container.repository.updatePreferences { it.copy(graceExplanationShown = true) } } }) {
                        Text("OK")
                    }
                }
            }
        }
        if (streak.activeMilestoneDay != null) {
            MomentumPanel {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${streak.activeMilestoneDay} days together — milestone reached!",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        scope.launch { container.repository.acknowledgeMilestone(streak.activeMilestoneDay!!) }
                    }) { Text("Dismiss") }
                }
            }
        }

        // Kite hero + streak count + 7-day strip
        MomentumPanel {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KiteCompanion(
                        pose = if (lastWinBanner != null) KitePose.PROUD_EARNED else resolvedWidget.state.toKitePose(),
                        size = 86.dp,
                        celebrateTriggerKey = celebrateKey,
                        showCharacter = prefs.showMascot,
                        constellationCount = streak.currentStreak,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        if (prefs.showStreak) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = streak.currentStreak.toString(),
                                    style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (streak.currentStreak == 1) "day" else "days",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 4.dp),
                                )
                            }
                            Text(
                                text = when {
                                    streak.earnedToday -> "Done for today"
                                    streak.returningAfterGap -> "Welcome back. Pick up where you left off."
                                    streak.graceUsedYesterday -> "Your streak is safe"
                                    else -> "${streak.totalActiveDays} active days · ${streak.totalProtectedDays} protected"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Text(
                                text = if (streak.earnedToday) "Done for today" else "Choose your next five minutes",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                }
                if (prefs.showStreak) {
                    SevenDayStatusStrip(cells = sevenDayCells)
                }
            }
        }

        AnimatedVisibility(visible = lastWinBanner != null) {
            MomentumPanel {
                Text(
                    text = lastWinBanner.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MomentumTheme.extras.success,
                    modifier = Modifier
                        .padding(14.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }

        // Active session takes precedence over suggestions (§04)
        val liveSession = activeSession
        if (liveSession != null && (liveSession.phase == SessionPhase.ACTIVE || liveSession.phase == SessionPhase.SUSPENDED)) {
            MomentumPanel {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (liveSession.phase == SessionPhase.ACTIVE) "Session in progress" else "Session paused",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        "${formatDurationMmSs(liveSession.remainingSeconds)} remaining",
                        style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                    )
                    MomentumPrimaryButton("Open timer", modifier = Modifier.fillMaxWidth(), onClick = onOpenFocus)
                }
            }
        } else {
            // Primary next action card
            MomentumPanel {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val badge = when {
                        streak.earnedToday -> "Done for today · Optional extra step"
                        activeProject == null -> "Try a two-minute activity"
                        else -> "Your next step"
                    }
                    Text(badge, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = suggestedTask?.title ?: if (activeProject == null) "Name one small thing you’d like to make" else "Write one short reflection",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = if (streak.earnedToday && todayCompletedEvent != null) {
                            "Saved earlier: “${todayCompletedEvent.summary.take(80)}”"
                        } else {
                            val mins = suggestedTask?.minutes ?: 2
                            "$mins min · Fits ${preferredEnergy.name.lowercase()} energy"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    MomentumPrimaryButton(
                        text = if (suggestedTask != null) "${suggestedTask.actionVerb} now" else "Start 2-minute step",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            offlineConfirmMode = false
                            draftError = null
                            showSaveDialog = true
                        },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TextButton(onClick = { showEnergyPicker = !showEnergyPicker }) {
                            Text("Change energy (${preferredEnergy.name.lowercase()})")
                        }
                        if (activeProject == null) {
                            TextButton(onClick = onOpenProjects) { Text("Create project") }
                        }
                    }
                    AnimatedVisibility(visible = showEnergyPicker) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EnergyBand.entries.forEach { band ->
                                FilterChip(
                                    selected = preferredEnergy == band,
                                    onClick = {
                                        preferredEnergy = band
                                        showEnergyPicker = false
                                    },
                                    label = { Text(band.name.lowercase().replaceFirstChar { it.uppercase() }) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // "I need a break" always visible without scrolling on normal phones (§04)
        MomentumSecondaryButton(
            text = "I need a break",
            modifier = Modifier.fillMaxWidth(),
            onClick = onOpenBreakChoice,
        )

        if (activeProject == null && projects.isEmpty()) {
            MomentumPanel(modifier = Modifier.clickable {
                scope.launch {
                    val starter = StarterTemplates.instantiate(
                        StarterTemplates.requiredPaths.first(),
                        "proj-${UUID.randomUUID()}",
                        container.clock.now().toEpochMilli(),
                    )
                    container.repository.createProject(starter, makeActive = true)
                }
            }) {
                Column(Modifier.padding(16.dp)) {
                    Text("Want a quick starter project?", style = MaterialTheme.typography.titleMedium)
                    Text("Tap to add “Build a simple study timer” (editable, 3 short steps).", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}
