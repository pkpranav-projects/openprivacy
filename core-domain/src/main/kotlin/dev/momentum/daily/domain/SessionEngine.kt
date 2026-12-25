package dev.momentum.daily.domain

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

@Serializable
enum class ProtectionMode {
    MANUAL,
    USAGE_INSIGHTS,
    ASSISTED_PAUSE,
    SCHEDULED_FOCUS,
}

@Serializable
data class ProtectionCapabilities(
    val flavor: String,
    val supportsUsageInsights: Boolean,
    val usageAccessGranted: Boolean,
    val supportsAssistedPause: Boolean,
    val accessibilityServiceEnabled: Boolean,
    val accessibilityConsentRecorded: Boolean,
    val notificationsGranted: Boolean,
    val lastObservationEpochMs: Long? = null,
    val lastObservationSource: String = "none",
) {
    val activeMode: ProtectionMode
        get() = when {
            supportsAssistedPause && accessibilityServiceEnabled && accessibilityConsentRecorded ->
                ProtectionMode.ASSISTED_PAUSE
            supportsUsageInsights && usageAccessGranted ->
                ProtectionMode.USAGE_INSIGHTS
            else ->
                ProtectionMode.MANUAL
        }

    val statusLabel: String
        get() = when {
            supportsAssistedPause && accessibilityServiceEnabled && accessibilityConsentRecorded ->
                "Monitoring active"
            supportsAssistedPause && accessibilityConsentRecorded && !accessibilityServiceEnabled ->
                "Needs attention"
            supportsUsageInsights && usageAccessGranted ->
                "Usage insights active"
            else ->
                "Manual"
        }
}

@Serializable
enum class LaunchPromptMode {
    OFF,
    LIGHT,
    DELIBERATE_PAUSE,
}

@Serializable
data class ScheduleWindow(
    val id: String,
    val label: String,
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int,
    val endMinute: Int,
    val daysOfWeekIso: Set<Int> = setOf(1, 2, 3, 4, 5, 6, 7),
    val breakDurationSeconds: Int = 300,
    val enabled: Boolean = true,
) {
    /** Evaluates whether this schedule covers [instant] in [zoneId], handling midnight wrap-around. */
    fun isActiveAt(instant: Instant, zoneId: ZoneId): Boolean {
        if (!enabled) return false
        val zdt = instant.atZone(zoneId)
        val localTime = zdt.toLocalTime()
        val start = LocalTime.of(startHour.coerceIn(0, 23), startMinute.coerceIn(0, 59))
        val end = LocalTime.of(endHour.coerceIn(0, 23), endMinute.coerceIn(0, 59))
        val dow = zdt.dayOfWeek.value
        val prevDow = zdt.minusDays(1).dayOfWeek.value
        return when {
            start == end -> dow in daysOfWeekIso
            start < end -> dow in daysOfWeekIso && !localTime.isBefore(start) && localTime.isBefore(end)
            else -> {
                // Overnight schedule (e.g. 22:00 -> 07:00): evening half uses start day; morning half uses prev day
                (dow in daysOfWeekIso && !localTime.isBefore(start)) ||
                    (prevDow in daysOfWeekIso && localTime.isBefore(end))
            }
        }
    }
}

@Serializable
data class AppGroupRule(
    val id: String,
    val label: String,
    val packageNames: Set<String> = emptySet(),
    val defaultBreakSeconds: Int = 300,
    val resumeGapSeconds: Int = 90,
    val dailyBudgetSeconds: Int? = null,
    val extensionSeconds: Int = 120,
    val maxExtensionsPerBreak: Int = 1,
    val launchPromptMode: LaunchPromptMode = LaunchPromptMode.LIGHT,
    val launchPauseSeconds: Int = 5,
    val schedules: List<ScheduleWindow> = emptyList(),
    val earnedEntertainmentAllowed: Boolean = false,
    val enabled: Boolean = true,
)

/**
 * Ensures single active timed group membership per package in v1 (§09).
 * If a package exists in another group, Move removes it from the old group first.
 */
object AppGroupMembershipPolicy {
    fun assignPackage(
        groups: List<AppGroupRule>,
        packageName: String,
        targetGroupId: String,
    ): List<AppGroupRule> {
        return groups.map { group ->
            if (group.id == targetGroupId) {
                group.copy(packageNames = group.packageNames + packageName)
            } else {
                group.copy(packageNames = group.packageNames - packageName)
            }
        }
    }

    fun findGroupForPackage(groups: List<AppGroupRule>, packageName: String): AppGroupRule? =
        groups.firstOrNull { it.enabled && packageName in it.packageNames }
}

@Serializable
enum class SessionKind {
    ENTERTAINMENT_BREAK,
    FOCUS_SESSION,
    RECOVERY_SESSION,
    EARNED_PASS,
}

@Serializable
enum class SessionPhase {
    IDLE,
    CHOOSING,
    ACTIVE,
    SUSPENDED,
    AT_LIMIT,
    OVERRIDDEN,
}

@Serializable
enum class SliceConfidence {
    VERIFIED_FOREGROUND,
    MANUAL_TIMER,
    AMBIGUOUS_UNKNOWN,
    PERMISSION_GAP,
    REBOOT_GAP,
}

@Serializable
data class SessionSlice(
    val sliceId: String,
    val sessionId: String,
    val groupId: String?,
    val packageName: String?,
    val dateLabel: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val activeSeconds: Int,
    val confidence: SliceConfidence,
)

@Serializable
data class SessionRecord(
    val sessionId: String,
    val kind: SessionKind,
    val groupId: String? = null,
    val projectId: String? = null,
    val taskId: String? = null,
    val activePackage: String? = null,
    val phase: SessionPhase = SessionPhase.IDLE,
    val revision: Long = 0L,
    val plannedSeconds: Int = 300,
    val originalPlannedSeconds: Int = 300,
    val measuredActiveSeconds: Int = 0,
    val measuredByPackage: Map<String, Int> = emptyMap(),
    val extensionUsedCount: Int = 0,
    val extensionSecondsGranted: Int = 0,
    val overrideExpiresEpochMs: Long? = null,
    val bootId: String? = null,
    val sliceStartMonotonicMs: Long? = null,
    val sliceStartWallEpochMs: Long? = null,
    val suspendedAtMonotonicMs: Long? = null,
    val suspendedAtWallEpochMs: Long? = null,
    val limitReachedEpochMs: Long? = null,
    val intentionNote: String = "",
    val focusContinuesScreenOff: Boolean = true,
    val isExhausted: Boolean = false,
    val isManualMode: Boolean = false,
    val coverageGapRecorded: Boolean = false,
    val reservationId: String? = null,
) {
    val remainingSeconds: Int
        get() = (plannedSeconds - measuredActiveSeconds).coerceAtLeast(0)

    val overrunSeconds: Int
        get() = (measuredActiveSeconds - originalPlannedSeconds).coerceAtLeast(0)

    fun packageBreakdownMinutes(): List<Pair<String, Int>> =
        measuredByPackage.entries
            .filter { it.value > 0 }
            .sortedByDescending { it.value }
            .map { it.key to ((it.value + 59) / 60).coerceAtLeast(1) }
}

@Serializable
data class RapidReturnTracker(
    val returnTimestampsMs: List<Long> = emptyList(),
    val distinctAppVisits: List<Pair<Long, String>> = emptyList(),
    val lastSuggestionDismissEpochMs: Long? = null,
) {
    /** §09 escalation heuristic: 3 rapid returns within 10 min OR 3 distinct selected apps in 5 min. */
    fun shouldSuggestStrongerPause(nowEpochMs: Long): Boolean {
        val tenMinAgo = nowEpochMs - 600_000L
        val fiveMinAgo = nowEpochMs - 300_000L
        val recentReturns = returnTimestampsMs.count { it >= tenMinAgo }
        val distinctRecent = distinctAppVisits.filter { it.first >= fiveMinAgo }.map { it.second }.toSet().size
        return recentReturns >= 3 || distinctRecent >= 3
    }

    fun isInSuggestionQuietPeriod(nowEpochMs: Long, quietPeriodMs: Long = 600_000L): Boolean {
        val last = lastSuggestionDismissEpochMs ?: return false
        return (nowEpochMs - last) in 0 until quietPeriodMs
    }

    fun recordReturn(nowEpochMs: Long, packageName: String): RapidReturnTracker {
        val tenMinAgo = nowEpochMs - 600_000L
        val prunedReturns = (returnTimestampsMs + nowEpochMs).filter { it >= tenMinAgo }
        val prunedVisits = (distinctAppVisits + (nowEpochMs to packageName)).filter { it.first >= tenMinAgo }
        return copy(returnTimestampsMs = prunedReturns, distinctAppVisits = prunedVisits)
    }
}

@Serializable
sealed interface SessionEvent {
    val eventId: String
    val wallEpochMs: Long
    val monotonicMs: Long
    val bootId: String

    @Serializable
    data class EnterSelected(
        override val eventId: String,
        override val wallEpochMs: Long,
        override val monotonicMs: Long,
        override val bootId: String,
        val packageName: String,
        val groupId: String,
        val isAmbiguousMultiWindow: Boolean = false,
    ) : SessionEvent

    @Serializable
    data class LeaveSelected(
        override val eventId: String,
        override val wallEpochMs: Long,
        override val monotonicMs: Long,
        override val bootId: String,
        val packageName: String? = null,
    ) : SessionEvent

    @Serializable
    data class EnterExcluded(
        override val eventId: String,
        override val wallEpochMs: Long,
        override val monotonicMs: Long,
        override val bootId: String,
        val reason: String,
    ) : SessionEvent

    @Serializable
    data class ScreenOff(
        override val eventId: String,
        override val wallEpochMs: Long,
        override val monotonicMs: Long,
        override val bootId: String,
    ) : SessionEvent

    @Serializable
    data class Unlock(
        override val eventId: String,
        override val wallEpochMs: Long,
        override val monotonicMs: Long,
        override val bootId: String,
    ) : SessionEvent

    @Serializable
    data class BeginBreak(
        override val eventId: String,
        override val wallEpochMs: Long,
        override val monotonicMs: Long,
        override val bootId: String,
        val sessionId: String,
        val groupId: String,
        val packageName: String? = null,
        val durationSeconds: Int,
        val intentionNote: String = "",
        val isManualMode: Boolean = false,
        val reservationId: String? = null,
    ) : SessionEvent

    @Serializable
    data class BeginFocus(
        override val eventId: String,
        override val wallEpochMs: Long,
        override val monotonicMs: Long,
        override val bootId: String,
        val sessionId: String,
        val durationSeconds: Int,
        val projectId: String? = null,
        val taskId: String? = null,
        val focusContinuesScreenOff: Boolean = true,
        val kind: SessionKind = SessionKind.FOCUS_SESSION,
    ) : SessionEvent

    @Serializable
    data class PauseFocus(
        override val eventId: String,
        override val wallEpochMs: Long,
        override val monotonicMs: Long,
        override val bootId: String,
    ) : SessionEvent

    @Serializable
    data class ResumeFocus(
        override val eventId: String,
        override val wallEpochMs: Long,
        override val monotonicMs: Long,
        override val bootId: String,
    ) : SessionEvent

    @Serializable
    data class DeadlineReached(
        override val eventId: String,
        override val wallEpochMs: Long,
        override val monotonicMs: Long,
        override val bootId: String,
        val expectedSessionId: String,
        val expectedRevision: Long,
    ) : SessionEvent

    @Serializable
    data class Extend(
        override val eventId: String,
        override val wallEpochMs: Long,
        override val monotonicMs: Long,
        override val bootId: String,
        val expectedSessionId: String,
        val extraSeconds: Int,
    ) : SessionEvent

    @Serializable
    data class Override(
        override val eventId: String,
        override val wallEpochMs: Long,
        override val monotonicMs: Long,
        override val bootId: String,
        val durationSeconds: Int,
        val reason: String = "",
    ) : SessionEvent

    @Serializable
    data class StartAlternative(
        override val eventId: String,
        override val wallEpochMs: Long,
        override val monotonicMs: Long,
        override val bootId: String,
        val alternativeId: String,
    ) : SessionEvent

    @Serializable
    data class Stop(
        override val eventId: String,
        override val wallEpochMs: Long,
        override val monotonicMs: Long,
        override val bootId: String,
        val dismissSuggestionQuietPeriod: Boolean = false,
    ) : SessionEvent

    @Serializable
    data class PermissionLost(
        override val eventId: String,
        override val wallEpochMs: Long,
        override val monotonicMs: Long,
        override val bootId: String,
        val reason: String = "revoked",
    ) : SessionEvent

    @Serializable
    data class Reboot(
        override val eventId: String,
        override val wallEpochMs: Long,
        override val monotonicMs: Long,
        override val bootId: String,
    ) : SessionEvent
}

@Serializable
sealed interface SessionEffect {
    val effectId: String

    @Serializable
    data class ShowLaunchPrompt(
        override val effectId: String,
        val groupId: String,
        val packageName: String,
        val escalationAdvice: Boolean,
    ) : SessionEffect

    @Serializable
    data class ShowLimitScreen(
        override val effectId: String,
        val sessionId: String,
        val revision: Long,
        val groupId: String?,
        val measuredByPackage: Map<String, Int>,
        val plannedSeconds: Int,
    ) : SessionEffect

    @Serializable
    data class RemoveIntervention(
        override val effectId: String,
        val reason: String,
    ) : SessionEffect

    @Serializable
    data class ScheduleDeadline(
        override val effectId: String,
        val sessionId: String,
        val revision: Long,
        val delayMs: Long,
    ) : SessionEffect

    @Serializable
    data class CancelDeadline(
        override val effectId: String,
        val sessionId: String,
    ) : SessionEffect

    @Serializable
    data class PersistSlice(
        override val effectId: String,
        val slice: SessionSlice,
    ) : SessionEffect

    @Serializable
    data class SettleReservation(
        override val effectId: String,
        val reservationId: String,
        val spentSeconds: Int,
    ) : SessionEffect

    @Serializable
    data class RouteToAlternative(
        override val effectId: String,
        val alternativeId: String,
    ) : SessionEffect

    @Serializable
    data class DowngradeCoverage(
        override val effectId: String,
        val reason: String,
    ) : SessionEffect
}

data class SessionState(
    val activeSession: SessionRecord? = null,
    val processedEventIds: Set<String> = emptySet(),
    val dailyUsedByGroup: Map<String, Int> = emptyMap(),
    val dailyUsedDateLabel: String? = null,
    val rapidReturnTracker: RapidReturnTracker = RapidReturnTracker(),
    val isLockedOrScreenOff: Boolean = false,
    val permissionsActive: Boolean = true,
)

data class ReducerResult(
    val state: SessionState,
    val effects: List<SessionEffect>,
    val rejectedDuplicateOrStale: Boolean = false,
)

/**
 * Pure, deterministic session reducer implementing §09 state machine and invariants.
 * Zero Android dependencies — directly runnable in JVM unit tests and property checks.
 */
object SessionReducer {

    private const val MAX_PROCESSED_IDS = 512

    fun handle(
        event: SessionEvent,
        state: SessionState,
        groups: Map<String, AppGroupRule>,
        zoneId: ZoneId,
        hasActiveInterventionPermission: Boolean = state.permissionsActive,
    ): ReducerResult {
        // 1. Reject duplicate event IDs unconditionally (idempotency).
        if (event.eventId in state.processedEventIds) {
            return ReducerResult(state, emptyList(), rejectedDuplicateOrStale = true)
        }

        val effects = mutableListOf<SessionEffect>()
        val eventDate = Instant.ofEpochMilli(event.wallEpochMs).atZone(zoneId).toLocalDate().toString()
        val dailyUsed = if (state.dailyUsedDateLabel == eventDate) state.dailyUsedByGroup else emptyMap()
        val updatedProcessed = (state.processedEventIds + event.eventId).toList().takeLast(MAX_PROCESSED_IDS).toSet()

        var working = state.copy(
            processedEventIds = updatedProcessed,
            dailyUsedByGroup = dailyUsed,
            dailyUsedDateLabel = eventDate,
            permissionsActive = hasActiveInterventionPermission,
        )

        // Handle stale deadline callback rejection before touching active slice.
        if (event is SessionEvent.DeadlineReached) {
            val active = working.activeSession
            if (active == null ||
                active.sessionId != event.expectedSessionId ||
                active.revision != event.expectedRevision ||
                active.phase != SessionPhase.ACTIVE
            ) {
                return ReducerResult(working, emptyList(), rejectedDuplicateOrStale = true)
            }
        }

        // Handle stale extension callback rejection.
        if (event is SessionEvent.Extend) {
            val active = working.activeSession
            if (active == null || active.sessionId != event.expectedSessionId) {
                return ReducerResult(working, emptyList(), rejectedDuplicateOrStale = true)
            }
        }

        // 2. Settle any currently known active slice up to the event timestamp.
        working = settleActiveSliceIfRunning(working, event, zoneId, effects)

        return when (event) {
            is SessionEvent.PermissionLost -> {
                val active = working.activeSession
                if (active != null) {
                    effects += SessionEffect.CancelDeadline("${event.eventId}:cancel", active.sessionId)
                    effects += SessionEffect.RemoveIntervention("${event.eventId}:remove", event.reason)
                    effects += SessionEffect.DowngradeCoverage("${event.eventId}:downgrade", event.reason)
                    val paused = active.copy(
                        phase = if (active.isManualMode) active.phase else SessionPhase.SUSPENDED,
                        sliceStartMonotonicMs = null,
                        sliceStartWallEpochMs = null,
                        suspendedAtMonotonicMs = event.monotonicMs,
                        suspendedAtWallEpochMs = event.wallEpochMs,
                        coverageGapRecorded = true,
                        revision = active.revision + 1,
                    )
                    working = working.copy(activeSession = paused, permissionsActive = false)
                } else {
                    effects += SessionEffect.RemoveIntervention("${event.eventId}:remove", event.reason)
                    effects += SessionEffect.DowngradeCoverage("${event.eventId}:downgrade", event.reason)
                    working = working.copy(permissionsActive = false)
                }
                ReducerResult(working, effects)
            }

            is SessionEvent.Reboot -> {
                val active = working.activeSession
                if (active != null) {
                    effects += SessionEffect.CancelDeadline("${event.eventId}:cancel", active.sessionId)
                    effects += SessionEffect.RemoveIntervention("${event.eventId}:remove", "reboot")
                    val reconciled = active.copy(
                        phase = SessionPhase.SUSPENDED,
                        bootId = event.bootId,
                        sliceStartMonotonicMs = null,
                        sliceStartWallEpochMs = null,
                        suspendedAtMonotonicMs = event.monotonicMs,
                        suspendedAtWallEpochMs = event.wallEpochMs,
                        coverageGapRecorded = true,
                        revision = active.revision + 1,
                    )
                    working = working.copy(activeSession = reconciled)
                }
                ReducerResult(working, effects)
            }

            is SessionEvent.EnterExcluded -> {
                effects += SessionEffect.RemoveIntervention("${event.eventId}:remove", event.reason)
                val active = working.activeSession
                if (active != null && active.phase != SessionPhase.IDLE &&
                    active.kind != SessionKind.FOCUS_SESSION && active.kind != SessionKind.RECOVERY_SESSION
                ) {
                    effects += SessionEffect.CancelDeadline("${event.eventId}:cancel", active.sessionId)
                    working = working.copy(
                        activeSession = active.copy(
                            phase = SessionPhase.SUSPENDED,
                            activePackage = null,
                            sliceStartMonotonicMs = null,
                            sliceStartWallEpochMs = null,
                            suspendedAtMonotonicMs = event.monotonicMs,
                            suspendedAtWallEpochMs = event.wallEpochMs,
                            revision = active.revision + 1,
                        ),
                    )
                }
                ReducerResult(working, effects)
            }

            is SessionEvent.ScreenOff -> {
                val active = working.activeSession
                working = working.copy(isLockedOrScreenOff = true)
                effects += SessionEffect.RemoveIntervention("${event.eventId}:remove", "screen_off")
                if (active != null && active.phase == SessionPhase.ACTIVE) {
                    val keepRunning = (active.kind == SessionKind.FOCUS_SESSION ||
                        active.kind == SessionKind.RECOVERY_SESSION) && active.focusContinuesScreenOff
                    if (!keepRunning) {
                        effects += SessionEffect.CancelDeadline("${event.eventId}:cancel", active.sessionId)
                        working = working.copy(
                            activeSession = active.copy(
                                phase = SessionPhase.SUSPENDED,
                                sliceStartMonotonicMs = null,
                                sliceStartWallEpochMs = null,
                                suspendedAtMonotonicMs = event.monotonicMs,
                                suspendedAtWallEpochMs = event.wallEpochMs,
                                revision = active.revision + 1,
                            ),
                        )
                    } else {
                        // Re-anchor monotonic start so next slice continues cleanly
                        working = working.copy(
                            activeSession = active.copy(
                                sliceStartMonotonicMs = event.monotonicMs,
                                sliceStartWallEpochMs = event.wallEpochMs,
                                bootId = event.bootId,
                            ),
                        )
                    }
                }
                ReducerResult(working, effects)
            }

            is SessionEvent.Unlock -> {
                ReducerResult(working.copy(isLockedOrScreenOff = false), effects)
            }

            is SessionEvent.LeaveSelected -> {
                val active = working.activeSession
                effects += SessionEffect.RemoveIntervention("${event.eventId}:remove", "left_selected")
                if (active != null && active.phase == SessionPhase.ACTIVE &&
                    active.kind != SessionKind.FOCUS_SESSION && active.kind != SessionKind.RECOVERY_SESSION
                ) {
                    effects += SessionEffect.CancelDeadline("${event.eventId}:cancel", active.sessionId)
                    working = working.copy(
                        activeSession = active.copy(
                            phase = SessionPhase.SUSPENDED,
                            activePackage = null,
                            sliceStartMonotonicMs = null,
                            sliceStartWallEpochMs = null,
                            suspendedAtMonotonicMs = event.monotonicMs,
                            suspendedAtWallEpochMs = event.wallEpochMs,
                            revision = active.revision + 1,
                        ),
                    )
                }
                ReducerResult(working, effects)
            }

            is SessionEvent.EnterSelected -> {
                if (event.isAmbiguousMultiWindow || working.isLockedOrScreenOff || !working.permissionsActive) {
                    // Fail open when target is uncertain, locked, or unauthorized.
                    effects += SessionEffect.RemoveIntervention("${event.eventId}:remove", "uncertain_or_unauthorized")
                    val active = working.activeSession
                    if (active != null && active.phase == SessionPhase.ACTIVE &&
                        active.kind == SessionKind.ENTERTAINMENT_BREAK
                    ) {
                        effects += SessionEffect.CancelDeadline("${event.eventId}:cancel", active.sessionId)
                        working = working.copy(
                            activeSession = active.copy(
                                phase = SessionPhase.SUSPENDED,
                                coverageGapRecorded = event.isAmbiguousMultiWindow || active.coverageGapRecorded,
                                sliceStartMonotonicMs = null,
                                sliceStartWallEpochMs = null,
                                suspendedAtMonotonicMs = event.monotonicMs,
                                suspendedAtWallEpochMs = event.wallEpochMs,
                                revision = active.revision + 1,
                            ),
                        )
                    }
                    return ReducerResult(working, effects)
                }

                val group = groups[event.groupId]
                    ?: return ReducerResult(working, effects)

                // Deduplicate repeated transitions inside the same active package.
                val active = working.activeSession
                if (active != null && active.phase == SessionPhase.ACTIVE &&
                    active.groupId == event.groupId && active.activePackage == event.packageName
                ) {
                    if (active.remainingSeconds <= 0 &&
                        (active.kind == SessionKind.ENTERTAINMENT_BREAK || active.kind == SessionKind.EARNED_PASS)
                    ) {
                        val rev = active.revision + 1
                        val atLimit = active.copy(
                            phase = SessionPhase.AT_LIMIT,
                            isExhausted = true,
                            limitReachedEpochMs = event.wallEpochMs,
                            sliceStartMonotonicMs = null,
                            sliceStartWallEpochMs = null,
                            revision = rev,
                        )
                        effects += SessionEffect.CancelDeadline("${event.eventId}:cancel", atLimit.sessionId)
                        effects += SessionEffect.ShowLimitScreen(
                            "${event.eventId}:limit",
                            atLimit.sessionId,
                            rev,
                            group.id,
                            atLimit.measuredByPackage,
                            atLimit.plannedSeconds,
                        )
                        return ReducerResult(working.copy(activeSession = atLimit), effects)
                    }
                    // Just continue measuring from the new anchor after settling above.
                    val reAnchored = active.copy(
                        sliceStartMonotonicMs = event.monotonicMs,
                        sliceStartWallEpochMs = event.wallEpochMs,
                        bootId = event.bootId,
                    )
                    return ReducerResult(working.copy(activeSession = reAnchored), effects)
                }

                // Active owner override? Respect it until expiry.
                if (active != null && active.phase == SessionPhase.OVERRIDDEN &&
                    active.overrideExpiresEpochMs != null && event.wallEpochMs < active.overrideExpiresEpochMs
                ) {
                    return ReducerResult(
                        working.copy(activeSession = active.copy(activePackage = event.packageName)),
                        effects,
                    )
                }

                // Check daily budget ceiling first.
                val groupDailyUsed = working.dailyUsedByGroup[group.id] ?: 0
                val dailyBudgetExhausted = group.dailyBudgetSeconds != null && groupDailyUsed >= group.dailyBudgetSeconds
                if (dailyBudgetExhausted) {
                    val rev = (active?.revision ?: 0L) + 1L
                    val atLimit = (active ?: SessionRecord(
                        sessionId = "budget-${event.eventId}",
                        kind = SessionKind.ENTERTAINMENT_BREAK,
                        groupId = group.id,
                        plannedSeconds = 0,
                        originalPlannedSeconds = 0,
                    )).copy(
                        phase = SessionPhase.AT_LIMIT,
                        activePackage = event.packageName,
                        isExhausted = true,
                        revision = rev,
                        limitReachedEpochMs = event.wallEpochMs,
                        sliceStartMonotonicMs = null,
                        sliceStartWallEpochMs = null,
                    )
                    effects += SessionEffect.ShowLimitScreen(
                        "${event.eventId}:limit",
                        atLimit.sessionId,
                        rev,
                        group.id,
                        atLimit.measuredByPackage,
                        atLimit.plannedSeconds,
                    )
                    return ReducerResult(working.copy(activeSession = atLimit), effects)
                }

                // Record rapid return heuristic.
                val tracker = working.rapidReturnTracker.recordReturn(event.wallEpochMs, event.packageName)
                working = working.copy(rapidReturnTracker = tracker)

                // Moving between two different apps in the same active break preserves remaining time.
                if (active != null && active.phase == SessionPhase.ACTIVE &&
                    active.groupId == event.groupId &&
                    (active.kind == SessionKind.ENTERTAINMENT_BREAK || active.kind == SessionKind.EARNED_PASS)
                ) {
                    val rev = active.revision + 1
                    val updated = active.copy(
                        activePackage = event.packageName,
                        sliceStartMonotonicMs = event.monotonicMs,
                        sliceStartWallEpochMs = event.wallEpochMs,
                        bootId = event.bootId,
                        revision = rev,
                    )
                    if (updated.remainingSeconds <= 0) {
                        val atLimit = updated.copy(
                            phase = SessionPhase.AT_LIMIT,
                            isExhausted = true,
                            limitReachedEpochMs = event.wallEpochMs,
                            sliceStartMonotonicMs = null,
                            sliceStartWallEpochMs = null,
                        )
                        effects += SessionEffect.CancelDeadline("${event.eventId}:cancel", atLimit.sessionId)
                        effects += SessionEffect.ShowLimitScreen(
                            "${event.eventId}:limit",
                            atLimit.sessionId,
                            rev,
                            group.id,
                            atLimit.measuredByPackage,
                            atLimit.plannedSeconds,
                        )
                        return ReducerResult(working.copy(activeSession = atLimit), effects)
                    }
                    effects += SessionEffect.CancelDeadline("${event.eventId}:cancel", updated.sessionId)
                    effects += SessionEffect.ScheduleDeadline(
                        "${event.eventId}:deadline",
                        updated.sessionId,
                        rev,
                        updated.remainingSeconds * 1000L,
                    )
                    return ReducerResult(working.copy(activeSession = updated), effects)
                }

                // Returning to a suspended break in the same group within resumeGapSeconds.
                if (active != null && active.phase == SessionPhase.SUSPENDED &&
                    active.groupId == event.groupId &&
                    (active.kind == SessionKind.ENTERTAINMENT_BREAK || active.kind == SessionKind.EARNED_PASS)
                ) {
                    val sameBoot = active.bootId == event.bootId
                    val suspendedAt = active.suspendedAtMonotonicMs
                    val gapMs = if (sameBoot && suspendedAt != null) {
                        (event.monotonicMs - suspendedAt).coerceAtLeast(0L)
                    } else {
                        Long.MAX_VALUE
                    }
                    val withinGap = gapMs <= group.resumeGapSeconds * 1000L

                    if (active.isExhausted || active.remainingSeconds <= 0) {
                        val rev = active.revision + 1
                        val atLimit = active.copy(
                            phase = SessionPhase.AT_LIMIT,
                            activePackage = event.packageName,
                            isExhausted = true,
                            revision = rev,
                            limitReachedEpochMs = event.wallEpochMs,
                        )
                        effects += SessionEffect.ShowLimitScreen(
                            "${event.eventId}:limit",
                            atLimit.sessionId,
                            rev,
                            group.id,
                            atLimit.measuredByPackage,
                            atLimit.plannedSeconds,
                        )
                        return ReducerResult(working.copy(activeSession = atLimit), effects)
                    }

                    if (withinGap) {
                        val rev = active.revision + 1
                        val resumed = active.copy(
                            phase = SessionPhase.ACTIVE,
                            activePackage = event.packageName,
                            bootId = event.bootId,
                            sliceStartMonotonicMs = event.monotonicMs,
                            sliceStartWallEpochMs = event.wallEpochMs,
                            suspendedAtMonotonicMs = null,
                            suspendedAtWallEpochMs = null,
                            revision = rev,
                        )
                        effects += SessionEffect.ScheduleDeadline(
                            "${event.eventId}:deadline",
                            resumed.sessionId,
                            rev,
                            resumed.remainingSeconds * 1000L,
                        )
                        return ReducerResult(working.copy(activeSession = resumed), effects)
                    }
                    // Longer gap than 90s while not exhausted: require a fresh intentional choice (do not erase daily limit).
                }

                // Moving from one group to a different group closes the prior session cleanly.
                if (active != null && active.groupId != null && active.groupId != event.groupId) {
                    effects += SessionEffect.CancelDeadline("${event.eventId}:cancel", active.sessionId)
                    active.reservationId?.let { resId ->
                        effects += SessionEffect.SettleReservation("${event.eventId}:settle", resId, active.measuredActiveSeconds)
                    }
                }

                // At limit in same group: keep limit screen until explicit choice.
                if (active != null && active.phase == SessionPhase.AT_LIMIT && active.groupId == event.groupId) {
                    effects += SessionEffect.ShowLimitScreen(
                        "${event.eventId}:limit",
                        active.sessionId,
                        active.revision,
                        group.id,
                        active.measuredByPackage,
                        active.plannedSeconds,
                    )
                    return ReducerResult(working, effects)
                }

                // Start choosing prompt or direct break.
                val escalate = tracker.shouldSuggestStrongerPause(event.wallEpochMs) &&
                    !tracker.isInSuggestionQuietPeriod(event.wallEpochMs)
                val rev = (active?.revision ?: 0L) + 1L
                val newSession = SessionRecord(
                    sessionId = "brk-${event.eventId}",
                    kind = SessionKind.ENTERTAINMENT_BREAK,
                    groupId = group.id,
                    activePackage = event.packageName,
                    phase = if (group.launchPromptMode == LaunchPromptMode.OFF) SessionPhase.ACTIVE else SessionPhase.CHOOSING,
                    revision = rev,
                    plannedSeconds = group.defaultBreakSeconds,
                    originalPlannedSeconds = group.defaultBreakSeconds,
                    bootId = event.bootId,
                    sliceStartMonotonicMs = if (group.launchPromptMode == LaunchPromptMode.OFF) event.monotonicMs else null,
                    sliceStartWallEpochMs = if (group.launchPromptMode == LaunchPromptMode.OFF) event.wallEpochMs else null,
                )
                if (group.launchPromptMode == LaunchPromptMode.OFF) {
                    effects += SessionEffect.ScheduleDeadline(
                        "${event.eventId}:deadline",
                        newSession.sessionId,
                        rev,
                        newSession.plannedSeconds * 1000L,
                    )
                } else {
                    effects += SessionEffect.ShowLaunchPrompt(
                        "${event.eventId}:prompt",
                        group.id,
                        event.packageName,
                        escalate,
                    )
                }
                ReducerResult(working.copy(activeSession = newSession), effects)
            }

            is SessionEvent.BeginBreak -> {
                val active = working.activeSession
                if (active != null) {
                    effects += SessionEffect.CancelDeadline("${event.eventId}:cancel", active.sessionId)
                    effects += SessionEffect.RemoveIntervention("${event.eventId}:remove", "begin_break")
                }
                val duration = event.durationSeconds.coerceAtLeast(30)
                val rev = (active?.revision ?: 0L) + 1L
                val kind = if (event.reservationId != null) SessionKind.EARNED_PASS else SessionKind.ENTERTAINMENT_BREAK
                val started = SessionRecord(
                    sessionId = event.sessionId,
                    kind = kind,
                    groupId = event.groupId,
                    activePackage = event.packageName,
                    phase = SessionPhase.ACTIVE,
                    revision = rev,
                    plannedSeconds = duration,
                    originalPlannedSeconds = duration,
                    bootId = event.bootId,
                    sliceStartMonotonicMs = event.monotonicMs,
                    sliceStartWallEpochMs = event.wallEpochMs,
                    intentionNote = event.intentionNote.take(240),
                    isManualMode = event.isManualMode,
                    reservationId = event.reservationId,
                )
                effects += SessionEffect.ScheduleDeadline(
                    "${event.eventId}:deadline",
                    started.sessionId,
                    rev,
                    duration * 1000L,
                )
                ReducerResult(working.copy(activeSession = started), effects)
            }

            is SessionEvent.BeginFocus -> {
                // Prevent duplicate focus timer on double tap.
                val existing = working.activeSession
                if (existing != null &&
                    (existing.kind == SessionKind.FOCUS_SESSION || existing.kind == SessionKind.RECOVERY_SESSION) &&
                    existing.phase == SessionPhase.ACTIVE
                ) {
                    return ReducerResult(working, emptyList(), rejectedDuplicateOrStale = true)
                }
                if (existing != null) {
                    effects += SessionEffect.CancelDeadline("${event.eventId}:cancel", existing.sessionId)
                }
                val duration = event.durationSeconds.coerceAtLeast(60)
                val rev = (existing?.revision ?: 0L) + 1L
                val started = SessionRecord(
                    sessionId = event.sessionId,
                    kind = event.kind,
                    projectId = event.projectId,
                    taskId = event.taskId,
                    phase = SessionPhase.ACTIVE,
                    revision = rev,
                    plannedSeconds = duration,
                    originalPlannedSeconds = duration,
                    bootId = event.bootId,
                    sliceStartMonotonicMs = event.monotonicMs,
                    sliceStartWallEpochMs = event.wallEpochMs,
                    focusContinuesScreenOff = event.focusContinuesScreenOff,
                    isManualMode = true,
                )
                effects += SessionEffect.ScheduleDeadline(
                    "${event.eventId}:deadline",
                    started.sessionId,
                    rev,
                    duration * 1000L,
                )
                ReducerResult(working.copy(activeSession = started), effects)
            }

            is SessionEvent.PauseFocus -> {
                val active = working.activeSession ?: return ReducerResult(working, effects)
                if (active.phase != SessionPhase.ACTIVE) return ReducerResult(working, effects)
                effects += SessionEffect.CancelDeadline("${event.eventId}:cancel", active.sessionId)
                val paused = active.copy(
                    phase = SessionPhase.SUSPENDED,
                    sliceStartMonotonicMs = null,
                    sliceStartWallEpochMs = null,
                    suspendedAtMonotonicMs = event.monotonicMs,
                    suspendedAtWallEpochMs = event.wallEpochMs,
                    revision = active.revision + 1,
                )
                ReducerResult(working.copy(activeSession = paused), effects)
            }

            is SessionEvent.ResumeFocus -> {
                val active = working.activeSession ?: return ReducerResult(working, effects)
                if (active.phase != SessionPhase.SUSPENDED) return ReducerResult(working, effects)
                val rev = active.revision + 1
                val resumed = active.copy(
                    phase = SessionPhase.ACTIVE,
                    bootId = event.bootId,
                    sliceStartMonotonicMs = event.monotonicMs,
                    sliceStartWallEpochMs = event.wallEpochMs,
                    suspendedAtMonotonicMs = null,
                    suspendedAtWallEpochMs = null,
                    revision = rev,
                )
                if (resumed.remainingSeconds > 0) {
                    effects += SessionEffect.ScheduleDeadline(
                        "${event.eventId}:deadline",
                        resumed.sessionId,
                        rev,
                        resumed.remainingSeconds * 1000L,
                    )
                }
                ReducerResult(working.copy(activeSession = resumed), effects)
            }

            is SessionEvent.DeadlineReached -> {
                val active = working.activeSession ?: return ReducerResult(working, effects)
                val rev = active.revision + 1
                val atLimit = active.copy(
                    phase = SessionPhase.AT_LIMIT,
                    isExhausted = true,
                    limitReachedEpochMs = event.wallEpochMs,
                    sliceStartMonotonicMs = null,
                    sliceStartWallEpochMs = null,
                    revision = rev,
                )
                if (atLimit.kind == SessionKind.ENTERTAINMENT_BREAK || atLimit.kind == SessionKind.EARNED_PASS) {
                    effects += SessionEffect.ShowLimitScreen(
                        "${event.eventId}:limit",
                        atLimit.sessionId,
                        rev,
                        atLimit.groupId,
                        atLimit.measuredByPackage,
                        atLimit.plannedSeconds,
                    )
                }
                atLimit.reservationId?.let { resId ->
                    effects += SessionEffect.SettleReservation("${event.eventId}:settle", resId, atLimit.measuredActiveSeconds)
                }
                ReducerResult(working.copy(activeSession = atLimit), effects)
            }

            is SessionEvent.Extend -> {
                val active = working.activeSession ?: return ReducerResult(working, effects)
                val group = active.groupId?.let { groups[it] }
                val maxExt = group?.maxExtensionsPerBreak ?: 1
                if (active.kind == SessionKind.ENTERTAINMENT_BREAK && active.extensionUsedCount >= maxExt) {
                    return ReducerResult(working, emptyList(), rejectedDuplicateOrStale = true)
                }
                val grant = event.extraSeconds.coerceAtLeast(30)
                val rev = active.revision + 1
                val extended = active.copy(
                    phase = SessionPhase.ACTIVE,
                    plannedSeconds = active.measuredActiveSeconds + grant,
                    extensionUsedCount = active.extensionUsedCount + 1,
                    extensionSecondsGranted = active.extensionSecondsGranted + grant,
                    isExhausted = false,
                    limitReachedEpochMs = null,
                    bootId = event.bootId,
                    sliceStartMonotonicMs = event.monotonicMs,
                    sliceStartWallEpochMs = event.wallEpochMs,
                    revision = rev,
                )
                effects += SessionEffect.RemoveIntervention("${event.eventId}:remove", "extended")
                effects += SessionEffect.CancelDeadline("${event.eventId}:cancel", extended.sessionId)
                effects += SessionEffect.ScheduleDeadline(
                    "${event.eventId}:deadline",
                    extended.sessionId,
                    rev,
                    grant * 1000L,
                )
                ReducerResult(working.copy(activeSession = extended), effects)
            }

            is SessionEvent.Override -> {
                val active = working.activeSession
                effects += SessionEffect.RemoveIntervention("${event.eventId}:remove", "owner_override")
                if (active != null) {
                    effects += SessionEffect.CancelDeadline("${event.eventId}:cancel", active.sessionId)
                }
                val rev = (active?.revision ?: 0L) + 1L
                val overridden = (active ?: SessionRecord(
                    sessionId = "ovr-${event.eventId}",
                    kind = SessionKind.ENTERTAINMENT_BREAK,
                    plannedSeconds = 0,
                    originalPlannedSeconds = 0,
                )).copy(
                    phase = SessionPhase.OVERRIDDEN,
                    overrideExpiresEpochMs = event.wallEpochMs + event.durationSeconds.coerceAtLeast(60) * 1000L,
                    sliceStartMonotonicMs = null,
                    sliceStartWallEpochMs = null,
                    revision = rev,
                )
                ReducerResult(working.copy(activeSession = overridden), effects)
            }

            is SessionEvent.StartAlternative -> {
                val active = working.activeSession
                effects += SessionEffect.RemoveIntervention("${event.eventId}:remove", "alternative_chosen")
                if (active != null) {
                    effects += SessionEffect.CancelDeadline("${event.eventId}:cancel", active.sessionId)
                    active.reservationId?.let { resId ->
                        effects += SessionEffect.SettleReservation("${event.eventId}:settle", resId, active.measuredActiveSeconds)
                    }
                }
                effects += SessionEffect.RouteToAlternative("${event.eventId}:route", event.alternativeId)
                ReducerResult(working.copy(activeSession = null), effects)
            }

            is SessionEvent.Stop -> {
                val active = working.activeSession
                effects += SessionEffect.RemoveIntervention("${event.eventId}:remove", "stopped")
                if (active != null) {
                    effects += SessionEffect.CancelDeadline("${event.eventId}:cancel", active.sessionId)
                    active.reservationId?.let { resId ->
                        effects += SessionEffect.SettleReservation("${event.eventId}:settle", resId, active.measuredActiveSeconds)
                    }
                }
                val tracker = if (event.dismissSuggestionQuietPeriod) {
                    working.rapidReturnTracker.copy(lastSuggestionDismissEpochMs = event.wallEpochMs)
                } else {
                    working.rapidReturnTracker
                }
                ReducerResult(working.copy(activeSession = null, rapidReturnTracker = tracker), effects)
            }
        }
    }

    private fun settleActiveSliceIfRunning(
        state: SessionState,
        event: SessionEvent,
        zoneId: ZoneId,
        effects: MutableList<SessionEffect>,
    ): SessionState {
        val active = state.activeSession ?: return state
        if (active.phase != SessionPhase.ACTIVE) return state
        val startMono = active.sliceStartMonotonicMs ?: return state
        val startWall = active.sliceStartWallEpochMs ?: event.wallEpochMs

        // Never mix monotonic deltas across different boot sessions.
        if (active.bootId != null && active.bootId != event.bootId) {
            return state.copy(
                activeSession = active.copy(
                    sliceStartMonotonicMs = null,
                    sliceStartWallEpochMs = null,
                    coverageGapRecorded = true,
                ),
            )
        }

        val elapsedMs = (event.monotonicMs - startMono).coerceAtLeast(0L)
        val elapsedSec = (elapsedMs / 1000L).toInt()
        if (elapsedSec <= 0) return state

        val confidence = if (active.isManualMode) SliceConfidence.MANUAL_TIMER else SliceConfidence.VERIFIED_FOREGROUND

        // Split slice at local midnight boundary if the interval spanned midnight.
        val startDate = Instant.ofEpochMilli(startWall).atZone(zoneId).toLocalDate()
        val endDate = Instant.ofEpochMilli(event.wallEpochMs).atZone(zoneId).toLocalDate()
        val updatedDaily = state.dailyUsedByGroup.toMutableMap()

        if (startDate == endDate || active.groupId == null) {
            val slice = SessionSlice(
                sliceId = "${event.eventId}:slice",
                sessionId = active.sessionId,
                groupId = active.groupId,
                packageName = active.activePackage,
                dateLabel = endDate.toString(),
                startEpochMs = startWall,
                endEpochMs = event.wallEpochMs,
                activeSeconds = elapsedSec,
                confidence = confidence,
            )
            effects += SessionEffect.PersistSlice("${event.eventId}:persist", slice)
            active.groupId?.let { gId ->
                updatedDaily[gId] = (updatedDaily[gId] ?: 0) + elapsedSec
            }
        } else {
            val (_, nextStart) = DayPolicy.dayBounds(startDate, zoneId)
            val splitWall = nextStart.toEpochMilli().coerceIn(startWall, event.wallEpochMs)
            val firstSec = (((splitWall - startWall).coerceAtLeast(0L)) / 1000L).toInt().coerceAtMost(elapsedSec)
            val secondSec = (elapsedSec - firstSec).coerceAtLeast(0)
            if (firstSec > 0) {
                effects += SessionEffect.PersistSlice(
                    "${event.eventId}:persist:1",
                    SessionSlice(
                        sliceId = "${event.eventId}:slice:1",
                        sessionId = active.sessionId,
                        groupId = active.groupId,
                        packageName = active.activePackage,
                        dateLabel = startDate.toString(),
                        startEpochMs = startWall,
                        endEpochMs = splitWall,
                        activeSeconds = firstSec,
                        confidence = confidence,
                    ),
                )
            }
            if (secondSec > 0) {
                effects += SessionEffect.PersistSlice(
                    "${event.eventId}:persist:2",
                    SessionSlice(
                        sliceId = "${event.eventId}:slice:2",
                        sessionId = active.sessionId,
                        groupId = active.groupId,
                        packageName = active.activePackage,
                        dateLabel = endDate.toString(),
                        startEpochMs = splitWall,
                        endEpochMs = event.wallEpochMs,
                        activeSeconds = secondSec,
                        confidence = confidence,
                    ),
                )
                active.groupId?.let { gId ->
                    updatedDaily[gId] = (updatedDaily[gId] ?: 0) + secondSec
                }
            }
        }

        val updatedByPkg = active.measuredByPackage.toMutableMap()
        val pkg = active.activePackage
        if (pkg != null) {
            updatedByPkg[pkg] = (updatedByPkg[pkg] ?: 0) + elapsedSec
        }

        val updatedSession = active.copy(
            measuredActiveSeconds = active.measuredActiveSeconds + elapsedSec,
            measuredByPackage = updatedByPkg,
            sliceStartMonotonicMs = event.monotonicMs,
            sliceStartWallEpochMs = event.wallEpochMs,
            bootId = event.bootId,
        )
        return state.copy(
            activeSession = updatedSession,
            dailyUsedByGroup = updatedDaily,
        )
    }
}
