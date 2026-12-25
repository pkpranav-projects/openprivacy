package dev.momentum.daily.domain

import kotlinx.serialization.Serializable

@Serializable
enum class RewardCurrency {
    XP,
    ENTERTAINMENT_SECONDS,
}

@Serializable
enum class LedgerEntryType {
    XP_AWARD,
    XP_REVERSAL,
    ENTERTAINMENT_ACCRUAL,
    ENTERTAINMENT_RESERVE,
    ENTERTAINMENT_SPEND,
    ENTERTAINMENT_REFUND,
    ENTERTAINMENT_EXPIRE,
    ENTERTAINMENT_REVERSAL,
}

/**
 * Append-only, reversible ledger entry (§12).
 * Unique [sourceKey] guarantees idempotency across retries, concurrent taps, and edits.
 * All wallet quantities are strict integers (XP points or integer seconds).
 */
@Serializable
data class LedgerEntry(
    val entryId: String,
    val sourceKey: String,
    val currency: RewardCurrency,
    val type: LedgerEntryType,
    val amount: Int,
    val dateLabel: String,
    val createdEpochMs: Long,
    val reason: String,
    val reservationId: String? = null,
    val reversedEntryId: String? = null,
    val activityId: String? = null,
)

@Serializable
data class EarnedEntertainmentPolicy(
    val enabled: Boolean = false, // Disabled by default per §12
    val qualifyingFocusSecondsPerGrant: Int = 900, // 15 minutes
    val grantSecondsPerBlock: Int = 300, // 5 minutes earned
    val dailyIssuanceCapSeconds: Int = 1800, // 30 minutes cap
    val allowCarryover: Boolean = false,
)

@Serializable
data class EarnedBalanceSnapshot(
    val dateLabel: String,
    val accruedSeconds: Int = 0,
    val reservedSeconds: Int = 0,
    val spentSeconds: Int = 0,
    val refundedSeconds: Int = 0,
    val expiredSeconds: Int = 0,
    val carryRemainderFocusSeconds: Int = 0,
    val activeReservationId: String? = null,
    val openReservedSeconds: Int = reservedSeconds,
) {
    /** Available spendable seconds for the day; never negative, never double-counts settled reservations. */
    val availableSeconds: Int
        get() = (accruedSeconds - openReservedSeconds - spentSeconds - expiredSeconds)
            .coerceAtLeast(0)
}

@Serializable
data class SkillLevelSummary(
    val totalXp: Int,
    val level: Int,
    val xpIntoLevel: Int,
    val xpPerLevel: Int = 250,
    val explanation: String = "One level per 250 XP recorded. Levels track practice, not competence.",
)

@Serializable
enum class RewardTriggerType {
    SMALL_ACTIONS_COUNT,
    MILESTONE_COUNT,
    PROJECT_COMPLETE,
    FOCUS_MINUTES,
}

@Serializable
data class RealWorldReward(
    val id: String,
    val title: String,
    val note: String = "",
    val triggerType: RewardTriggerType,
    val targetCount: Int,
    val currentProgress: Int = 0,
    val enjoyedEpochMs: Long? = null,
) {
    val isAvailable: Boolean get() = currentProgress >= targetCount && enjoyedEpochMs == null
    val isEnjoyed: Boolean get() = enjoyedEpochMs != null
}

object XpRates {
    const val SMALL_TASK = 10
    const val FOCUS_15_MIN = 25
    const val STRUCTURED_PRACTICE = 30
    const val MILESTONE = 100
    const val PROJECT_COMPLETE = 500
    const val XP_PER_LEVEL = 250
}

object BenefitLedger {

    /**
     * Computes single highest applicable activity XP award for an activity ID (§12).
     * Never sums overlapping task + focus conditions sharing the same activity ID.
     * Rest earns daily streak credit without XP farming.
     */
    fun xpForActivity(
        category: ActivityCategory,
        activeSeconds: Int,
        isStructuredPractice: Boolean = false,
    ): Int = when (category) {
        ActivityCategory.RECOVERY_TIMED,
        ActivityCategory.RECOVERY_NONTIMED,
        ActivityCategory.NON_QUALIFYING,
        -> 0
        ActivityCategory.APPLIED_LEARNING ->
            if (isStructuredPractice) XpRates.STRUCTURED_PRACTICE else maxOf(XpRates.SMALL_TASK, XpRates.STRUCTURED_PRACTICE)
        ActivityCategory.FOCUS_INTERVAL -> when {
            activeSeconds >= 900 -> XpRates.FOCUS_15_MIN
            activeSeconds >= 120 -> XpRates.SMALL_TASK
            else -> 0
        }
        ActivityCategory.TASK_OUTPUT,
        ActivityCategory.OFFLINE_CONFIRMATION,
        -> if (activeSeconds >= 900) maxOf(XpRates.SMALL_TASK, XpRates.FOCUS_15_MIN) else XpRates.SMALL_TASK
    }

    /**
     * Creates an idempotent XP award entry for an activity, upgrading only the delta
     * if the same activityId already received a lower award (e.g., task saved then 15m focus finished).
     */
    fun createActivityXpEntry(
        existingEntries: List<LedgerEntry>,
        activityId: String,
        candidateXp: Int,
        dateLabel: String,
        nowEpochMs: Long,
        reason: String,
    ): LedgerEntry? {
        if (candidateXp <= 0) return null
        val alreadyAwarded = existingEntries
            .filter { it.currency == RewardCurrency.XP && it.activityId == activityId && it.type == LedgerEntryType.XP_AWARD }
            .sumOf { it.amount }
        val delta = candidateXp - alreadyAwarded
        if (delta <= 0) return null
        val sourceKey = "xp:activity:$activityId:$candidateXp"
        if (existingEntries.any { it.sourceKey == sourceKey }) return null
        return LedgerEntry(
            entryId = "le-$sourceKey-$nowEpochMs",
            sourceKey = sourceKey,
            currency = RewardCurrency.XP,
            type = LedgerEntryType.XP_AWARD,
            amount = delta,
            dateLabel = dateLabel,
            createdEpochMs = nowEpochMs,
            reason = reason,
            activityId = activityId,
        )
    }

    /** One-time milestone or project completion bonus (never re-earned on reopen). */
    fun createOneTimeBonus(
        existingEntries: List<LedgerEntry>,
        uniqueObjectKey: String, // e.g. "milestone:m1" or "project:p1"
        amount: Int,
        dateLabel: String,
        nowEpochMs: Long,
        reason: String,
    ): LedgerEntry? {
        if (amount <= 0) return null
        val sourceKey = "xp:onetime:$uniqueObjectKey"
        if (existingEntries.any { it.sourceKey == sourceKey }) return null
        return LedgerEntry(
            entryId = "le-$sourceKey-$nowEpochMs",
            sourceKey = sourceKey,
            currency = RewardCurrency.XP,
            type = LedgerEntryType.XP_AWARD,
            amount = amount,
            dateLabel = dateLabel,
            createdEpochMs = nowEpochMs,
            reason = reason,
        )
    }

    fun totalXp(entries: List<LedgerEntry>): Int =
        entries
            .filter { it.currency == RewardCurrency.XP }
            .sumOf { entry ->
                when (entry.type) {
                    LedgerEntryType.XP_AWARD -> entry.amount
                    LedgerEntryType.XP_REVERSAL -> -entry.amount
                    else -> 0
                }
            }
            .coerceAtLeast(0)

    fun skillLevel(entries: List<LedgerEntry>): SkillLevelSummary {
        val xp = totalXp(entries)
        return SkillLevelSummary(
            totalXp = xp,
            level = 1 + (xp / XpRates.XP_PER_LEVEL),
            xpIntoLevel = xp % XpRates.XP_PER_LEVEL,
            xpPerLevel = XpRates.XP_PER_LEVEL,
        )
    }

    /**
     * Derives the integer-seconds earned entertainment balance for [dateLabel]
     * from the append-only ledger (§12). Handles midnight expiration cleanly.
     */
    fun earnedBalanceForDay(
        entries: List<LedgerEntry>,
        dateLabel: String,
        qualifyingFocusSecondsToday: Int,
        policy: EarnedEntertainmentPolicy,
    ): EarnedBalanceSnapshot {
        val dayEntries = entries.filter {
            it.currency == RewardCurrency.ENTERTAINMENT_SECONDS && it.dateLabel == dateLabel
        }
        val accrued = dayEntries.filter { it.type == LedgerEntryType.ENTERTAINMENT_ACCRUAL }.sumOf { it.amount }
        val reserved = dayEntries.filter { it.type == LedgerEntryType.ENTERTAINMENT_RESERVE }.sumOf { it.amount }
        val spent = dayEntries.filter { it.type == LedgerEntryType.ENTERTAINMENT_SPEND }.sumOf { it.amount }
        val refunded = dayEntries.filter { it.type == LedgerEntryType.ENTERTAINMENT_REFUND }.sumOf { it.amount }
        val expired = dayEntries.filter { it.type == LedgerEntryType.ENTERTAINMENT_EXPIRE }.sumOf { it.amount }

        val block = policy.qualifyingFocusSecondsPerGrant.coerceAtLeast(60)
        val remainder = qualifyingFocusSecondsToday.coerceAtLeast(0) % block
        val settledReservationIds = dayEntries
            .filter {
                (it.type == LedgerEntryType.ENTERTAINMENT_SPEND || it.type == LedgerEntryType.ENTERTAINMENT_EXPIRE) &&
                    it.reservationId != null
            }
            .mapNotNull { it.reservationId }
            .toSet()
        val openReserved = dayEntries
            .filter {
                it.type == LedgerEntryType.ENTERTAINMENT_RESERVE &&
                    (it.reservationId == null || it.reservationId !in settledReservationIds)
            }
            .sumOf { it.amount }
        val activeRes = dayEntries
            .filter { it.type == LedgerEntryType.ENTERTAINMENT_RESERVE && it.reservationId != null }
            .mapNotNull { it.reservationId }
            .firstOrNull { it !in settledReservationIds }

        return EarnedBalanceSnapshot(
            dateLabel = dateLabel,
            accruedSeconds = accrued.coerceAtLeast(0),
            reservedSeconds = reserved.coerceAtLeast(0),
            spentSeconds = spent.coerceAtLeast(0),
            refundedSeconds = refunded.coerceAtLeast(0),
            expiredSeconds = expired.coerceAtLeast(0),
            carryRemainderFocusSeconds = remainder,
            activeReservationId = activeRes,
            openReservedSeconds = openReserved.coerceAtLeast(0),
        )
    }

    /**
     * Computes newly issuable earned entertainment seconds given cumulative qualifying focus
     * seconds today. Matches fixtures A22 (14→0, +1→5, +60→25 total) and A23 (120→30 cap).
     */
    fun computeNewAccrualEntry(
        existingEntries: List<LedgerEntry>,
        totalQualifyingFocusSecondsToday: Int,
        dateLabel: String,
        nowEpochMs: Long,
        policy: EarnedEntertainmentPolicy,
        sourceEventId: String,
    ): LedgerEntry? {
        if (!policy.enabled) return null
        val block = policy.qualifyingFocusSecondsPerGrant.coerceAtLeast(60)
        val grantPerBlock = policy.grantSecondsPerBlock.coerceAtLeast(60)
        val blocksEarned = (totalQualifyingFocusSecondsToday.coerceAtLeast(0) / block)
        val targetAccrued = (blocksEarned * grantPerBlock).coerceAtMost(policy.dailyIssuanceCapSeconds.coerceAtLeast(0))
        val alreadyAccrued = existingEntries
            .filter {
                it.currency == RewardCurrency.ENTERTAINMENT_SECONDS &&
                    it.dateLabel == dateLabel &&
                    it.type == LedgerEntryType.ENTERTAINMENT_ACCRUAL
            }
            .sumOf { it.amount }
        val delta = targetAccrued - alreadyAccrued
        if (delta <= 0) return null
        val sourceKey = "ee:accrual:$dateLabel:$targetAccrued"
        if (existingEntries.any { it.sourceKey == sourceKey }) return null
        return LedgerEntry(
            entryId = "le-$sourceKey-$nowEpochMs",
            sourceKey = sourceKey,
            currency = RewardCurrency.ENTERTAINMENT_SECONDS,
            type = LedgerEntryType.ENTERTAINMENT_ACCRUAL,
            amount = delta,
            dateLabel = dateLabel,
            createdEpochMs = nowEpochMs,
            reason = "Earned from $blocksEarned × ${block / 60} min focus",
            activityId = sourceEventId,
        )
    }

    /** Validates and creates one reservation entry tied to a unique reservation ID. */
    fun reserveEarnedTime(
        existingEntries: List<LedgerEntry>,
        reservationId: String,
        requestedSeconds: Int,
        dateLabel: String,
        nowEpochMs: Long,
        policy: EarnedEntertainmentPolicy,
        groupAllowsEarned: Boolean,
        scheduleAllowsEarned: Boolean,
        dailyCeilingRemainingSeconds: Int?,
    ): Result<LedgerEntry> {
        if (!policy.enabled) return Result.failure(IllegalStateException("Earned entertainment is disabled."))
        if (!groupAllowsEarned) return Result.failure(IllegalStateException("Selected group does not allow earned time."))
        if (!scheduleAllowsEarned) return Result.failure(IllegalStateException("Current schedule blocks earned time."))
        if (requestedSeconds <= 0) return Result.failure(IllegalArgumentException("Requested seconds must be positive."))

        val sourceKey = "ee:reserve:$reservationId"
        existingEntries.firstOrNull { it.sourceKey == sourceKey }?.let { return Result.success(it) }

        val bal = earnedBalanceForDay(existingEntries, dateLabel, 0, policy)
        if (requestedSeconds > bal.availableSeconds) {
            return Result.failure(IllegalStateException("Not enough earned time available today."))
        }
        if (dailyCeilingRemainingSeconds != null && requestedSeconds > dailyCeilingRemainingSeconds) {
            return Result.failure(IllegalStateException("Earned time cannot exceed the daily ceiling."))
        }

        return Result.success(
            LedgerEntry(
                entryId = "le-$sourceKey-$nowEpochMs",
                sourceKey = sourceKey,
                currency = RewardCurrency.ENTERTAINMENT_SECONDS,
                type = LedgerEntryType.ENTERTAINMENT_RESERVE,
                amount = requestedSeconds,
                dateLabel = dateLabel,
                createdEpochMs = nowEpochMs,
                reason = "Reserved for timed pass",
                reservationId = reservationId,
            ),
        )
    }

    /**
     * Idempotently settles a reservation after verified spend or manual pass exit.
     * Refunds unused seconds up to the reserved amount; never charges twice or goes negative.
     */
    fun settleReservation(
        existingEntries: List<LedgerEntry>,
        reservationId: String,
        verifiedSpentSeconds: Int,
        dateLabel: String,
        nowEpochMs: Long,
    ): List<LedgerEntry> {
        val reserve = existingEntries.firstOrNull {
            it.type == LedgerEntryType.ENTERTAINMENT_RESERVE && it.reservationId == reservationId
        } ?: return emptyList()

        val spendKey = "ee:spend:$reservationId"
        if (existingEntries.any { it.sourceKey == spendKey }) return emptyList()

        val clampedSpent = verifiedSpentSeconds.coerceIn(0, reserve.amount)
        val unused = (reserve.amount - clampedSpent).coerceAtLeast(0)
        val out = mutableListOf<LedgerEntry>()
        out += LedgerEntry(
            entryId = "le-$spendKey-$nowEpochMs",
            sourceKey = spendKey,
            currency = RewardCurrency.ENTERTAINMENT_SECONDS,
            type = LedgerEntryType.ENTERTAINMENT_SPEND,
            amount = clampedSpent,
            dateLabel = reserve.dateLabel,
            createdEpochMs = nowEpochMs,
            reason = "Pass settled (${clampedSpent}s used)",
            reservationId = reservationId,
        )
        if (unused > 0 && reserve.dateLabel == dateLabel) {
            val refundKey = "ee:refund:$reservationId"
            out += LedgerEntry(
                entryId = "le-$refundKey-$nowEpochMs",
                sourceKey = refundKey,
                currency = RewardCurrency.ENTERTAINMENT_SECONDS,
                type = LedgerEntryType.ENTERTAINMENT_REFUND,
                amount = unused,
                dateLabel = reserve.dateLabel,
                createdEpochMs = nowEpochMs,
                reason = "Unused reservation refunded",
                reservationId = reservationId,
            )
        } else if (unused > 0) {
            // Spanned midnight: unused portion from previous day expires immediately.
            val expireKey = "ee:expire:$reservationId"
            out += LedgerEntry(
                entryId = "le-$expireKey-$nowEpochMs",
                sourceKey = expireKey,
                currency = RewardCurrency.ENTERTAINMENT_SECONDS,
                type = LedgerEntryType.ENTERTAINMENT_EXPIRE,
                amount = unused,
                dateLabel = reserve.dateLabel,
                createdEpochMs = nowEpochMs,
                reason = "Unused balance expired at midnight",
                reservationId = reservationId,
            )
        }
        return out
    }

    /** Expires any leftover unspent earned balance from closed prior days (when carryover is off). */
    fun expirePastDays(
        existingEntries: List<LedgerEntry>,
        todayDateLabel: String,
        nowEpochMs: Long,
        policy: EarnedEntertainmentPolicy,
    ): List<LedgerEntry> {
        if (policy.allowCarryover) return emptyList()
        val oldDates = existingEntries
            .filter { it.currency == RewardCurrency.ENTERTAINMENT_SECONDS && it.dateLabel < todayDateLabel }
            .map { it.dateLabel }
            .distinct()
        return oldDates.mapNotNull { day ->
            val bal = earnedBalanceForDay(existingEntries, day, 0, policy)
            val leftover = bal.availableSeconds
            if (leftover <= 0) return@mapNotNull null
            val expireKey = "ee:day-expire:$day"
            if (existingEntries.any { it.sourceKey == expireKey }) return@mapNotNull null
            LedgerEntry(
                entryId = "le-$expireKey-$nowEpochMs",
                sourceKey = expireKey,
                currency = RewardCurrency.ENTERTAINMENT_SECONDS,
                type = LedgerEntryType.ENTERTAINMENT_EXPIRE,
                amount = leftover,
                dateLabel = day,
                createdEpochMs = nowEpochMs,
                reason = "Unused daily balance expired",
            )
        }
    }
}
