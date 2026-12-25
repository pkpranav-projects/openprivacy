package dev.momentum.daily.domain

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Serializable
enum class ActivityCategory(val canQualifyForStreak: Boolean) {
    TASK_OUTPUT(true),
    OFFLINE_CONFIRMATION(true),
    FOCUS_INTERVAL(true),
    RECOVERY_TIMED(true),
    RECOVERY_NONTIMED(true),
    APPLIED_LEARNING(true),
    NON_QUALIFYING(false),
}

/**
 * Immutable qualifying/non-qualifying event linked to a unique completion occurrence.
 * Reversals append/flag rather than mutate history destructively.
 */
@Serializable
data class ActivityEvent(
    val eventId: String,
    val occurrenceId: String,
    val category: ActivityCategory,
    val isQualifying: Boolean,
    val completedEpochMs: Long,
    val daySequenceId: Long,
    val dateLabel: String,
    val zoneId: String,
    val activeSeconds: Int = 0,
    val hasNonEmptyOutput: Boolean = false,
    val explicitConfirmation: Boolean = false,
    val isPredefinedAccessibleRecovery: Boolean = false,
    val title: String,
    val summary: String = "",
    val projectId: String? = null,
    val reversedByEventId: String? = null,
    val isReversed: Boolean = false,
    val isSyntheticDemo: Boolean = false,
)

@Serializable
data class StreakPolicy(
    val graceEnabled: Boolean = true,
    val maxGraceBalance: Int = 1,
    val replenishEarnedDaysRequired: Int = 7,
    val minQualifyingActiveSeconds: Int = 120,
)

@Serializable
data class StreakProjection(
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val totalActiveDays: Int = 0,
    val totalProtectedDays: Int = 0,
    val graceBalance: Int = 0,
    val earnedDaysSinceGraceUsed: Int = 0,
    val hasReceivedInitialGrace: Boolean = false,
    val earnedToday: Boolean = false,
    val graceUsedYesterday: Boolean = false,
    val returningAfterGap: Boolean = false,
    val clockAnomalyDetected: Boolean = false,
    val activeMilestoneDay: Int? = null,
    val reconciledThroughDate: String? = null,
    val revision: Long = 0L,
    val days: List<EarningDay> = emptyList(),
)

data class SevenDayCell(
    val dateLabel: String,
    val dayOfWeekShort: String,
    val status: DayStatus,
    val isToday: Boolean,
)

object StreakMilestones {
    val values: Set<Int> = setOf(7, 30, 100, 365)
}

object StreakCalculator {

    /**
     * Validates whether a candidate event actually meets §05 qualifying criteria.
     * Opening the app, widget taps, waiting through countdowns, XP, or importing links never qualify.
     */
    fun qualifies(
        category: ActivityCategory,
        activeSeconds: Int,
        hasNonEmptyOutput: Boolean,
        explicitConfirmation: Boolean,
        isPredefinedAccessibleRecovery: Boolean,
        policy: StreakPolicy = StreakPolicy(),
    ): Boolean {
        if (!category.canQualifyForStreak) return false
        return when (category) {
            ActivityCategory.TASK_OUTPUT -> hasNonEmptyOutput && explicitConfirmation
            ActivityCategory.OFFLINE_CONFIRMATION -> explicitConfirmation
            ActivityCategory.FOCUS_INTERVAL ->
                activeSeconds >= policy.minQualifyingActiveSeconds && explicitConfirmation
            ActivityCategory.RECOVERY_TIMED ->
                activeSeconds >= policy.minQualifyingActiveSeconds && explicitConfirmation
            ActivityCategory.RECOVERY_NONTIMED ->
                isPredefinedAccessibleRecovery && explicitConfirmation
            ActivityCategory.APPLIED_LEARNING -> hasNonEmptyOutput && explicitConfirmation
            ActivityCategory.NON_QUALIFYING -> false
        }
    }

    /**
     * Deterministically derives streak, grace balance, calendar statuses, and milestones
     * from immutable activity events and the active policy.
     *
     * Rules (§05):
     * - One eligible day increments current streak exactly once.
     * - Current open day is never marked missed.
     * - First earned day grants one free grace credit (if enabled and not yet received), capped at 1.
     * - Unprocessed closed empty days with an active streak + enabled grace + balance > 0 consume
     *   1 credit, preserve the streak count without adding a day, and are marked PROTECTED.
     * - Protected days never count as active work and never extend bestStreak.
     * - After a credit is consumed, grace replenishes after 7 further distinct earned days.
     * - Reversing an event recomputes from remaining events; day stays earned if another event remains.
     * - Zone migration skipped labels do not consume grace.
     */
    fun compute(
        events: List<ActivityEvent>,
        now: Instant,
        zonePolicy: DayZonePolicy,
        streakPolicy: StreakPolicy = StreakPolicy(),
        migrationGapDates: Set<String> = emptySet(),
        lastObservedInstant: Instant? = null,
        acknowledgedMilestones: Set<Int> = emptySet(),
        revision: Long = 0L,
    ): StreakProjection {
        val clockAnomaly = DayPolicy.detectClockJumpBack(lastObservedInstant, now)
        val (todayZone, todayDate) = zonePolicy.activeZoneFor(now)
        val activeEvents = events.filter {
            !it.isReversed && it.isQualifying && !it.isSyntheticDemo &&
                qualifies(
                    category = it.category,
                    activeSeconds = it.activeSeconds,
                    hasNonEmptyOutput = it.hasNonEmptyOutput,
                    explicitConfirmation = it.explicitConfirmation,
                    isPredefinedAccessibleRecovery = it.isPredefinedAccessibleRecovery,
                    policy = streakPolicy,
                )
        }

        val earnedByDate: Map<String, List<ActivityEvent>> = activeEvents.groupBy { it.dateLabel }
        val earliestEarnedDate = earnedByDate.keys
            .map { LocalDate.parse(it) }
            .minOrNull()

        if (earliestEarnedDate == null) {
            val (start, end) = DayPolicy.dayBounds(todayDate, todayZone)
            val todayOpen = EarningDay(
                sequenceId = 1L,
                dateLabel = todayDate.toString(),
                zoneId = todayZone.id,
                startEpochMs = start.toEpochMilli(),
                endEpochMs = end.toEpochMilli(),
                status = DayStatus.OPEN,
            )
            return StreakProjection(
                currentStreak = 0,
                bestStreak = 0,
                totalActiveDays = 0,
                totalProtectedDays = 0,
                graceBalance = 0,
                earnedDaysSinceGraceUsed = 0,
                hasReceivedInitialGrace = false,
                earnedToday = false,
                graceUsedYesterday = false,
                returningAfterGap = false,
                clockAnomalyDetected = clockAnomaly,
                activeMilestoneDay = null,
                reconciledThroughDate = todayDate.minusDays(1).toString(),
                revision = revision,
                days = listOf(todayOpen),
            )
        }

        val startDate = if (earliestEarnedDate.isBefore(todayDate)) earliestEarnedDate else todayDate
        val endDate = todayDate

        var current = 0
        var best = 0
        var totalActive = 0
        var totalProtected = 0
        var graceBalance = 0
        var hasReceivedInitialGrace = false
        var waitingForReplenish = false
        var earnedSinceUsed = 0
        var seq = 1L
        val derivedDays = mutableListOf<EarningDay>()
        var hadRunBeforeGap = false

        var cursor = startDate
        while (!cursor.isAfter(endDate)) {
            val dateStr = cursor.toString()
            val isToday = cursor == todayDate
            val dayEvents = earnedByDate[dateStr].orEmpty()
            val zoneIdForDay = dayEvents.firstOrNull()?.zoneId ?: todayZone.id
            val (dayStart, dayEnd) = DayPolicy.dayBounds(cursor, ZoneId.of(zoneIdForDay))
            val isMigrationGap = dateStr in migrationGapDates

            val status: DayStatus = when {
                dayEvents.isNotEmpty() -> {
                    current += 1
                    totalActive += 1
                    if (current > best) best = current
                    if (!hasReceivedInitialGrace) {
                        hasReceivedInitialGrace = true
                        if (streakPolicy.graceEnabled) {
                            graceBalance = streakPolicy.maxGraceBalance.coerceAtLeast(0).coerceAtMost(1)
                        }
                    } else if (waitingForReplenish) {
                        earnedSinceUsed += 1
                        if (earnedSinceUsed >= streakPolicy.replenishEarnedDaysRequired) {
                            if (streakPolicy.graceEnabled) {
                                graceBalance = streakPolicy.maxGraceBalance.coerceAtLeast(0).coerceAtMost(1)
                            }
                            waitingForReplenish = false
                            earnedSinceUsed = 0
                        }
                    }
                    DayStatus.EARNED
                }

                isToday -> DayStatus.OPEN

                isMigrationGap -> {
                    // Calendar label skipped strictly because of a zone change: preserve run without consuming grace.
                    DayStatus.OPEN
                }

                else -> {
                    // Closed empty day
                    if (current > 0) {
                        if (streakPolicy.graceEnabled && graceBalance > 0) {
                            graceBalance -= 1
                            totalProtected += 1
                            waitingForReplenish = true
                            earnedSinceUsed = 0
                            DayStatus.PROTECTED
                        } else {
                            hadRunBeforeGap = true
                            current = 0
                            DayStatus.MISSED
                        }
                    } else {
                        DayStatus.MISSED
                    }
                }
            }

            derivedDays += EarningDay(
                sequenceId = seq++,
                dateLabel = dateStr,
                zoneId = zoneIdForDay,
                startEpochMs = dayStart.toEpochMilli(),
                endEpochMs = dayEnd.toEpochMilli(),
                status = status,
                isZoneMigrationGap = isMigrationGap,
            )
            cursor = cursor.plusDays(1)
        }

        val todayStr = todayDate.toString()
        val yesterdayStr = todayDate.minusDays(1).toString()
        val earnedToday = derivedDays.any { it.dateLabel == todayStr && it.status == DayStatus.EARNED }
        val graceUsedYesterday = derivedDays.any { it.dateLabel == yesterdayStr && it.status == DayStatus.PROTECTED }
        val returningAfterGap = !earnedToday && current == 0 && (hadRunBeforeGap || totalActive > 0)
        val activeMilestone = if (earnedToday && current in StreakMilestones.values && current !in acknowledgedMilestones) {
            current
        } else {
            null
        }

        return StreakProjection(
            currentStreak = current,
            bestStreak = best,
            totalActiveDays = totalActive,
            totalProtectedDays = totalProtected,
            graceBalance = if (streakPolicy.graceEnabled) graceBalance.coerceIn(0, 1) else 0,
            earnedDaysSinceGraceUsed = earnedSinceUsed,
            hasReceivedInitialGrace = hasReceivedInitialGrace,
            earnedToday = earnedToday,
            graceUsedYesterday = graceUsedYesterday,
            returningAfterGap = returningAfterGap,
            clockAnomalyDetected = clockAnomaly,
            activeMilestoneDay = activeMilestone,
            reconciledThroughDate = yesterdayStr,
            revision = revision,
            days = derivedDays,
        )
    }

    /** Builds an ordered 7-day strip ending on today's local date (oldest → today). */
    fun sevenDayStrip(projection: StreakProjection, today: LocalDate): List<SevenDayCell> {
        val byDate = projection.days.associateBy { it.dateLabel }
        return (6 downTo 0).map { offset ->
            val date = today.minusDays(offset.toLong())
            val key = date.toString()
            val status = when {
                date.isAfter(today) -> DayStatus.FUTURE
                date == today -> byDate[key]?.status?.takeIf { it == DayStatus.EARNED } ?: DayStatus.OPEN
                else -> byDate[key]?.status ?: DayStatus.MISSED
            }
            val letter = date.dayOfWeek.name.take(1)
            SevenDayCell(
                dateLabel = key,
                dayOfWeekShort = letter,
                status = status,
                isToday = date == today,
            )
        }
    }
}
