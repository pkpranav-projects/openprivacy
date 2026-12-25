package dev.momentum.daily.feature.focus

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.momentum.daily.app.AppContainer
import dev.momentum.daily.core.design.BreathingRippleHalo
import dev.momentum.daily.core.design.KiteCompanion
import dev.momentum.daily.core.design.KitePose
import dev.momentum.daily.core.design.MomentumPanel
import dev.momentum.daily.core.design.MomentumPrimaryButton
import dev.momentum.daily.core.design.MomentumSecondaryButton
import dev.momentum.daily.core.design.MomentumTheme
import dev.momentum.daily.core.design.StaggeredEntrance
import dev.momentum.daily.core.design.formatDurationMmSs
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import dev.momentum.daily.domain.ActivityCategory
import dev.momentum.daily.domain.EnergyBand
import dev.momentum.daily.domain.ExpressedNeed
import dev.momentum.daily.domain.ExperimentalContextualBandit
import dev.momentum.daily.domain.FeedbackRating
import dev.momentum.daily.domain.NextActionPlanner
import dev.momentum.daily.domain.SessionEvent
import dev.momentum.daily.domain.SessionKind
import dev.momentum.daily.domain.SessionPhase
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Focus, Recovery, and Intervention surface (§04, §10).
 * Supports 2/5/10/15/25/40/60 min + custom duration, calm tabular numerals, minimal mode,
 * pause/resume/stop early/add time/save result, honest partial progress, and accessible rest choices.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusScreen(
    container: AppContainer,
    openBreakSheetInitially: Boolean = false,
    onBreakModeChanged: (Boolean) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val prefs by container.repository.preferences.collectAsStateWithLifecycle(initialValue = dev.momentum.daily.domain.UserPreferences())
    val projects by container.repository.projects.collectAsStateWithLifecycle(initialValue = emptyList())
    val groups by container.repository.appGroups.collectAsStateWithLifecycle(initialValue = emptyList())
    val feedback by container.repository.feedbackHistory.collectAsStateWithLifecycle(initialValue = emptyList())
    val caps by container.signalSource.capabilities.collectAsStateWithLifecycle()
    val sessionState by container.sessionCoordinator.state.collectAsStateWithLifecycle()
    val active = sessionState.activeSession

    var selectedMinutes by remember { mutableIntStateOf(15) }
    var customMinutesText by remember { mutableStateOf("") }
    var selectedProjectId by remember { mutableStateOf<String?>(null) }
    var minimalMode by remember { mutableStateOf(false) }
    var resultNote by remember { mutableStateOf("") }
    var saveMessage by remember { mutableStateOf<String?>(null) }

    // Break / Intervention state
    var showBreakChoices by remember { mutableStateOf(openBreakSheetInitially) }
    LaunchedEffect(showBreakChoices) { onBreakModeChanged(showBreakChoices) }
    var selectedNeed by remember { mutableStateOf(ExpressedNeed.TIRED) }
    var recentShownIds by remember { mutableStateOf(listOf<String>()) }
    var pendingFeedbackAltId by remember { mutableStateOf<String?>(null) }

    // Live UI display tick (purely visual; SessionCoordinator + monotonic clock own state!)
    var uiTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(active?.sessionId, active?.phase) {
        while (active?.phase == SessionPhase.ACTIVE) {
            delay(1_000L)
            uiTick++
        }
    }

    val liveElapsedExtraSec = remember(active, uiTick) {
        if (active != null && active.phase == SessionPhase.ACTIVE && active.sliceStartMonotonicMs != null &&
            active.bootId == container.bootIdProvider.currentBootId()
        ) {
            ((container.monotonicClock.elapsedRealtimeMs() - active.sliceStartMonotonicMs!!).coerceAtLeast(0L) / 1000L).toInt()
        } else 0
    }
    val liveElapsedTotal = (active?.measuredActiveSeconds ?: 0) + liveElapsedExtraSec
    val liveRemaining = ((active?.plannedSeconds ?: (selectedMinutes * 60)) - liveElapsedTotal).coerceAtLeast(0)

    val bandit = remember { ExperimentalContextualBandit() }
    val baselineRanked = remember(selectedNeed, prefs, feedback, recentShownIds) {
        NextActionPlanner.rank(
            need = selectedNeed,
            energy = EnergyBand.LOW,
            pinnedIds = prefs.pinnedAlternativeIds,
            excludedIds = prefs.excludedAlternativeIds,
            recentShownIds = recentShownIds,
            feedbackHistory = feedback,
            requireSeated = prefs.requireSeatedAlternatives,
            requireNoSocial = prefs.requireNoSocialAlternatives,
            requireNoWriting = prefs.requireNoWritingAlternatives,
        )
    }

    val displayedAlternatives = remember(baselineRanked, prefs.experimentalBanditEnabled) {
        if (prefs.experimentalBanditEnabled) {
            bandit.rank(
                dev.momentum.daily.domain.BanditState(enabled = true),
                baselineRanked,
                prefs.excludedAlternativeIds,
            )
        } else {
            baselineRanked
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = if (showBreakChoices) "Choose what you need" else "Focus",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
            TextButton(onClick = { showBreakChoices = !showBreakChoices }) {
                Text(if (showBreakChoices) "Back to timer" else "I need a break")
            }
        }

        // Optional post-break feedback (§10, never required)
        pendingFeedbackAltId?.let { altId ->
            MomentumPanel {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Did this help? (Optional)", style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            FeedbackRating.YES to "Yes",
                            FeedbackRating.A_LITTLE to "A little",
                            FeedbackRating.NO to "No",
                            FeedbackRating.SKIP to "Skip",
                        ).forEach { (rating, label) ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    scope.launch {
                                        container.repository.recordFeedback(altId, rating)
                                        pendingFeedbackAltId = null
                                        if (rating == FeedbackRating.NO) {
                                            recentShownIds = recentShownIds + altId
                                            showBreakChoices = true
                                        }
                                    }
                                },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }
        }

        if (showBreakChoices) {
            Text("Pick what fits right now. A quiet free break is always available.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExpressedNeed.entries.forEach { need ->
                    FilterChip(
                        selected = selectedNeed == need,
                        onClick = { selectedNeed = need },
                        label = { Text(need.label) },
                    )
                }
            }
            if (displayedAlternatives.isEmpty()) {
                MomentumPanel {
                    Text(
                        "All matching suggestions are currently excluded by your settings. A quiet pause is always free.",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else {
                displayedAlternatives.take(3).forEachIndexed { idx, ranked ->
                    val alt = ranked.activity
                    StaggeredEntrance(index = idx) {
                        MomentumPanel(
                            tintColor = MomentumTheme.extras.restAccent,
                            borderColor = MomentumTheme.extras.restAccent.copy(alpha = 0.35f),
                            modifier = Modifier.clickable {
                                recentShownIds = recentShownIds + alt.id
                            },
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(alt.title, style = MaterialTheme.typography.titleMedium)
                                Text(alt.shortPrompt, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(100.dp))
                                        .background(MomentumTheme.extras.restContainer)
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text("Why: ${ranked.reason}", style = MaterialTheme.typography.labelMedium, color = MomentumTheme.extras.restAccent)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (alt.isNonTimedQualifying) {
                                        MomentumPrimaryButton("I did this", useRestAccent = true, onClick = {
                                            scope.launch {
                                                container.repository.completeAction(
                                                    occurrenceId = "rec-${alt.id}-${UUID.randomUUID()}",
                                                    category = ActivityCategory.RECOVERY_NONTIMED,
                                                    title = alt.title,
                                                    explicitConfirmation = true,
                                                    isPredefinedAccessibleRecovery = true,
                                                )
                                                pendingFeedbackAltId = alt.id
                                                saveMessage = "Completed “${alt.title}”. Counts as today’s win."
                                                showBreakChoices = false
                                            }
                                        })
                                    } else {
                                        MomentumPrimaryButton("Start ${alt.minutes} min", useRestAccent = true, onClick = {
                                            scope.launch {
                                                container.sessionCoordinator.dispatch(
                                                    SessionEvent.BeginFocus(
                                                        eventId = container.sessionCoordinator.newEventId("rec"),
                                                        wallEpochMs = container.sessionCoordinator.nowMs(),
                                                        monotonicMs = container.sessionCoordinator.monoMs(),
                                                        bootId = container.sessionCoordinator.bootId(),
                                                        sessionId = "rec-${alt.id}-${UUID.randomUUID()}",
                                                        durationSeconds = alt.minutes * 60,
                                                        kind = SessionKind.RECOVERY_SESSION,
                                                    ),
                                                )
                                                pendingFeedbackAltId = alt.id
                                                showBreakChoices = false
                                            }
                                        })
                                    }
                                    TextButton(onClick = { recentShownIds = recentShownIds + alt.id }) { Text("Different option") }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            return@Column
        }

        // Active or paused session view
        if (active != null && (active.phase == SessionPhase.ACTIVE || active.phase == SessionPhase.SUSPENDED || active.phase == SessionPhase.AT_LIMIT)) {
            MomentumPanel {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (!minimalMode) {
                        KiteCompanion(
                            pose = if (active.kind == SessionKind.RECOVERY_SESSION) KitePose.RESTING else KitePose.GLIDING_ACTIVE,
                            size = 84.dp,
                            showCharacter = prefs.showMascot,
                        )
                    }
                    Text(
                        text = when {
                            active.phase == SessionPhase.AT_LIMIT -> "Time’s up"
                            active.kind == SessionKind.RECOVERY_SESSION -> "Recovery session"
                            else -> "Focus session"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    val extras = MomentumTheme.extras
                    val reduceMotion = MomentumTheme.reduceMotion
                    val isRecovery = active.kind == SessionKind.RECOVERY_SESSION
                    val ringTrack = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    val ringStart = if (isRecovery) extras.restAccent else MaterialTheme.colorScheme.primary
                    val ringEnd = if (isRecovery) extras.restBright else extras.primaryBright
                    val progressFraction = (liveRemaining.toFloat() / active.plannedSeconds.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                    val animatedProgress by animateFloatAsState(
                        targetValue = progressFraction,
                        animationSpec = if (reduceMotion) tween(0) else spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
                        label = "focusSweep",
                    )
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(268.dp)) {
                        BreathingRippleHalo(
                            color = ringEnd,
                            modifier = Modifier.fillMaxSize(),
                            ringCount = 3,
                            active = active.phase == SessionPhase.ACTIVE,
                        )
                        Canvas(modifier = Modifier.size(214.dp)) {
                            val strokeW = 16.dp.toPx()
                            val stroke = Stroke(width = strokeW, cap = StrokeCap.Round)
                            val radius = (size.minDimension - strokeW) / 2f
                            val center = Offset(size.width / 2f, size.height / 2f)

                            // Soft center glow disk
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(ringEnd.copy(alpha = 0.16f), Color.Transparent),
                                    center = center,
                                    radius = radius * 1.05f,
                                ),
                                radius = radius * 1.05f,
                                center = center,
                            )

                            // Track ring
                            drawArc(
                                color = ringTrack,
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = stroke,
                            )

                            // Ambient outer glow stroke
                            if (animatedProgress > 0.005f) {
                                drawArc(
                                    color = ringEnd.copy(alpha = 0.28f),
                                    startAngle = -90f,
                                    sweepAngle = 360f * animatedProgress,
                                    useCenter = false,
                                    style = Stroke(width = strokeW + 10.dp.toPx(), cap = StrokeCap.Round),
                                )
                                // Crisp gradient active arc
                                drawArc(
                                    brush = Brush.sweepGradient(
                                        colors = listOf(ringEnd, ringStart, extras.starGoldBright, ringEnd),
                                    ),
                                    startAngle = -90f,
                                    sweepAngle = 360f * animatedProgress,
                                    useCenter = false,
                                    style = stroke,
                                )

                                // Orbiting luminous tip orb
                                val tipRad = (-90.0 + 360.0 * animatedProgress) * (PI / 180.0)
                                val tipOffset = Offset(
                                    x = center.x + (cos(tipRad) * radius).toFloat(),
                                    y = center.y + (sin(tipRad) * radius).toFloat(),
                                )
                                drawCircle(
                                    color = ringEnd.copy(alpha = 0.38f),
                                    radius = 16.dp.toPx(),
                                    center = tipOffset,
                                )
                                drawCircle(
                                    color = Color.White,
                                    radius = 6.dp.toPx(),
                                    center = tipOffset,
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = formatDurationMmSs(liveRemaining),
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontSize = 50.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                            Text(
                                text = "${(animatedProgress * 100).toInt()}% left",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        text = "${liveElapsedTotal / 60} min elapsed · ${if (active.isManualMode) "Manual timer" else "Observed break"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { minimalMode = !minimalMode }) {
                        Text(if (minimalMode) "Show Kite" else "Minimal mode")
                    }

                    if (active.phase == SessionPhase.ACTIVE) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MomentumSecondaryButton("Pause", modifier = Modifier.weight(1f), onClick = {
                                scope.launch {
                                    container.sessionCoordinator.dispatch(
                                        SessionEvent.PauseFocus(
                                            container.sessionCoordinator.newEventId("pause"),
                                            container.sessionCoordinator.nowMs(),
                                            container.sessionCoordinator.monoMs(),
                                            container.sessionCoordinator.bootId(),
                                        ),
                                    )
                                }
                            })
                            MomentumSecondaryButton("+2 min", modifier = Modifier.weight(1f), onClick = {
                                scope.launch {
                                    container.sessionCoordinator.dispatch(
                                        SessionEvent.Extend(
                                            container.sessionCoordinator.newEventId("ext"),
                                            container.sessionCoordinator.nowMs(),
                                            container.sessionCoordinator.monoMs(),
                                            container.sessionCoordinator.bootId(),
                                            expectedSessionId = active.sessionId,
                                            extraSeconds = 120,
                                        ),
                                    )
                                }
                            })
                        }
                    } else if (active.phase == SessionPhase.SUSPENDED) {
                        MomentumPrimaryButton("Resume", modifier = Modifier.fillMaxWidth(), onClick = {
                            scope.launch {
                                container.sessionCoordinator.dispatch(
                                    SessionEvent.ResumeFocus(
                                        container.sessionCoordinator.newEventId("resume"),
                                        container.sessionCoordinator.nowMs(),
                                        container.sessionCoordinator.monoMs(),
                                        container.sessionCoordinator.bootId(),
                                    ),
                                )
                            }
                        })
                    }

                    OutlinedTextField(
                        value = resultNote,
                        onValueChange = { resultNote = it },
                        label = { Text("What did you work on? (optional note)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MomentumPrimaryButton(
                        text = if (liveElapsedTotal >= 120 || resultNote.isNotBlank()) "Finish & save" else "Stop early (keeps note)",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val elapsedToSave = liveElapsedTotal
                            val kind = active.kind
                            val sid = active.sessionId
                            val pid = active.projectId
                            val tid = active.taskId
                            scope.launch {
                                container.sessionCoordinator.dispatch(
                                    SessionEvent.Stop(
                                        container.sessionCoordinator.newEventId("stop"),
                                        container.sessionCoordinator.nowMs(),
                                        container.sessionCoordinator.monoMs(),
                                        container.sessionCoordinator.bootId(),
                                    ),
                                )
                                if (elapsedToSave >= 120 || resultNote.isNotBlank()) {
                                    val cat = when {
                                        kind == SessionKind.RECOVERY_SESSION -> ActivityCategory.RECOVERY_TIMED
                                        elapsedToSave >= 120 -> ActivityCategory.FOCUS_INTERVAL
                                        else -> ActivityCategory.TASK_OUTPUT
                                    }
                                    val res = container.repository.completeAction(
                                        occurrenceId = "sess-$sid",
                                        category = cat,
                                        title = if (kind == SessionKind.RECOVERY_SESSION) "Recovery session" else "Focus session",
                                        outputText = resultNote,
                                        explicitConfirmation = true,
                                        activeSeconds = elapsedToSave,
                                        projectId = pid,
                                        taskId = tid,
                                        activityIdOverride = tid ?: sid,
                                    )
                                    res.onSuccess {
                                        saveMessage = if (it.newlyEarnedDay) "Saved! Today’s streak day earned." else "Session saved (${elapsedToSave / 60} min)."
                                    }.onFailure {
                                        saveMessage = "Stopped early (${elapsedToSave}s recorded as partial progress)."
                                    }
                                } else {
                                    saveMessage = "Stopped early (${elapsedToSave}s). Partial time preserved honestly — under 2 min does not count toward streak."
                                }
                                resultNote = ""
                            }
                        },
                    )
                }
            }
        } else {
            // Setup new Focus session
            saveMessage?.let { msg ->
                MomentumPanel {
                    Text(msg, modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
            MomentumPanel {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Duration", style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2, 5, 10, 15, 25, 40, 60).forEach { mins ->
                            FilterChip(
                                selected = selectedMinutes == mins && customMinutesText.isBlank(),
                                onClick = {
                                    selectedMinutes = mins
                                    customMinutesText = ""
                                },
                                label = { Text("$mins min") },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = customMinutesText,
                        onValueChange = { txt ->
                            customMinutesText = txt.filter { it.isDigit() }.take(3)
                            customMinutesText.toIntOrNull()?.let { if (it in 1..180) selectedMinutes = it }
                        },
                        label = { Text("Custom minutes (1–180)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )

                    if (projects.isNotEmpty()) {
                        Text("Optional project", style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = selectedProjectId == null,
                                onClick = { selectedProjectId = null },
                                label = { Text("None") },
                            )
                            projects.take(4).forEach { p ->
                                FilterChip(
                                    selected = selectedProjectId == p.id,
                                    onClick = { selectedProjectId = p.id },
                                    label = { Text(p.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                )
                            }
                        }
                    }

                    Text(
                        text = "Protection: ${caps.statusLabel}. " +
                            if (groups.isEmpty() || caps.statusLabel == "Manual") {
                                "Manual fallback active — Momentum tracks your voluntary session honestly without claiming other apps are blocked."
                            } else {
                                "Active rules apply to ${groups.count { it.enabled }} selected group(s)."
                            },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    MomentumPrimaryButton(
                        text = "Start $selectedMinutes-minute focus",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            saveMessage = null
                            val mins = customMinutesText.toIntOrNull()?.coerceIn(1, 180) ?: selectedMinutes
                            val linkedProject = projects.firstOrNull { it.id == selectedProjectId }
                            scope.launch {
                                container.sessionCoordinator.dispatch(
                                    SessionEvent.BeginFocus(
                                        eventId = container.sessionCoordinator.newEventId("focus"),
                                        wallEpochMs = container.sessionCoordinator.nowMs(),
                                        monotonicMs = container.sessionCoordinator.monoMs(),
                                        bootId = container.sessionCoordinator.bootId(),
                                        sessionId = "focus-${UUID.randomUUID()}",
                                        durationSeconds = mins * 60,
                                        projectId = linkedProject?.id,
                                        taskId = linkedProject?.nextTask?.id,
                                    ),
                                )
                            }
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
