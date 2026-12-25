package dev.momentum.daily.core.data

import androidx.room.withTransaction
import dev.momentum.daily.domain.ActivityCategory
import dev.momentum.daily.domain.ActivityEvent
import dev.momentum.daily.domain.AlternativeFeedback
import dev.momentum.daily.domain.AppGroupMembershipPolicy
import dev.momentum.daily.domain.AppGroupRule
import dev.momentum.daily.domain.BanditState
import dev.momentum.daily.domain.BenefitLedger
import dev.momentum.daily.domain.DayPolicy
import dev.momentum.daily.domain.DayStatus
import dev.momentum.daily.domain.EarningDay
import dev.momentum.daily.domain.EnergyBand
import dev.momentum.daily.domain.ExperimentalContextualBandit
import dev.momentum.daily.domain.ExportPayload
import dev.momentum.daily.domain.FeedbackRating
import dev.momentum.daily.domain.LedgerEntry
import dev.momentum.daily.domain.LinkedResource
import dev.momentum.daily.domain.Milestone
import dev.momentum.daily.domain.MomentumClock
import dev.momentum.daily.domain.ObservedSessionMetric
import dev.momentum.daily.domain.Project
import dev.momentum.daily.domain.ProjectStatus
import dev.momentum.daily.domain.ProjectTask
import dev.momentum.daily.domain.RapidReturnTracker
import dev.momentum.daily.domain.RealWorldReward
import dev.momentum.daily.domain.RewardCurrency
import dev.momentum.daily.domain.RewardTriggerType
import dev.momentum.daily.domain.SessionRecord
import dev.momentum.daily.domain.SessionSlice
import dev.momentum.daily.domain.SessionState
import dev.momentum.daily.domain.SliceConfidence
import dev.momentum.daily.domain.StarterTemplates
import dev.momentum.daily.domain.StreakCalculator
import dev.momentum.daily.domain.StreakProjection
import dev.momentum.daily.domain.UserPreferences
import dev.momentum.daily.domain.WidgetPrivacyMode
import dev.momentum.daily.domain.WidgetStyle
import dev.momentum.daily.domain.WorkContext
import dev.momentum.daily.domain.XpRates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.ZoneId
import java.util.UUID

data class CompletionOutcome(
    val eventId: String,
    val occurrenceId: String,
    val alreadyProcessed: Boolean,
    val newlyEarnedDay: Boolean,
    val streakAfter: StreakProjection,
    val xpAwarded: Int,
    val milestoneAwarded: String?,
    val projectCompleted: Boolean,
)

/**
 * Single transactional source of truth for Momentum (§05, §14).
 * Every UI, widget, and notification mutation flows through here inside Room `withTransaction`.
 * Rendering, widgets, and reminders react only to committed results via the durable outbox.
 */
class MomentumRepository(
    private val db: MomentumDatabase,
    private val clock: MomentumClock,
    private val defaultZoneId: String = ZoneId.systemDefault().id,
    private val onPostCommitOutbox: suspend () -> Unit = {},
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val bandit = ExperimentalContextualBandit()

    val preferences: Flow<UserPreferences> = db.preferencesDao().observe()
        .map { entity ->
            entity?.let { runCatching { json.decodeFromString<UserPreferences>(it.payloadJson) }.getOrNull() }
                ?: UserPreferences(homeZoneId = defaultZoneId)
        }
        .flowOn(Dispatchers.IO)

    val projects: Flow<List<Project>> = combine(
        db.projectDao().observeProjects(),
        db.projectDao().observeAllMilestones(),
        db.projectDao().observeAllTasks(),
        db.projectDao().observeAllResources(),
    ) { projs, milestones, tasks, resources ->
        val mByP = milestones.groupBy { it.projectId }
        val tByP = tasks.groupBy { it.projectId }
        val rByP = resources.groupBy { it.projectId }
        projs.map { p ->
            p.toDomain(
                milestones = mByP[p.id].orEmpty().map { it.toDomain() },
                tasks = tByP[p.id].orEmpty().map { it.toDomain() },
                resources = rByP[p.id].orEmpty().map { it.toDomain() },
            )
        }
    }.flowOn(Dispatchers.IO)

    val activityEvents: Flow<List<ActivityEvent>> = db.activityDao().observeEvents()
        .map { list -> list.map { it.toDomain() } }
        .flowOn(Dispatchers.IO)

    val earningDays: Flow<List<EarningDay>> = db.activityDao().observeEarningDays()
        .map { list -> list.map { it.toDomain() } }
        .flowOn(Dispatchers.IO)

    val streakProjection: Flow<StreakProjection> = combine(
        db.activityDao().observeStreak(),
        earningDays,
    ) { entity, days ->
        entity?.toDomain(days) ?: StreakProjection(days = days)
    }.flowOn(Dispatchers.IO)

    val appGroups: Flow<List<AppGroupRule>> = db.sessionAndGroupDao().observeGroups()
        .map { list ->
            list.mapNotNull { g ->
                runCatching { json.decodeFromString<AppGroupRule>(g.ruleJson) }.getOrNull()
            }
        }
        .flowOn(Dispatchers.IO)

    val activeSession: Flow<SessionRecord?> = db.sessionAndGroupDao().observeActiveSession()
        .map { entity ->
            entity?.sessionJson?.let { raw ->
                runCatching { json.decodeFromString<SessionRecord>(raw) }.getOrNull()
            }
        }
        .flowOn(Dispatchers.IO)

    val sessionSlices: Flow<List<SessionSlice>> = db.sessionAndGroupDao().observeSlices()
        .map { list -> list.map { it.toDomain() } }
        .flowOn(Dispatchers.IO)

    val observedMetrics: Flow<List<ObservedSessionMetric>> = db.sessionAndGroupDao().observeMetrics()
        .map { list -> list.map { it.toDomain() } }
        .flowOn(Dispatchers.IO)

    val ledgerEntries: Flow<List<LedgerEntry>> = db.rewardsAndMiscDao().observeLedger()
        .map { list -> list.map { it.toDomain() } }
        .flowOn(Dispatchers.IO)

    val realWorldRewards: Flow<List<RealWorldReward>> = db.rewardsAndMiscDao().observeRewards()
        .map { list -> list.map { it.toDomain() } }
        .flowOn(Dispatchers.IO)

    val feedbackHistory: Flow<List<AlternativeFeedback>> = db.rewardsAndMiscDao().observeFeedback()
        .map { list -> list.map { it.toDomain() } }
        .flowOn(Dispatchers.IO)

    suspend fun getPreferencesNow(): UserPreferences = withContext(Dispatchers.IO) {
        db.preferencesDao().get()?.let {
            runCatching { json.decodeFromString<UserPreferences>(it.payloadJson) }.getOrNull()
        } ?: UserPreferences(homeZoneId = defaultZoneId)
    }

    suspend fun updatePreferences(transform: (UserPreferences) -> UserPreferences): UserPreferences {
        val updated = withContext(Dispatchers.IO) {
            db.withTransaction {
                val current = db.preferencesDao().get()?.let {
                    runCatching { json.decodeFromString<UserPreferences>(it.payloadJson) }.getOrNull()
                } ?: UserPreferences(homeZoneId = defaultZoneId)
                val next = transform(current)
                db.preferencesDao().upsert(
                    PreferencesEntity(
                        id = 1,
                        payloadJson = json.encodeToString(next),
                        updatedEpochMs = clock.now().toEpochMilli(),
                    ),
                )
                enqueueOutboxLocked("widget_refresh", "prefs_updated")
                next
            }
        }
        onPostCommitOutbox()
        return updated
    }

    /** Schedules a home zone change to take effect after the current earning day closes (§05). */
    suspend fun requestHomeZoneChange(newZoneId: String) {
        val now = clock.now()
        updatePreferences { prefs ->
            val updated = prefs.zonePolicy().requestZoneChange(newZoneId, now)
            prefs.copy(
                homeZoneId = updated.homeZoneId,
                pendingZoneId = updated.pendingZoneId,
                pendingZoneEffectiveAfterDate = updated.pendingEffectiveAfterDate,
            )
        }
        reconcileCalendarAndStreak()
    }

    /** Reconciles closed days, promotes pending zone changes, expires past earned balance, prunes raw slices. */
    suspend fun reconcileCalendarAndStreak(): StreakProjection {
        val proj = withContext(Dispatchers.IO) {
            db.withTransaction {
                val now = clock.now()
                val prefs = loadPrefsLocked()
                val promotedZone = prefs.zonePolicy().promoteIfDue(now)
                val updatedPrefs = prefs.copy(
                    homeZoneId = promotedZone.homeZoneId,
                    pendingZoneId = promotedZone.pendingZoneId,
                    pendingZoneEffectiveAfterDate = promotedZone.pendingEffectiveAfterDate,
                    lastObservedInstantEpochMs = maxOf(
                        prefs.lastObservedInstantEpochMs ?: now.toEpochMilli(),
                        now.toEpochMilli(),
                    ),
                )
                savePrefsLocked(updatedPrefs, now.toEpochMilli())

                val existingDays = db.activityDao().getEarningDays().map { it.toDomain() }
                val migrationGapDates = existingDays.filter { it.isZoneMigrationGap }.map { it.dateLabel }.toSet()
                val events = db.activityDao().getAllEvents().map { it.toDomain() }
                val currentRev = db.activityDao().getStreak()?.revision ?: 0L
                val derived = StreakCalculator.compute(
                    events = events,
                    now = now,
                    zonePolicy = promotedZone,
                    streakPolicy = updatedPrefs.streakPolicy(),
                    migrationGapDates = migrationGapDates,
                    lastObservedInstant = prefs.lastObservedInstantEpochMs?.let { java.time.Instant.ofEpochMilli(it) },
                    acknowledgedMilestones = updatedPrefs.acknowledgedMilestones,
                    revision = currentRev + 1L,
                )
                db.activityDao().clearEarningDays()
                db.activityDao().insertEarningDays(derived.days.map { it.toEntity() })
                db.activityDao().upsertStreak(derived.toEntity())

                // Expire leftover past-day earned entertainment balances (no carryover by default).
                val (_, todayDate) = promotedZone.activeZoneFor(now)
                val ledger = db.rewardsAndMiscDao().getAllLedger().map { it.toDomain() }
                BenefitLedger.expirePastDays(ledger, todayDate.toString(), now.toEpochMilli(), updatedPrefs.earnedEntertainmentPolicy)
                    .forEach { db.rewardsAndMiscDao().insertLedgerIgnore(it.toEntity()) }

                // Minimal retention (§14): prune raw session slices older than 24 hours.
                db.sessionAndGroupDao().pruneSlicesOlderThan(now.toEpochMilli() - 86_400_000L)

                enqueueOutboxLocked("widget_refresh", "reconcile:${derived.revision}")
                derived
            }
        }
        onPostCommitOutbox()
        return proj
    }

    /**
     * Atomic completion use case (§05): validates intent, reconciles closed days, inserts
     * unique occurrence + event, writes artifact, updates task/milestone/project, derives streak &
     * grace, posts idempotent XP & optional earned entertainment accruals, updates real-world
     * rewards, and enqueues post-commit widget/reminder/celebration work.
     */
    suspend fun completeAction(
        occurrenceId: String,
        category: ActivityCategory,
        title: String,
        outputText: String = "",
        explicitConfirmation: Boolean = true,
        activeSeconds: Int = 0,
        isPredefinedAccessibleRecovery: Boolean = false,
        isStructuredPractice: Boolean = false,
        projectId: String? = null,
        taskId: String? = null,
        activityIdOverride: String? = null,
    ): Result<CompletionOutcome> {
        val trimmedOutput = outputText.trim()
        if ((category == ActivityCategory.TASK_OUTPUT || category == ActivityCategory.APPLIED_LEARNING) &&
            trimmedOutput.isEmpty()
        ) {
            return Result.failure(IllegalArgumentException("Write a short result before saving."))
        }
        if (!StreakCalculator.qualifies(
                category = category,
                activeSeconds = activeSeconds,
                hasNonEmptyOutput = trimmedOutput.isNotEmpty(),
                explicitConfirmation = explicitConfirmation,
                isPredefinedAccessibleRecovery = isPredefinedAccessibleRecovery,
            )
        ) {
            return Result.failure(IllegalArgumentException("This action does not meet completion requirements yet."))
        }

        val outcome = withContext(Dispatchers.IO) {
            db.withTransaction {
                // Idempotency check: duplicate completion returns stored outcome cleanly.
                val existing = db.activityDao().findByOccurrenceId(occurrenceId)
                if (existing != null) {
                    val streakNow = db.activityDao().getStreak()?.toDomain(
                        db.activityDao().getEarningDays().map { it.toDomain() },
                    ) ?: StreakProjection()
                    return@withTransaction CompletionOutcome(
                        eventId = existing.eventId,
                        occurrenceId = existing.occurrenceId,
                        alreadyProcessed = true,
                        newlyEarnedDay = false,
                        streakAfter = streakNow,
                        xpAwarded = 0,
                        milestoneAwarded = null,
                        projectCompleted = false,
                    )
                }

                val now = clock.now()
                val nowMs = now.toEpochMilli()
                val prefs = loadPrefsLocked()
                val existingDays = db.activityDao().getEarningDays().map { it.toDomain() }
                val (assignedDay, promotedZone) = DayPolicy.assignDay(now, prefs.zonePolicy(), existingDays)
                val updatedPrefs = prefs.copy(
                    homeZoneId = promotedZone.homeZoneId,
                    pendingZoneId = promotedZone.pendingZoneId,
                    pendingZoneEffectiveAfterDate = promotedZone.pendingEffectiveAfterDate,
                    lastObservedInstantEpochMs = nowMs,
                )
                savePrefsLocked(updatedPrefs, nowMs)

                val prevStreak = db.activityDao().getStreak()
                val eventId = "ev-$occurrenceId"
                val safeSummary = trimmedOutput.ifEmpty {
                    if (category == ActivityCategory.OFFLINE_CONFIRMATION) "Completed offline"
                    else if (category == ActivityCategory.RECOVERY_TIMED || category == ActivityCategory.RECOVERY_NONTIMED) "Intentional recovery"
                    else "${activeSeconds / 60} min focus"
                }.take(500)

                val occ = TaskOccurrenceEntity(
                    occurrenceId = occurrenceId,
                    taskId = taskId,
                    projectId = projectId,
                    completedEpochMs = nowMs,
                    savedContent = safeSummary,
                    isOfflineConfirmation = category == ActivityCategory.OFFLINE_CONFIRMATION,
                    nextStepSnapshot = "",
                )
                val insertedOcc = db.activityDao().insertOccurrenceIgnore(occ)
                if (insertedOcc == -1L) {
                    val streakNow = db.activityDao().getStreak()?.toDomain(existingDays) ?: StreakProjection()
                    return@withTransaction CompletionOutcome(
                        eventId = eventId,
                        occurrenceId = occurrenceId,
                        alreadyProcessed = true,
                        newlyEarnedDay = false,
                        streakAfter = streakNow,
                        xpAwarded = 0,
                        milestoneAwarded = null,
                        projectCompleted = false,
                    )
                }

                val eventEntity = ActivityEventEntity(
                    eventId = eventId,
                    occurrenceId = occurrenceId,
                    category = category.name,
                    isQualifying = true,
                    completedEpochMs = nowMs,
                    daySequenceId = assignedDay.sequenceId,
                    dateLabel = assignedDay.dateLabel,
                    zoneId = assignedDay.zoneId,
                    activeSeconds = activeSeconds.coerceAtLeast(0),
                    hasNonEmptyOutput = trimmedOutput.isNotEmpty(),
                    explicitConfirmation = explicitConfirmation,
                    isPredefinedAccessibleRecovery = isPredefinedAccessibleRecovery,
                    title = title.take(120),
                    summary = safeSummary,
                    projectId = projectId,
                    reversedByEventId = null,
                    isReversed = false,
                )
                db.activityDao().insertEventIgnore(eventEntity)

                // Update project task / milestone / project completion state.
                var milestoneAwardedTitle: String? = null
                var milestoneIdCompleted: String? = null
                var projectCompleted = false
                if (projectId != null && taskId != null) {
                    val task = db.projectDao().getTask(taskId)
                    if (task != null && task.completedEpochMs == null) {
                        db.projectDao().upsertTask(
                            task.copy(
                                completedEpochMs = nowMs,
                                savedOutput = safeSummary,
                                isOfflineConfirmation = category == ActivityCategory.OFFLINE_CONFIRMATION,
                            ),
                        )
                        val proj = db.projectDao().getProject(projectId)
                        if (proj != null) {
                            db.projectDao().upsertProject(
                                proj.copy(lastContextSummary = "Last time you finished “${task.title}”: ${safeSummary.take(100)}"),
                            )
                        }
                        val allTasks = db.projectDao().getTasks(projectId)
                        val mTasks = allTasks.filter { it.milestoneId == task.milestoneId }
                        if (mTasks.isNotEmpty() && mTasks.all { it.completedEpochMs != null }) {
                            val ms = db.projectDao().getMilestones(projectId).firstOrNull { it.id == task.milestoneId }
                            if (ms != null && ms.completedEpochMs == null) {
                                db.projectDao().upsertMilestones(listOf(ms.copy(completedEpochMs = nowMs)))
                                milestoneAwardedTitle = ms.title
                                milestoneIdCompleted = ms.id
                            }
                        }
                        if (allTasks.isNotEmpty() && allTasks.all { it.completedEpochMs != null }) {
                            val projDone = db.projectDao().getProject(projectId)
                            if (projDone != null && projDone.completedEpochMs == null) {
                                db.projectDao().upsertProject(
                                    projDone.copy(
                                        status = ProjectStatus.COMPLETED.name,
                                        completedEpochMs = nowMs,
                                    ),
                                )
                                projectCompleted = true
                            }
                        }
                    }
                }

                // Derive updated streak deterministically from all events.
                val allEvents = db.activityDao().getAllEvents().map { it.toDomain() }
                val migrationGaps = existingDays.filter { it.isZoneMigrationGap }.map { it.dateLabel }.toSet()
                val prevEarnedToday = StreakCalculator.compute(
                    events = allEvents.filter { it.eventId != eventId },
                    now = now,
                    zonePolicy = promotedZone,
                    streakPolicy = updatedPrefs.streakPolicy(),
                    migrationGapDates = migrationGaps,
                ).earnedToday

                val nextRev = (prevStreak?.revision ?: 0L) + 1L
                val newStreak = StreakCalculator.compute(
                    events = allEvents,
                    now = now,
                    zonePolicy = promotedZone,
                    streakPolicy = updatedPrefs.streakPolicy(),
                    migrationGapDates = migrationGaps,
                    lastObservedInstant = prefs.lastObservedInstantEpochMs?.let { java.time.Instant.ofEpochMilli(it) },
                    acknowledgedMilestones = updatedPrefs.acknowledgedMilestones,
                    revision = nextRev,
                )
                db.activityDao().clearEarningDays()
                db.activityDao().insertEarningDays(newStreak.days.map { it.toEntity() })
                db.activityDao().upsertStreak(newStreak.toEntity())

                // Idempotent XP ledger postings (highest single award per shared activity ID).
                val ledger = db.rewardsAndMiscDao().getAllLedger().map { it.toDomain() }.toMutableList()
                var totalXpAdded = 0
                val sharedActId = activityIdOverride ?: taskId ?: occurrenceId
                val xpCandidate = BenefitLedger.xpForActivity(category, activeSeconds, isStructuredPractice)
                BenefitLedger.createActivityXpEntry(
                    existingEntries = ledger,
                    activityId = sharedActId,
                    candidateXp = xpCandidate,
                    dateLabel = assignedDay.dateLabel,
                    nowEpochMs = nowMs,
                    reason = title.take(80),
                )?.let {
                    if (db.rewardsAndMiscDao().insertLedgerIgnore(it.toEntity()) != -1L) {
                        ledger += it
                        totalXpAdded += it.amount
                    }
                }
                if (milestoneIdCompleted != null) {
                    BenefitLedger.createOneTimeBonus(
                        existingEntries = ledger,
                        uniqueObjectKey = "milestone:$milestoneIdCompleted",
                        amount = XpRates.MILESTONE,
                        dateLabel = assignedDay.dateLabel,
                        nowEpochMs = nowMs,
                        reason = "Milestone: ${milestoneAwardedTitle ?: "Completed"}",
                    )?.let {
                        if (db.rewardsAndMiscDao().insertLedgerIgnore(it.toEntity()) != -1L) {
                            ledger += it
                            totalXpAdded += it.amount
                        }
                    }
                }
                if (projectCompleted && projectId != null) {
                    BenefitLedger.createOneTimeBonus(
                        existingEntries = ledger,
                        uniqueObjectKey = "project:$projectId",
                        amount = XpRates.PROJECT_COMPLETE,
                        dateLabel = assignedDay.dateLabel,
                        nowEpochMs = nowMs,
                        reason = "Project completed",
                    )?.let {
                        if (db.rewardsAndMiscDao().insertLedgerIgnore(it.toEntity()) != -1L) {
                            ledger += it
                            totalXpAdded += it.amount
                        }
                    }
                }

                // Earned entertainment accrual (disabled by default; integer seconds only).
                if (category == ActivityCategory.FOCUS_INTERVAL && updatedPrefs.earnedEntertainmentPolicy.enabled) {
                    val focusSecondsToday = allEvents
                        .filter {
                            !it.isReversed && it.dateLabel == assignedDay.dateLabel &&
                                it.category == ActivityCategory.FOCUS_INTERVAL
                        }
                        .sumOf { it.activeSeconds }
                    BenefitLedger.computeNewAccrualEntry(
                        existingEntries = ledger,
                        totalQualifyingFocusSecondsToday = focusSecondsToday,
                        dateLabel = assignedDay.dateLabel,
                        nowEpochMs = nowMs,
                        policy = updatedPrefs.earnedEntertainmentPolicy,
                        sourceEventId = eventId,
                    )?.let {
                        db.rewardsAndMiscDao().insertLedgerIgnore(it.toEntity())
                    }
                }

                // Advance real-world rewards progress cleanly.
                val rewards = db.rewardsAndMiscDao().getRewards()
                rewards.forEach { r ->
                    if (r.enjoyedEpochMs != null) return@forEach
                    val delta = when (RewardTriggerType.valueOf(r.triggerType)) {
                        RewardTriggerType.SMALL_ACTIONS_COUNT -> 1
                        RewardTriggerType.MILESTONE_COUNT -> if (milestoneIdCompleted != null) 1 else 0
                        RewardTriggerType.PROJECT_COMPLETE -> if (projectCompleted) 1 else 0
                        RewardTriggerType.FOCUS_MINUTES -> if (category == ActivityCategory.FOCUS_INTERVAL) activeSeconds / 60 else 0
                    }
                    if (delta > 0) {
                        db.rewardsAndMiscDao().upsertReward(r.copy(currentProgress = r.currentProgress + delta))
                    }
                }

                val newlyEarnedDay = !prevEarnedToday && newStreak.earnedToday
                if (newlyEarnedDay) {
                    enqueueOutboxLocked("cancel_today_reminder", "win:$eventId")
                    enqueueOutboxLocked("celebration", "celebrate:$eventId")
                }
                enqueueOutboxLocked("widget_refresh", "complete:$eventId")

                CompletionOutcome(
                    eventId = eventId,
                    occurrenceId = occurrenceId,
                    alreadyProcessed = false,
                    newlyEarnedDay = newlyEarnedDay,
                    streakAfter = newStreak,
                    xpAwarded = totalXpAdded,
                    milestoneAwarded = milestoneAwardedTitle,
                    projectCompleted = projectCompleted,
                )
            }
        }
        onPostCommitOutbox()
        return Result.success(outcome)
    }

    /** Reverses a qualifying event and recomputes streak deterministically (§05). */
    suspend fun reverseEvent(eventId: String) {
        withContext(Dispatchers.IO) {
            db.withTransaction {
                val all = db.activityDao().getAllEvents()
                val target = all.firstOrNull { it.eventId == eventId } ?: return@withTransaction
                if (target.isReversed) return@withTransaction
                db.activityDao().updateEvent(target.copy(isReversed = true, reversedByEventId = "undo-$eventId"))
                val prefs = loadPrefsLocked()
                val now = clock.now()
                val refreshed = db.activityDao().getAllEvents().map { it.toDomain() }
                val existingDays = db.activityDao().getEarningDays().map { it.toDomain() }
                val migrationGaps = existingDays.filter { it.isZoneMigrationGap }.map { it.dateLabel }.toSet()
                val derived = StreakCalculator.compute(
                    events = refreshed,
                    now = now,
                    zonePolicy = prefs.zonePolicy(),
                    streakPolicy = prefs.streakPolicy(),
                    migrationGapDates = migrationGaps,
                    acknowledgedMilestones = prefs.acknowledgedMilestones,
                    revision = (db.activityDao().getStreak()?.revision ?: 0L) + 1L,
                )
                db.activityDao().clearEarningDays()
                db.activityDao().insertEarningDays(derived.days.map { it.toEntity() })
                db.activityDao().upsertStreak(derived.toEntity())
                enqueueOutboxLocked("widget_refresh", "reverse:$eventId")
            }
        }
        onPostCommitOutbox()
    }

    suspend fun acknowledgeMilestone(day: Int) {
        updatePreferences { it.copy(acknowledgedMilestones = it.acknowledgedMilestones + day) }
        reconcileCalendarAndStreak()
    }

    // --- Projects ---

    suspend fun createProject(project: Project, makeActive: Boolean = true): Project {
        withContext(Dispatchers.IO) {
            db.withTransaction {
                val existing = db.projectDao().getAllProjects()
                val ordered = project.copy(orderIndex = existing.size)
                db.projectDao().upsertProject(ordered.toEntity())
                db.projectDao().upsertMilestones(ordered.milestones.map { it.toEntity() })
                db.projectDao().upsertTasks(ordered.tasks.map { it.toEntity() })
                if (makeActive) {
                    val prefs = loadPrefsLocked()
                    savePrefsLocked(prefs.copy(activeProjectId = ordered.id), clock.now().toEpochMilli())
                }
                enqueueOutboxLocked("widget_refresh", "proj:${ordered.id}")
            }
        }
        onPostCommitOutbox()
        return project
    }

    suspend fun addTaskToProject(projectId: String, task: ProjectTask) {
        withContext(Dispatchers.IO) {
            db.projectDao().upsertTask(task.copy(projectId = projectId).toEntity())
        }
    }

    suspend fun addResourceToProject(projectId: String, resource: LinkedResource) {
        withContext(Dispatchers.IO) {
            db.projectDao().upsertResource(resource.toEntity(projectId))
        }
    }

    suspend fun updateProjectNotes(projectId: String, notes: String) {
        withContext(Dispatchers.IO) {
            val proj = db.projectDao().getProject(projectId) ?: return@withContext
            db.projectDao().upsertProject(proj.copy(notes = notes.take(4_000)))
        }
    }

    suspend fun setProjectStatus(projectId: String, status: ProjectStatus) {
        withContext(Dispatchers.IO) {
            val proj = db.projectDao().getProject(projectId) ?: return@withContext
            val nowMs = clock.now().toEpochMilli()
            db.projectDao().upsertProject(
                proj.copy(
                    status = status.name,
                    archivedEpochMs = if (status == ProjectStatus.ARCHIVED) nowMs else null,
                ),
            )
            enqueueOutboxLocked("widget_refresh", "proj_status:$projectId:${status.name}")
        }
        onPostCommitOutbox()
    }

    suspend fun reorderProject(projectId: String, moveUp: Boolean) {
        withContext(Dispatchers.IO) {
            db.withTransaction {
                val list = db.projectDao().getAllProjects().toMutableList()
                val idx = list.indexOfFirst { it.id == projectId }
                if (idx == -1) return@withTransaction
                val swapIdx = if (moveUp) idx - 1 else idx + 1
                if (swapIdx !in list.indices) return@withTransaction
                val tmp = list[idx]
                list[idx] = list[swapIdx]
                list[swapIdx] = tmp
                list.forEachIndexed { i, entity ->
                    db.projectDao().upsertProject(entity.copy(orderIndex = i))
                }
            }
        }
    }

    suspend fun deleteProject(projectId: String) {
        withContext(Dispatchers.IO) {
            db.withTransaction {
                db.projectDao().deleteProject(projectId)
                val prefs = loadPrefsLocked()
                if (prefs.activeProjectId == projectId) {
                    val fallback = db.projectDao().getAllProjects().firstOrNull { it.status == ProjectStatus.ACTIVE.name }?.id
                    savePrefsLocked(prefs.copy(activeProjectId = fallback), clock.now().toEpochMilli())
                }
                enqueueOutboxLocked("widget_refresh", "proj_del:$projectId")
            }
        }
        onPostCommitOutbox()
    }

    // --- App groups & Session state ---

    suspend fun upsertAppGroup(group: AppGroupRule) {
        withContext(Dispatchers.IO) {
            db.sessionAndGroupDao().upsertGroup(
                AppGroupEntity(
                    id = group.id,
                    label = group.label,
                    ruleJson = json.encodeToString(group),
                    enabled = group.enabled,
                ),
            )
        }
    }

    suspend fun movePackageToGroup(packageName: String, targetGroupId: String) {
        withContext(Dispatchers.IO) {
            db.withTransaction {
                val existing = db.sessionAndGroupDao().getGroups().mapNotNull {
                    runCatching { json.decodeFromString<AppGroupRule>(it.ruleJson) }.getOrNull()
                }
                val updated = AppGroupMembershipPolicy.assignPackage(existing, packageName, targetGroupId)
                updated.forEach { g ->
                    db.sessionAndGroupDao().upsertGroup(
                        AppGroupEntity(g.id, g.label, json.encodeToString(g), g.enabled),
                    )
                }
            }
        }
    }

    suspend fun deleteAppGroup(groupId: String) {
        withContext(Dispatchers.IO) { db.sessionAndGroupDao().deleteGroup(groupId) }
    }

    suspend fun getAppGroupsNow(): List<AppGroupRule> = withContext(Dispatchers.IO) {
        db.sessionAndGroupDao().getGroups().mapNotNull {
            runCatching { json.decodeFromString<AppGroupRule>(it.ruleJson) }.getOrNull()
        }
    }

    suspend fun loadSessionState(): SessionState = withContext(Dispatchers.IO) {
        val entity = db.sessionAndGroupDao().getActiveSession() ?: return@withContext SessionState()
        val active = entity.sessionJson?.let { runCatching { json.decodeFromString<SessionRecord>(it) }.getOrNull() }
        val processed = runCatching { json.decodeFromString<Set<String>>(entity.processedEventIdsJson) }.getOrDefault(emptySet())
        val rapid = runCatching { json.decodeFromString<RapidReturnTracker>(entity.rapidReturnJson) }.getOrDefault(RapidReturnTracker())
        val daily = runCatching { json.decodeFromString<Map<String, Int>>(entity.dailyUsedJson) }.getOrDefault(emptyMap())
        SessionState(
            activeSession = active,
            processedEventIds = processed,
            rapidReturnTracker = rapid,
            dailyUsedByGroup = daily,
            dailyUsedDateLabel = entity.dailyUsedDateLabel,
        )
    }

    suspend fun saveSessionState(state: SessionState) {
        withContext(Dispatchers.IO) {
            db.sessionAndGroupDao().upsertActiveSession(
                ActiveSessionEntity(
                    id = 1,
                    sessionJson = state.activeSession?.let { json.encodeToString(it) },
                    processedEventIdsJson = json.encodeToString(state.processedEventIds),
                    rapidReturnJson = json.encodeToString(state.rapidReturnTracker),
                    dailyUsedJson = json.encodeToString(state.dailyUsedByGroup),
                    dailyUsedDateLabel = state.dailyUsedDateLabel,
                    updatedEpochMs = clock.now().toEpochMilli(),
                ),
            )
            enqueueOutboxLocked("widget_refresh", "session:${state.activeSession?.revision ?: 0}")
        }
        onPostCommitOutbox()
    }

    suspend fun recordSlice(slice: SessionSlice) {
        withContext(Dispatchers.IO) {
            db.sessionAndGroupDao().insertSliceIgnore(slice.toEntity())
        }
    }

    suspend fun recordObservedMetric(metric: ObservedSessionMetric) {
        withContext(Dispatchers.IO) {
            db.sessionAndGroupDao().upsertMetric(metric.toEntity(clock.now().toEpochMilli()))
        }
    }

    // --- Rewards & Feedback ---

    suspend fun addRealWorldReward(title: String, note: String, triggerType: RewardTriggerType, targetCount: Int) {
        withContext(Dispatchers.IO) {
            db.rewardsAndMiscDao().upsertReward(
                RealWorldRewardEntity(
                    id = "rw-${UUID.randomUUID()}",
                    title = title.trim().take(80),
                    note = note.trim().take(200),
                    triggerType = triggerType.name,
                    targetCount = targetCount.coerceAtLeast(1),
                    currentProgress = 0,
                    enjoyedEpochMs = null,
                ),
            )
        }
    }

    suspend fun markRewardEnjoyed(id: String) {
        withContext(Dispatchers.IO) {
            val r = db.rewardsAndMiscDao().getRewards().firstOrNull { it.id == id } ?: return@withContext
            db.rewardsAndMiscDao().upsertReward(r.copy(enjoyedEpochMs = clock.now().toEpochMilli()))
        }
    }

    suspend fun deleteReward(id: String) {
        withContext(Dispatchers.IO) { db.rewardsAndMiscDao().deleteReward(id) }
    }

    suspend fun reserveEarnedTime(
        reservationId: String,
        requestedSeconds: Int,
        groupId: String,
    ): Result<LedgerEntry> = withContext(Dispatchers.IO) {
        db.withTransaction {
            val now = clock.now()
            val prefs = loadPrefsLocked()
            val (_, todayDate) = prefs.zonePolicy().activeZoneFor(now)
            val groups = db.sessionAndGroupDao().getGroups().mapNotNull {
                runCatching { json.decodeFromString<AppGroupRule>(it.ruleJson) }.getOrNull()
            }
            val group = groups.firstOrNull { it.id == groupId }
            val scheduleAllows = group?.schedules?.none { it.enabled && it.isActiveAt(now, ZoneId.of(prefs.homeZoneId)) } ?: true
            val dailyUsed = 0
            val ceilingRemaining = group?.dailyBudgetSeconds?.let { (it - dailyUsed).coerceAtLeast(0) }
            val ledger = db.rewardsAndMiscDao().getAllLedger().map { it.toDomain() }
            val res = BenefitLedger.reserveEarnedTime(
                existingEntries = ledger,
                reservationId = reservationId,
                requestedSeconds = requestedSeconds,
                dateLabel = todayDate.toString(),
                nowEpochMs = now.toEpochMilli(),
                policy = prefs.earnedEntertainmentPolicy,
                groupAllowsEarned = group?.earnedEntertainmentAllowed ?: true,
                scheduleAllowsEarned = scheduleAllows,
                dailyCeilingRemainingSeconds = ceilingRemaining,
            )
            res.onSuccess { entry ->
                db.rewardsAndMiscDao().insertLedgerIgnore(entry.toEntity())
            }
            res
        }
    }

    suspend fun settleEarnedReservation(reservationId: String, spentSeconds: Int) {
        withContext(Dispatchers.IO) {
            db.withTransaction {
                val now = clock.now()
                val prefs = loadPrefsLocked()
                val (_, todayDate) = prefs.zonePolicy().activeZoneFor(now)
                val ledger = db.rewardsAndMiscDao().getAllLedger().map { it.toDomain() }
                BenefitLedger.settleReservation(
                    existingEntries = ledger,
                    reservationId = reservationId,
                    verifiedSpentSeconds = spentSeconds,
                    dateLabel = todayDate.toString(),
                    nowEpochMs = now.toEpochMilli(),
                ).forEach { db.rewardsAndMiscDao().insertLedgerIgnore(it.toEntity()) }
            }
        }
    }

    suspend fun recordFeedback(alternativeId: String, rating: FeedbackRating) {
        withContext(Dispatchers.IO) {
            db.withTransaction {
                val nowMs = clock.now().toEpochMilli()
                db.rewardsAndMiscDao().insertFeedback(
                    AlternativeFeedbackEntity(
                        id = "fb-${UUID.randomUUID()}",
                        alternativeId = alternativeId,
                        rating = rating.name,
                        timestampEpochMs = nowMs,
                    ),
                )
                val prefs = loadPrefsLocked()
                if (prefs.experimentalBanditEnabled) {
                    val state = loadBanditLocked().copy(enabled = true)
                    val next = bandit.recordOutcome(state, alternativeId, rating)
                    db.rewardsAndMiscDao().upsertBanditState(BanditStateEntity(1, json.encodeToString(next)))
                }
            }
        }
    }

    suspend fun getBanditState(): BanditState = withContext(Dispatchers.IO) { loadBanditLocked() }

    suspend fun resetBanditState() {
        withContext(Dispatchers.IO) {
            db.rewardsAndMiscDao().upsertBanditState(BanditStateEntity(1, json.encodeToString(bandit.reset())))
        }
    }

    // --- Widget config & outbox ---

    suspend fun saveWidgetConfig(appWidgetId: Int, style: WidgetStyle, privacyMode: WidgetPrivacyMode) {
        withContext(Dispatchers.IO) {
            val prev = db.rewardsAndMiscDao().getWidgetConfig(appWidgetId)
            db.rewardsAndMiscDao().upsertWidgetConfig(
                WidgetConfigEntity(
                    appWidgetId = appWidgetId,
                    style = style.name,
                    privacyMode = privacyMode.name,
                    snapshotJson = prev?.snapshotJson,
                    renderedDateLabel = prev?.renderedDateLabel,
                    snapshotRevision = (prev?.snapshotRevision ?: 0L) + 1L,
                ),
            )
        }
    }

    suspend fun getWidgetConfig(appWidgetId: Int): WidgetConfigEntity? = withContext(Dispatchers.IO) {
        db.rewardsAndMiscDao().getWidgetConfig(appWidgetId)
    }

    suspend fun deleteWidgetConfig(appWidgetId: Int) {
        withContext(Dispatchers.IO) { db.rewardsAndMiscDao().deleteWidgetConfig(appWidgetId) }
    }

    suspend fun pendingOutbox(): List<EffectOutboxEntity> = withContext(Dispatchers.IO) {
        db.rewardsAndMiscDao().pendingOutbox()
    }

    suspend fun ackOutbox(key: String) = withContext(Dispatchers.IO) {
        db.rewardsAndMiscDao().ackOutbox(key)
    }

    // --- Privacy rights (§15) ---

    suspend fun buildExportPayload(appVersion: String, includePilot: Boolean = false): ExportPayload = withContext(Dispatchers.IO) {
        val prefs = loadPrefsLocked()
        val days = db.activityDao().getEarningDays().map { it.toDomain() }
        val streak = db.activityDao().getStreak()?.toDomain(days) ?: StreakProjection(days = days)
        val pList = db.projectDao().getAllProjects()
        val mByP = db.projectDao().getAllMilestones().groupBy { it.projectId }
        val tByP = db.projectDao().getAllTasks().groupBy { it.projectId }
        val rByP = db.projectDao().getAllResources().groupBy { it.projectId }
        val projects = pList.map { p ->
            p.toDomain(
                mByP[p.id].orEmpty().map { it.toDomain() },
                tByP[p.id].orEmpty().map { it.toDomain() },
                rByP[p.id].orEmpty().map { it.toDomain() },
            )
        }
        val events = db.activityDao().getAllEvents().map { it.toDomain() }
        val ledger = db.rewardsAndMiscDao().getAllLedger().map { it.toDomain() }
        val rewards = db.rewardsAndMiscDao().getRewards().map { it.toDomain() }
        ExportPayload(
            schemaVersion = 1,
            exportedEpochMs = clock.now().toEpochMilli(),
            appVersion = appVersion,
            homeZoneId = prefs.homeZoneId,
            streakSummary = streak,
            projects = projects,
            activityEvents = events,
            ledgerEntries = ledger,
            rewards = rewards,
            pilotIncluded = includePilot && prefs.pilotEnrolled,
            pilotSummaryNote = if (includePilot && prefs.pilotEnrolled) "Week ${prefs.pilotWeek} exploratory pilot (non-causal self-directed observation)." else null,
        )
    }

    suspend fun clearBehaviorHistory() {
        withContext(Dispatchers.IO) {
            db.withTransaction {
                db.sessionAndGroupDao().clearSlices()
                db.sessionAndGroupDao().clearMetrics()
                db.sessionAndGroupDao().clearActiveSession()
            }
        }
    }

    suspend fun resetSuggestions() {
        withContext(Dispatchers.IO) {
            db.withTransaction {
                db.rewardsAndMiscDao().clearFeedback()
                db.rewardsAndMiscDao().clearBanditState()
                val prefs = loadPrefsLocked()
                savePrefsLocked(prefs.copy(experimentalBanditEnabled = false), clock.now().toEpochMilli())
            }
        }
    }

    /** Erase-all wipes every table in one transaction; caller cancels workers/reminders/overlays/widgets. */
    suspend fun eraseAllData() {
        withContext(Dispatchers.IO) {
            db.withTransaction {
                db.preferencesDao().clear()
                db.projectDao().clearAll()
                db.activityDao().clearEvents()
                db.activityDao().clearOccurrences()
                db.activityDao().clearEarningDays()
                db.activityDao().clearStreak()
                db.sessionAndGroupDao().clearGroups()
                db.sessionAndGroupDao().clearActiveSession()
                db.sessionAndGroupDao().clearSlices()
                db.sessionAndGroupDao().clearMetrics()
                db.rewardsAndMiscDao().clearLedger()
                db.rewardsAndMiscDao().clearRewards()
                db.rewardsAndMiscDao().clearFeedback()
                db.rewardsAndMiscDao().clearWidgetConfigs()
                db.rewardsAndMiscDao().clearOutbox()
                db.rewardsAndMiscDao().clearBanditState()
            }
        }
    }

    // --- Helpers ---

    private suspend fun loadPrefsLocked(): UserPreferences =
        db.preferencesDao().get()?.let {
            runCatching { json.decodeFromString<UserPreferences>(it.payloadJson) }.getOrNull()
        } ?: UserPreferences(homeZoneId = defaultZoneId)

    private suspend fun savePrefsLocked(prefs: UserPreferences, nowMs: Long) {
        db.preferencesDao().upsert(PreferencesEntity(1, json.encodeToString(prefs), nowMs))
    }

    private suspend fun loadBanditLocked(): BanditState =
        db.rewardsAndMiscDao().getBanditState()?.let {
            runCatching { json.decodeFromString<BanditState>(it.stateJson) }.getOrNull()
        } ?: BanditState()

    private suspend fun enqueueOutboxLocked(kind: String, key: String) {
        db.rewardsAndMiscDao().enqueueOutbox(
            EffectOutboxEntity(
                effectKey = key,
                kind = kind,
                payloadJson = "{}",
                createdEpochMs = clock.now().toEpochMilli(),
            ),
        )
    }

    private suspend fun ProjectDao.getAllMilestones(): List<MilestoneEntity> =
        getAllProjects().flatMap { getMilestones(it.id) }

    private suspend fun ProjectDao.getAllTasks(): List<TaskEntity> =
        getAllProjects().flatMap { getTasks(it.id) }

    private suspend fun ProjectDao.getAllResources(): List<LinkedResourceEntity> = getAllResourcesList()
}

// --- Mapping extensions ---

private fun ProjectEntity.toDomain(
    milestones: List<Milestone>,
    tasks: List<ProjectTask>,
    resources: List<LinkedResource>,
) = Project(
    id = id, title = title, outcome = outcome, starterTemplateId = starterTemplateId,
    status = ProjectStatus.valueOf(status), orderIndex = orderIndex, notes = notes,
    lastContextSummary = lastContextSummary, createdEpochMs = createdEpochMs,
    completedEpochMs = completedEpochMs, archivedEpochMs = archivedEpochMs,
    milestones = milestones, tasks = tasks, resources = resources,
)

private fun Project.toEntity() = ProjectEntity(
    id = id, title = title, outcome = outcome, starterTemplateId = starterTemplateId,
    status = status.name, orderIndex = orderIndex, notes = notes,
    lastContextSummary = lastContextSummary, createdEpochMs = createdEpochMs,
    completedEpochMs = completedEpochMs, archivedEpochMs = archivedEpochMs,
)

private fun MilestoneEntity.toDomain() = Milestone(id, projectId, orderIndex, title, finishCondition, completedEpochMs)
private fun Milestone.toEntity() = MilestoneEntity(id, projectId, orderIndex, title, finishCondition, completedEpochMs)

private fun TaskEntity.toDomain() = ProjectTask(
    id, projectId, milestoneId, orderIndex, title, actionVerb, minutes,
    EnergyBand.valueOf(energy), WorkContext.valueOf(context), expectedOutput,
    smallerOption, nextStep, completedEpochMs, savedOutput, isOfflineConfirmation,
)

private fun ProjectTask.toEntity() = TaskEntity(
    id, projectId, milestoneId, orderIndex, title, actionVerb, minutes,
    energy.name, context.name, expectedOutput, smallerOption, nextStep,
    completedEpochMs, savedOutput, isOfflineConfirmation,
)

private fun LinkedResourceEntity.toDomain() = LinkedResource(id, url, title, userNote, addedEpochMs, isApplied)
private fun LinkedResource.toEntity(projectId: String) = LinkedResourceEntity(id, projectId, url, title, userNote, addedEpochMs, isApplied)

private fun ActivityEventEntity.toDomain() = ActivityEvent(
    eventId = eventId, occurrenceId = occurrenceId, category = ActivityCategory.valueOf(category),
    isQualifying = isQualifying, completedEpochMs = completedEpochMs, daySequenceId = daySequenceId,
    dateLabel = dateLabel, zoneId = zoneId, activeSeconds = activeSeconds,
    hasNonEmptyOutput = hasNonEmptyOutput, explicitConfirmation = explicitConfirmation,
    isPredefinedAccessibleRecovery = isPredefinedAccessibleRecovery, title = title, summary = summary,
    projectId = projectId, reversedByEventId = reversedByEventId, isReversed = isReversed,
)

private fun EarningDayEntity.toDomain() = EarningDay(
    sequenceId, dateLabel, zoneId, startEpochMs, endEpochMs, DayStatus.valueOf(status), isZoneMigrationGap,
)

private fun EarningDay.toEntity() = EarningDayEntity(
    sequenceId, dateLabel, zoneId, startEpochMs, endEpochMs, status.name, isZoneMigrationGap,
)

private fun StreakProjectionEntity.toDomain(days: List<EarningDay>) = StreakProjection(
    currentStreak = currentStreak, bestStreak = bestStreak, totalActiveDays = totalActiveDays,
    totalProtectedDays = totalProtectedDays, graceBalance = graceBalance,
    earnedDaysSinceGraceUsed = earnedDaysSinceGraceUsed,
    hasReceivedInitialGrace = hasReceivedInitialGrace, earnedToday = earnedToday,
    graceUsedYesterday = graceUsedYesterday, returningAfterGap = returningAfterGap,
    clockAnomalyDetected = clockAnomalyDetected, activeMilestoneDay = activeMilestoneDay,
    reconciledThroughDate = reconciledThroughDate, revision = revision, days = days,
)

private fun StreakProjection.toEntity() = StreakProjectionEntity(
    id = 1, currentStreak = currentStreak, bestStreak = bestStreak,
    totalActiveDays = totalActiveDays, totalProtectedDays = totalProtectedDays,
    graceBalance = graceBalance, earnedDaysSinceGraceUsed = earnedDaysSinceGraceUsed,
    hasReceivedInitialGrace = hasReceivedInitialGrace, earnedToday = earnedToday,
    graceUsedYesterday = graceUsedYesterday, returningAfterGap = returningAfterGap,
    clockAnomalyDetected = clockAnomalyDetected, activeMilestoneDay = activeMilestoneDay,
    reconciledThroughDate = reconciledThroughDate, revision = revision,
)

private fun SessionSliceEntity.toDomain() = SessionSlice(
    sliceId, sessionId, groupId, packageName, dateLabel, startEpochMs, endEpochMs,
    activeSeconds, SliceConfidence.valueOf(confidence),
)

private fun SessionSlice.toEntity() = SessionSliceEntity(
    sliceId, sessionId, groupId, packageName, dateLabel, startEpochMs, endEpochMs,
    activeSeconds, confidence.name,
)

private fun ObservedSessionMetricEntity.toDomain() = ObservedSessionMetric(
    sessionId, groupId, originalPlannedSeconds, observedSelectedSeconds, extensionUsed,
    endingKnown, returnedWithinFiveMinutes, hadExplicitReentryReason,
)

private fun ObservedSessionMetric.toEntity(endedEpochMs: Long) = ObservedSessionMetricEntity(
    sessionId, groupId, originalPlannedSeconds, observedSelectedSeconds, extensionUsed,
    endingKnown, returnedWithinFiveMinutes, hadExplicitReentryReason, endedEpochMs,
)

private fun RewardLedgerEntity.toDomain() = LedgerEntry(
    entryId, sourceKey, RewardCurrency.valueOf(currency),
    dev.momentum.daily.domain.LedgerEntryType.valueOf(type), amount, dateLabel,
    createdEpochMs, reason, reservationId, reversedEntryId, activityId,
)

private fun LedgerEntry.toEntity() = RewardLedgerEntity(
    entryId, sourceKey, currency.name, type.name, amount, dateLabel,
    createdEpochMs, reason, reservationId, reversedEntryId, activityId,
)

private fun RealWorldRewardEntity.toDomain() = RealWorldReward(
    id, title, note, RewardTriggerType.valueOf(triggerType), targetCount, currentProgress, enjoyedEpochMs,
)

private fun AlternativeFeedbackEntity.toDomain() = AlternativeFeedback(
    alternativeId, FeedbackRating.valueOf(rating), timestampEpochMs,
)
