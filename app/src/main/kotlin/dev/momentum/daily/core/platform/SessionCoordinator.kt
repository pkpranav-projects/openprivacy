package dev.momentum.daily.core.platform

import dev.momentum.daily.core.data.MomentumRepository
import dev.momentum.daily.domain.BootIdentityProvider
import dev.momentum.daily.domain.MomentumClock
import dev.momentum.daily.domain.MonotonicClock
import dev.momentum.daily.domain.ObservedSessionMetric
import dev.momentum.daily.domain.SessionEffect
import dev.momentum.daily.domain.SessionEvent
import dev.momentum.daily.domain.SessionKind
import dev.momentum.daily.domain.SessionReducer
import dev.momentum.daily.domain.SessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId
import java.util.UUID

sealed interface InterventionUiEvent {
    data class ShowLimit(
        val sessionId: String,
        val revision: Long,
        val groupId: String?,
        val measuredByPackage: Map<String, Int>,
        val plannedSeconds: Int,
    ) : InterventionUiEvent

    data class ShowPrompt(
        val groupId: String,
        val packageName: String,
        val escalationAdvice: Boolean,
    ) : InterventionUiEvent

    data class NavigateAlternative(val alternativeId: String) : InterventionUiEvent
    data object Dismiss : InterventionUiEvent
}

/**
 * Serialized single-writer actor coordinating [SessionReducer] events, Room persistence,
 * in-process deadlines (while active), and safe intervention effects (§09, §14).
 */
class SessionCoordinator(
    private val repository: MomentumRepository,
    private val clock: MomentumClock,
    private val monotonicClock: MonotonicClock,
    private val bootIdProvider: BootIdentityProvider,
    private val presenter: InterventionPresenter,
    private val scope: CoroutineScope,
) {
    private val mutex = Mutex()
    private var deadlineJob: Job? = null

    private val _state = MutableStateFlow(SessionState())
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val _uiEvents = MutableSharedFlow<InterventionUiEvent>(extraBufferCapacity = 8)
    val uiEvents: SharedFlow<InterventionUiEvent> = _uiEvents.asSharedFlow()

    suspend fun initializeAndRecover() = mutex.withLock {
        val loaded = repository.loadSessionState()
        _state.value = loaded
        val currentBoot = bootIdProvider.currentBootId()
        val active = loaded.activeSession
        if (active != null && active.bootId != null && active.bootId != currentBoot) {
            dispatchLocked(
                SessionEvent.Reboot(
                    eventId = "reboot-${UUID.randomUUID()}",
                    wallEpochMs = clock.now().toEpochMilli(),
                    monotonicMs = monotonicClock.elapsedRealtimeMs(),
                    bootId = currentBoot,
                ),
            )
        } else if (active != null && active.phase == dev.momentum.daily.domain.SessionPhase.ACTIVE && active.remainingSeconds > 0) {
            scheduleInProcessDeadline(active.sessionId, active.revision, active.remainingSeconds * 1000L)
        }
    }

    suspend fun dispatch(event: SessionEvent) = mutex.withLock {
        dispatchLocked(event)
    }

    private suspend fun dispatchLocked(event: SessionEvent) {
        val prefs = repository.getPreferencesNow()
        val groups = repository.getAppGroupsNow().associateBy { it.id }
        val zone = runCatching { ZoneId.of(prefs.homeZoneId) }.getOrDefault(ZoneId.systemDefault())
        val prev = _state.value
        val result = SessionReducer.handle(event, prev, groups, zone)
        if (result.rejectedDuplicateOrStale) return

        _state.value = result.state
        repository.saveSessionState(result.state)

        // Execute effects strictly after durable persistence.
        result.effects.forEach { effect ->
            when (effect) {
                is SessionEffect.PersistSlice -> {
                    repository.recordSlice(effect.slice)
                }
                is SessionEffect.CancelDeadline -> {
                    deadlineJob?.cancel()
                    deadlineJob = null
                }
                is SessionEffect.ScheduleDeadline -> {
                    scheduleInProcessDeadline(effect.sessionId, effect.revision, effect.delayMs)
                }
                is SessionEffect.RemoveIntervention -> {
                    presenter.dismiss(effect.reason)
                    _uiEvents.tryEmit(InterventionUiEvent.Dismiss)
                }
                is SessionEffect.ShowLaunchPrompt -> {
                    presenter.showPause(
                        title = "Before you open it",
                        subtitle = if (effect.escalationAdvice) "Notice the quick return — want a short break or a reset?" else "Choose how long you’d like to stay.",
                        sessionId = null,
                        groupId = effect.groupId,
                    )
                    _uiEvents.tryEmit(
                        InterventionUiEvent.ShowPrompt(effect.groupId, effect.packageName, effect.escalationAdvice),
                    )
                }
                is SessionEffect.ShowLimitScreen -> {
                    val mins = (effect.plannedSeconds / 60).coerceAtLeast(1)
                    val breakdown = effect.measuredByPackage.entries
                        .filter { it.value > 0 }
                        .joinToString(" and ") { (pkg, sec) ->
                            "${((sec + 59) / 60).coerceAtLeast(1)} min on ${pkg.substringAfterLast('.')}"
                        }
                    presenter.showPause(
                        title = "Your $mins-minute break is up.",
                        subtitle = breakdown.ifEmpty { "Take a moment to choose what comes next." },
                        sessionId = effect.sessionId,
                        groupId = effect.groupId,
                    )
                    _uiEvents.tryEmit(
                        InterventionUiEvent.ShowLimit(
                            effect.sessionId,
                            effect.revision,
                            effect.groupId,
                            effect.measuredByPackage,
                            effect.plannedSeconds,
                        ),
                    )
                }
                is SessionEffect.SettleReservation -> {
                    repository.settleEarnedReservation(effect.reservationId, effect.spentSeconds)
                }
                is SessionEffect.RouteToAlternative -> {
                    _uiEvents.tryEmit(InterventionUiEvent.NavigateAlternative(effect.alternativeId))
                }
                is SessionEffect.DowngradeCoverage -> {
                    presenter.dismiss(effect.reason)
                }
            }
        }

        // Record truthful observed metric when an entertainment break finishes.
        val endedSession = prev.activeSession
        val endedGroupId = endedSession?.groupId
        if (endedSession != null && result.state.activeSession == null &&
            (endedSession.kind == SessionKind.ENTERTAINMENT_BREAK || endedSession.kind == SessionKind.EARNED_PASS) &&
            endedGroupId != null
        ) {
            repository.recordObservedMetric(
                ObservedSessionMetric(
                    sessionId = endedSession.sessionId,
                    groupId = endedGroupId,
                    originalPlannedSeconds = endedSession.originalPlannedSeconds,
                    observedSelectedSeconds = endedSession.measuredActiveSeconds,
                    extensionUsed = endedSession.extensionUsedCount > 0,
                    endingKnown = !endedSession.coverageGapRecorded,
                    returnedWithinFiveMinutes = null,
                ),
            )
        }
    }

    private fun scheduleInProcessDeadline(sessionId: String, revision: Long, delayMs: Long) {
        deadlineJob?.cancel()
        deadlineJob = scope.launch {
            delay(delayMs.coerceAtLeast(250L))
            dispatch(
                SessionEvent.DeadlineReached(
                    eventId = "dl-$sessionId-$revision",
                    wallEpochMs = clock.now().toEpochMilli(),
                    monotonicMs = monotonicClock.elapsedRealtimeMs(),
                    bootId = bootIdProvider.currentBootId(),
                    expectedSessionId = sessionId,
                    expectedRevision = revision,
                ),
            )
        }
    }

    fun newEventId(prefix: String = "ev"): String = "$prefix-${UUID.randomUUID()}"
    fun nowMs(): Long = clock.now().toEpochMilli()
    fun monoMs(): Long = monotonicClock.elapsedRealtimeMs()
    fun bootId(): String = bootIdProvider.currentBootId()
}
