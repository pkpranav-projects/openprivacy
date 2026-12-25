package dev.momentum.daily.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId

@Serializable
enum class WidgetPriorityState {
    BEFORE_UNLOCK_OR_EMPTY,
    ACTIVE_SESSION,
    MILESTONE_ACHIEVED,
    EARNED_TODAY,
    RETURNING_AFTER_GAP,
    GRACE_USED_YESTERDAY,
    INCOMPLETE_MORNING,
    INCOMPLETE_AFTERNOON,
    INCOMPLETE_EVENING,
    NO_HISTORY,
}

@Serializable
enum class WidgetStyle {
    KITE_COMPACT,
    KITE_ILLUSTRATED,
    NUMERIC_MINIMAL, // Character-free alternative
}

@Serializable
enum class WidgetPrivacyMode {
    STANDARD, // Shows short task label, never distracting app names
    PRIVATE_MINIMAL, // Hides task title, shows generic "Next step"
}

@Serializable
data class WidgetSnapshot(
    val state: WidgetPriorityState,
    val streakCount: Int,
    val dayWord: String, // "day" or "days"
    val headline: String,
    val subtitle: String,
    val taskId: String?,
    val activeSessionId: String?,
    val earnedTodayBadge: Boolean,
    val renderedDateLabel: String,
    val renderedEpochMs: Long,
    val sevenDayStrip: List<Pair<String, DayStatus>>,
    val projectProgressText: String? = null,
    val privacyMode: WidgetPrivacyMode = WidgetPrivacyMode.STANDARD,
    val style: WidgetStyle = WidgetStyle.KITE_ILLUSTRATED,
    val routeAction: String = "today",
    val isQuietHours: Boolean = false,
)

object WidgetStateResolver {

    /** Resolves exact §06 state priority table from committed domain state. */
    fun resolve(
        isLockedOrSafeDataMissing: Boolean,
        activeSession: SessionRecord?,
        streak: StreakProjection,
        now: Instant,
        zoneId: String,
        nextTaskTitle: String?,
        nextTaskId: String?,
        nextTaskMinutes: Int?,
        projectProgressText: String?,
        privacyMode: WidgetPrivacyMode,
        style: WidgetStyle,
        isQuietHours: Boolean,
    ): WidgetSnapshot {
        val zone = ZoneId.of(zoneId)
        val today = now.atZone(zone).toLocalDate()
        val todayStr = today.toString()
        val dayWord = if (streak.currentStreak == 1) "day" else "days"
        val strip = StreakCalculator.sevenDayStrip(streak, today).map { it.dateLabel to it.status }

        if (isLockedOrSafeDataMissing) {
            return WidgetSnapshot(
                state = WidgetPriorityState.BEFORE_UNLOCK_OR_EMPTY,
                streakCount = 0,
                dayWord = "days",
                headline = "Open Momentum",
                subtitle = "Your next step is ready",
                taskId = null,
                activeSessionId = null,
                earnedTodayBadge = false,
                renderedDateLabel = todayStr,
                renderedEpochMs = now.toEpochMilli(),
                sevenDayStrip = emptyList(),
                privacyMode = privacyMode,
                style = style,
                routeAction = "today",
                isQuietHours = true,
            )
        }

        val safeTaskLabel = when (privacyMode) {
            WidgetPrivacyMode.PRIVATE_MINIMAL -> "Next small step"
            WidgetPrivacyMode.STANDARD -> nextTaskTitle?.take(36) ?: "Quick 2-min win"
        }

        if (activeSession != null && activeSession.phase == SessionPhase.ACTIVE) {
            return WidgetSnapshot(
                state = WidgetPriorityState.ACTIVE_SESSION,
                streakCount = streak.currentStreak,
                dayWord = dayWord,
                headline = "Session in progress",
                subtitle = if (streak.earnedToday) "Earned today · Resume" else "Tap to resume",
                taskId = nextTaskId,
                activeSessionId = activeSession.sessionId,
                earnedTodayBadge = streak.earnedToday,
                renderedDateLabel = todayStr,
                renderedEpochMs = now.toEpochMilli(),
                sevenDayStrip = strip,
                projectProgressText = if (privacyMode == WidgetPrivacyMode.PRIVATE_MINIMAL) null else projectProgressText,
                privacyMode = privacyMode,
                style = style,
                routeAction = "focus",
                isQuietHours = isQuietHours,
            )
        }

        val milestone = streak.activeMilestoneDay
        if (milestone != null) {
            return WidgetSnapshot(
                state = WidgetPriorityState.MILESTONE_ACHIEVED,
                streakCount = streak.currentStreak,
                dayWord = dayWord,
                headline = "$milestone days together",
                subtitle = "View your milestone",
                taskId = nextTaskId,
                activeSessionId = null,
                earnedTodayBadge = true,
                renderedDateLabel = todayStr,
                renderedEpochMs = now.toEpochMilli(),
                sevenDayStrip = strip,
                projectProgressText = if (privacyMode == WidgetPrivacyMode.PRIVATE_MINIMAL) null else projectProgressText,
                privacyMode = privacyMode,
                style = style,
                routeAction = "milestone",
                isQuietHours = isQuietHours,
            )
        }

        if (streak.earnedToday) {
            return WidgetSnapshot(
                state = WidgetPriorityState.EARNED_TODAY,
                streakCount = streak.currentStreak,
                dayWord = dayWord,
                headline = "Done today",
                subtitle = "See saved result",
                taskId = nextTaskId,
                activeSessionId = null,
                earnedTodayBadge = true,
                renderedDateLabel = todayStr,
                renderedEpochMs = now.toEpochMilli(),
                sevenDayStrip = strip,
                projectProgressText = if (privacyMode == WidgetPrivacyMode.PRIVATE_MINIMAL) null else projectProgressText,
                privacyMode = privacyMode,
                style = style,
                routeAction = "today_win",
                isQuietHours = isQuietHours,
            )
        }

        if (streak.returningAfterGap) {
            return WidgetSnapshot(
                state = WidgetPriorityState.RETURNING_AFTER_GAP,
                streakCount = streak.currentStreak,
                dayWord = dayWord,
                headline = "Ready when you are",
                subtitle = safeTaskLabel,
                taskId = nextTaskId,
                activeSessionId = null,
                earnedTodayBadge = false,
                renderedDateLabel = todayStr,
                renderedEpochMs = now.toEpochMilli(),
                sevenDayStrip = strip,
                projectProgressText = if (privacyMode == WidgetPrivacyMode.PRIVATE_MINIMAL) null else projectProgressText,
                privacyMode = privacyMode,
                style = style,
                routeAction = "next_action",
                isQuietHours = isQuietHours,
            )
        }

        if (streak.graceUsedYesterday) {
            return WidgetSnapshot(
                state = WidgetPriorityState.GRACE_USED_YESTERDAY,
                streakCount = streak.currentStreak,
                dayWord = dayWord,
                headline = "Your streak is safe",
                subtitle = safeTaskLabel,
                taskId = nextTaskId,
                activeSessionId = null,
                earnedTodayBadge = false,
                renderedDateLabel = todayStr,
                renderedEpochMs = now.toEpochMilli(),
                sevenDayStrip = strip,
                projectProgressText = if (privacyMode == WidgetPrivacyMode.PRIVATE_MINIMAL) null else projectProgressText,
                privacyMode = privacyMode,
                style = style,
                routeAction = "grace_info",
                isQuietHours = isQuietHours,
            )
        }

        if (streak.totalActiveDays == 0) {
            return WidgetSnapshot(
                state = WidgetPriorityState.NO_HISTORY,
                streakCount = 0,
                dayWord = "days",
                headline = "Start day one",
                subtitle = safeTaskLabel,
                taskId = nextTaskId,
                activeSessionId = null,
                earnedTodayBadge = false,
                renderedDateLabel = todayStr,
                renderedEpochMs = now.toEpochMilli(),
                sevenDayStrip = strip,
                projectProgressText = if (privacyMode == WidgetPrivacyMode.PRIVATE_MINIMAL) null else projectProgressText,
                privacyMode = privacyMode,
                style = style,
                routeAction = "next_action",
                isQuietHours = isQuietHours,
            )
        }

        val dayPart = DayPolicy.dayPartFor(now, zoneId)
        val (pState, headline, sub, route) = when (dayPart) {
            DayPart.MORNING -> Quad(WidgetPriorityState.INCOMPLETE_MORNING, "One small step", safeTaskLabel, "next_action")
            DayPart.AFTERNOON -> Quad(
                WidgetPriorityState.INCOMPLETE_AFTERNOON,
                if (nextTaskMinutes == 2) "2 min to start" else "Next small step",
                safeTaskLabel,
                "next_action",
            )
            DayPart.EVENING, DayPart.NIGHT -> Quad(
                WidgetPriorityState.INCOMPLETE_EVENING,
                "A quiet break counts too",
                safeTaskLabel,
                "break_choice",
            )
        }

        return WidgetSnapshot(
            state = pState,
            streakCount = streak.currentStreak,
            dayWord = dayWord,
            headline = headline,
            subtitle = sub,
            taskId = nextTaskId,
            activeSessionId = null,
            earnedTodayBadge = false,
            renderedDateLabel = todayStr,
            renderedEpochMs = now.toEpochMilli(),
            sevenDayStrip = strip,
            projectProgressText = if (privacyMode == WidgetPrivacyMode.PRIVATE_MINIMAL) null else projectProgressText,
            privacyMode = privacyMode,
            style = style,
            routeAction = route,
            isQuietHours = isQuietHours,
        )
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}

/**
 * Validates external deep-link / widget intents (§06, A35).
 * Only permits safe navigation route tokens — NEVER accepts commands that mint credits, XP, or passes.
 */
object IntentValidator {
    private val allowedRoutes = setOf(
        "today",
        "today_win",
        "next_action",
        "focus",
        "break_choice",
        "milestone",
        "grace_info",
        "projects",
        "progress",
        "settings",
    )

    private val rejectedActions = setOf(
        "mint",
        "award",
        "credit",
        "grant_pass",
        "complete_task",
        "bypass",
        "override",
    )

    fun sanitizeRoute(rawRoute: String?): String {
        val cleaned = rawRoute?.trim()?.lowercase() ?: return "today"
        if (cleaned in rejectedActions) return "today"
        return if (cleaned in allowedRoutes) cleaned else "today"
    }

    fun isUnauthorizedMutationAttempt(rawRoute: String?): Boolean {
        val cleaned = rawRoute?.trim()?.lowercase() ?: return false
        return cleaned in rejectedActions || cleaned.startsWith("mint") || cleaned.startsWith("award")
    }
}

/** RFC 4180 CSV serializer with spreadsheet formula injection neutralization (§15, A31). */
object CsvEscaper {
    private val dangerousPrefixes = charArrayOf('=', '+', '-', '@', '\t', '\r', '\n')

    fun escapeCell(raw: String): String {
        val neutralized = if (raw.isNotEmpty() && raw[0] in dangerousPrefixes) {
            "'$raw"
        } else {
            raw
        }
        val escapedQuotes = neutralized.replace("\"", "\"\"")
        return if (escapedQuotes.contains(',') || escapedQuotes.contains('"') ||
            escapedQuotes.contains('\n') || escapedQuotes.contains('\r')
        ) {
            "\"$escapedQuotes\""
        } else {
            escapedQuotes
        }
    }

    fun row(cells: List<String>): String = cells.joinToString(",") { escapeCell(it) }
}

@Serializable
data class ExportPayload(
    val schemaVersion: Int = 1,
    val exportedEpochMs: Long,
    val appVersion: String,
    val homeZoneId: String,
    val streakSummary: StreakProjection,
    val projects: List<Project>,
    val activityEvents: List<ActivityEvent>,
    val ledgerEntries: List<LedgerEntry>,
    val rewards: List<RealWorldReward>,
    val pilotIncluded: Boolean = false,
    val pilotSummaryNote: String? = null,
)

object ExportSerializer {
    private val prettyJson = Json { prettyPrint = true; encodeDefaults = true }

    fun toJson(payload: ExportPayload): String = prettyJson.encodeToString(payload)

    fun toCsvSummaries(payload: ExportPayload): String {
        val sb = StringBuilder()
        sb.appendLine(CsvEscaper.row(listOf("date", "category", "qualifying", "active_seconds", "title", "output_summary")))
        payload.activityEvents.filter { !it.isReversed }.forEach { e ->
            sb.appendLine(
                CsvEscaper.row(
                    listOf(
                        e.dateLabel,
                        e.category.name,
                        e.isQualifying.toString(),
                        e.activeSeconds.toString(),
                        e.title,
                        e.summary,
                    ),
                ),
            )
        }
        return sb.toString()
    }
}

@Serializable
data class ObservedSessionMetric(
    val sessionId: String,
    val groupId: String,
    val originalPlannedSeconds: Int,
    val observedSelectedSeconds: Int,
    val extensionUsed: Boolean,
    val endingKnown: Boolean,
    val returnedWithinFiveMinutes: Boolean? = null, // null = insufficient observation window
    val hadExplicitReentryReason: Boolean = false,
)

@Serializable
data class WeeklyInsightsReport(
    val eligibleObservedCount: Int,
    val withinPlanCount: Int,
    val extensionCount: Int,
    val unknownEndingCount: Int,
    val medianOverrunSeconds: Int?,
    val overrunSampleCount: Int,
    val rapidReturnCount: Int,
    val rapidReturnDenominator: Int,
    val helpfulFeedbackCount: Int,
    val totalFeedbackResponses: Int,
    val missingFeedbackCount: Int,
    val overrideCount: Int,
    val lighterModeEligible: Boolean,
    val coverageNote: String,
)

object InsightsMetricsCalculator {
    const val INTENTION_TOLERANCE_SECONDS = 15

    fun compute(
        sessions: List<ObservedSessionMetric>,
        feedback: List<AlternativeFeedback>,
        overrideCount: Int,
        hasUsageCoverage: Boolean,
    ): WeeklyInsightsReport {
        if (!hasUsageCoverage && sessions.isEmpty()) {
            return WeeklyInsightsReport(
                eligibleObservedCount = 0,
                withinPlanCount = 0,
                extensionCount = 0,
                unknownEndingCount = 0,
                medianOverrunSeconds = null,
                overrunSampleCount = 0,
                rapidReturnCount = 0,
                rapidReturnDenominator = 0,
                helpfulFeedbackCount = feedback.count { it.rating == FeedbackRating.YES },
                totalFeedbackResponses = feedback.count { it.rating != FeedbackRating.SKIP },
                missingFeedbackCount = feedback.count { it.rating == FeedbackRating.SKIP },
                overrideCount = overrideCount,
                lighterModeEligible = false,
                coverageNote = "Usage access is off or no baseline exists yet. No savings are invented or assumed.",
            )
        }

        val known = sessions.filter { it.endingKnown }
        val unknown = sessions.size - known.size
        val withinPlan = known.count {
            !it.extensionUsed && it.observedSelectedSeconds <= it.originalPlannedSeconds + INTENTION_TOLERANCE_SECONDS
        }
        val extensions = known.count { it.extensionUsed }
        val overruns = known.map { (it.observedSelectedSeconds - it.originalPlannedSeconds).coerceAtLeast(0) }.sorted()
        val medianOverrun = if (overruns.isEmpty()) {
            null
        } else {
            val mid = overruns.size / 2
            if (overruns.size % 2 == 1) overruns[mid] else (overruns[mid - 1] + overruns[mid]) / 2
        }

        val returnWindowEligible = known.filter { it.returnedWithinFiveMinutes != null && !it.hadExplicitReentryReason }
        val rapidReturns = returnWindowEligible.count { it.returnedWithinFiveMinutes == true }
        val responses = feedback.filter { it.rating != FeedbackRating.SKIP }
        val helpful = responses.count { it.rating == FeedbackRating.YES }
        val lighterEligible = known.size >= 10 && withinPlan.toDouble() / known.size >= 0.8 && overrideCount == 0

        return WeeklyInsightsReport(
            eligibleObservedCount = known.size,
            withinPlanCount = withinPlan,
            extensionCount = extensions,
            unknownEndingCount = unknown,
            medianOverrunSeconds = medianOverrun,
            overrunSampleCount = overruns.size,
            rapidReturnCount = rapidReturns,
            rapidReturnDenominator = returnWindowEligible.size,
            helpfulFeedbackCount = helpful,
            totalFeedbackResponses = responses.size,
            missingFeedbackCount = feedback.count { it.rating == FeedbackRating.SKIP },
            overrideCount = overrideCount,
            lighterModeEligible = lighterEligible,
            coverageNote = if (hasUsageCoverage) {
                "App-level observations are estimates. Unknown endings ($unknown) are reported separately."
            } else {
                "Reflects voluntary manual timers only. Usage insights are off."
            },
        )
    }
}

object PilotSummaryBuilder {
    fun weekLabel(weekNumber: Int): String = when (weekNumber) {
        1 -> "Week 1 · Baseline observation"
        2 -> "Week 2 · Shared timers"
        3 -> "Week 3 · Replacement choices"
        4 -> "Week 4 · Streak & rewards"
        else -> "Pilot complete"
    }

    fun buildExportNote(
        weekNumber: Int,
        activeDays: Int,
        outputsCount: Int,
        report: WeeklyInsightsReport,
    ): String = buildString {
        appendLine("Momentum Exploratory Pilot Summary (${weekLabel(weekNumber)})")
        appendLine("Active days: $activeDays | Tangible outputs: $outputsCount")
        appendLine("Intention success: ${report.withinPlanCount}/${report.eligibleObservedCount} known sessions")
        appendLine("Extensions: ${report.extensionCount} | Overrides: ${report.overrideCount}")
        appendLine("Caveat: Observational sequential design cannot prove causality due to time effects, novelty, and self-selection.")
    }
}
