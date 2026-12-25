package dev.momentum.daily.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class StreakAndDayPolicyTest {

    private val utc = ZoneId.of("UTC")
    private val policy = DayZonePolicy(homeZoneId = "UTC")

    private fun eventOn(
        id: String,
        date: String,
        hour: Int = 10,
        category: ActivityCategory = ActivityCategory.TASK_OUTPUT,
        activeSeconds: Int = 0,
        hasOutput: Boolean = true,
        confirmed: Boolean = true,
        accessibleRecovery: Boolean = false,
        zoneId: String = "UTC",
        occId: String = id,
    ): ActivityEvent {
        val instant = LocalDate.parse(date).atTime(hour, 0).atZone(ZoneId.of(zoneId)).toInstant()
        return ActivityEvent(
            eventId = id,
            occurrenceId = occId,
            category = category,
            isQualifying = StreakCalculator.qualifies(
                category, activeSeconds, hasOutput, confirmed, accessibleRecovery,
            ),
            completedEpochMs = instant.toEpochMilli(),
            daySequenceId = 1L,
            dateLabel = date,
            zoneId = zoneId,
            activeSeconds = activeSeconds,
            hasNonEmptyOutput = hasOutput,
            explicitConfirmation = confirmed,
            isPredefinedAccessibleRecovery = accessibleRecovery,
            title = "Event $id",
        )
    }

    @Test
    fun `minimum streak fixture - opening widget alone grants zero credits`() {
        val openingOnly = eventOn(
            "open1", "2026-12-07",
            category = ActivityCategory.NON_QUALIFYING,
            hasOutput = false, confirmed = false,
        )
        val proj = StreakCalculator.compute(
            events = listOf(openingOnly),
            now = ZonedDateTime.of(2026, 12, 7, 18, 0, 0, 0, utc).toInstant(),
            zonePolicy = policy,
        )
        assertEquals(0, proj.currentStreak)
        assertEquals(0, proj.totalActiveDays)
        assertFalse(proj.earnedToday)
    }

    @Test
    fun `minimum streak fixtures - full Mon to Sat sequence with grace and reset`() {
        val monTask = eventOn("m1", "2026-12-07", hour = 9)
        val monFocus = eventOn("m2", "2026-12-07", hour = 14, category = ActivityCategory.FOCUS_INTERVAL, activeSeconds = 300, hasOutput = false)
        val monProj = StreakCalculator.compute(
            listOf(monTask, monFocus),
            ZonedDateTime.of(2026, 12, 7, 20, 0, 0, 0, utc).toInstant(),
            policy,
        )
        assertEquals(1, monProj.totalActiveDays)
        assertEquals(1, monProj.currentStreak)
        assertEquals(1, monProj.graceBalance)

        val tueRecovery = eventOn("t1", "2026-12-08", category = ActivityCategory.RECOVERY_TIMED, activeSeconds = 120, hasOutput = false)
        val tueProj = StreakCalculator.compute(
            listOf(monTask, monFocus, tueRecovery),
            ZonedDateTime.of(2026, 12, 8, 21, 0, 0, 0, utc).toInstant(),
            policy,
        )
        assertEquals(2, tueProj.totalActiveDays)
        assertEquals(2, tueProj.currentStreak)

        // Wednesday empty, Thursday opens -> Wednesday protected, grace balance 0
        val thuOpen = StreakCalculator.compute(
            listOf(monTask, monFocus, tueRecovery),
            ZonedDateTime.of(2026, 12, 10, 8, 0, 0, 0, utc).toInstant(),
            policy,
        )
        assertEquals(2, thuOpen.totalActiveDays)
        assertEquals(2, thuOpen.currentStreak)
        assertEquals(1, thuOpen.totalProtectedDays)
        assertEquals(0, thuOpen.graceBalance)
        assertTrue(thuOpen.graceUsedYesterday)
        assertEquals(DayStatus.PROTECTED, thuOpen.days.first { it.dateLabel == "2026-12-09" }.status)
        assertEquals(DayStatus.OPEN, thuOpen.days.first { it.dateLabel == "2026-12-10" }.status)

        // Thursday completes a task -> 3 active days
        val thuTask = eventOn("th1", "2026-12-10")
        val thuDone = StreakCalculator.compute(
            listOf(monTask, monFocus, tueRecovery, thuTask),
            ZonedDateTime.of(2026, 12, 10, 18, 0, 0, 0, utc).toInstant(),
            policy,
        )
        assertEquals(3, thuDone.totalActiveDays)
        assertEquals(3, thuDone.currentStreak)
        assertEquals(3, thuDone.bestStreak)

        // Friday empty, Saturday opens -> current 0, best 3, earlier work retained
        val satOpen = StreakCalculator.compute(
            listOf(monTask, monFocus, tueRecovery, thuTask),
            ZonedDateTime.of(2026, 12, 12, 9, 0, 0, 0, utc).toInstant(),
            policy,
        )
        assertEquals(0, satOpen.currentStreak)
        assertEquals(3, satOpen.bestStreak)
        assertEquals(3, satOpen.totalActiveDays)
        assertTrue(satOpen.returningAfterGap)

        // Saturday saves first result -> current 1, best 3
        val satTask = eventOn("s1", "2026-12-12")
        val satDone = StreakCalculator.compute(
            listOf(monTask, monFocus, tueRecovery, thuTask, satTask),
            ZonedDateTime.of(2026, 12, 12, 19, 0, 0, 0, utc).toInstant(),
            policy,
        )
        assertEquals(1, satDone.currentStreak)
        assertEquals(3, satDone.bestStreak)
    }

    @Test
    fun `grace off resets run without consuming balance`() {
        val d1 = eventOn("1", "2026-12-01")
        val proj = StreakCalculator.compute(
            events = listOf(d1),
            now = ZonedDateTime.of(2026, 12, 3, 9, 0, 0, 0, utc).toInstant(),
            zonePolicy = policy,
            streakPolicy = StreakPolicy(graceEnabled = false),
        )
        assertEquals(0, proj.currentStreak)
        assertEquals(1, proj.bestStreak)
        assertEquals(0, proj.totalProtectedDays)
        assertEquals(0, proj.graceBalance)
    }

    @Test
    fun `seven earned days after grace consumed replenishes balance to 1 never above 1`() {
        val events = mutableListOf<ActivityEvent>()
        events += eventOn("d1", "2026-12-01") // grants initial grace
        // 2026-12-02 empty -> consumes grace
        // 7 earned days: Dec 3..Dec 9
        for (day in 3..9) {
            events += eventOn("d$day", "2026-12-0$day")
        }
        val after6 = StreakCalculator.compute(
            events.filter { it.dateLabel <= "2026-12-08" },
            ZonedDateTime.of(2026, 12, 8, 20, 0, 0, 0, utc).toInstant(),
            policy,
        )
        assertEquals(0, after6.graceBalance)

        val after7 = StreakCalculator.compute(
            events,
            ZonedDateTime.of(2026, 12, 9, 20, 0, 0, 0, utc).toInstant(),
            policy,
        )
        assertEquals(1, after7.graceBalance)

        // Earn 10 more days — balance never stacks above 1
        val more = events + (10..19).map { eventOn("d$it", "2026-12-$it") }
        val after17 = StreakCalculator.compute(
            more,
            ZonedDateTime.of(2026, 12, 19, 20, 0, 0, 0, utc).toInstant(),
            policy,
        )
        assertEquals(1, after17.graceBalance)
    }

    @Test
    fun `reversing one event preserves day when another qualifying event remains`() {
        val e1 = eventOn("e1", "2026-12-10")
        val e2 = eventOn("e2", "2026-12-10", category = ActivityCategory.RECOVERY_NONTIMED, accessibleRecovery = true, hasOutput = false)
        val withE1Reversed = StreakCalculator.compute(
            listOf(e1.copy(isReversed = true), e2),
            ZonedDateTime.of(2026, 12, 10, 20, 0, 0, 0, utc).toInstant(),
            policy,
        )
        assertEquals(1, withE1Reversed.currentStreak)
        assertTrue(withE1Reversed.earnedToday)
    }

    @Test
    fun `DST spring forward and fall back day durations are exact not 86400`() {
        val ny = ZoneId.of("America/New_York")
        // US Spring Forward 2026-03-08 (23 hours)
        assertEquals(23 * 3600L, DayPolicy.dayDurationSeconds(LocalDate.of(2026, 3, 8), ny))
        // US Fall Back 2026-11-01 (25 hours)
        assertEquals(25 * 3600L, DayPolicy.dayDurationSeconds(LocalDate.of(2026, 11, 1), ny))
    }

    @Test
    fun `zone change waits until current earning day closes and migration gap spares grace`() {
        val initial = DayZonePolicy("America/New_York")
        val t1 = ZonedDateTime.of(2026, 12, 10, 15, 0, 0, 0, ZoneId.of("America/New_York")).toInstant()
        val requested = initial.requestZoneChange("Asia/Tokyo", t1)
        // Still Dec 10 in NY -> stays NY
        assertEquals("America/New_York", requested.activeZoneFor(t1).first.id)
        // Next day in NY -> promotes to Tokyo
        val t2 = ZonedDateTime.of(2026, 12, 11, 1, 0, 0, 0, ZoneId.of("America/New_York")).toInstant()
        assertEquals("Asia/Tokyo", requested.activeZoneFor(t2).first.id)

        // Migration gap skips 2026-12-11 without consuming grace
        val e1 = eventOn("e1", "2026-12-10", zoneId = "America/New_York")
        val e2 = eventOn("e2", "2026-12-12", zoneId = "Asia/Tokyo")
        val proj = StreakCalculator.compute(
            listOf(e1, e2),
            ZonedDateTime.of(2026, 12, 12, 12, 0, 0, 0, ZoneId.of("Asia/Tokyo")).toInstant(),
            DayZonePolicy("Asia/Tokyo"),
            migrationGapDates = setOf("2026-12-11"),
        )
        assertEquals(2, proj.currentStreak)
        assertEquals(0, proj.totalProtectedDays)
        assertEquals(1, proj.graceBalance)
    }

    @Test
    fun `clock jump backward triggers anomaly flag without deleting history`() {
        val e1 = eventOn("e1", "2026-12-10")
        val prev = ZonedDateTime.of(2026, 12, 10, 20, 0, 0, 0, utc).toInstant()
        val jumpedBack = prev.minusSeconds(3600)
        val proj = StreakCalculator.compute(
            listOf(e1),
            jumpedBack,
            policy,
            lastObservedInstant = prev,
        )
        assertTrue(proj.clockAnomalyDetected)
        assertEquals(1, proj.totalActiveDays)
    }

    @Test
    fun `quiet hours handles overnight wrap-around`() {
        val late = ZonedDateTime.of(2026, 12, 10, 23, 15, 0, 0, utc).toInstant()
        val early = ZonedDateTime.of(2026, 12, 11, 6, 30, 0, 0, utc).toInstant()
        val midday = ZonedDateTime.of(2026, 12, 11, 12, 0, 0, 0, utc).toInstant()
        assertTrue(DayPolicy.isInQuietHours(late, "UTC", 22, 30, 7, 0))
        assertTrue(DayPolicy.isInQuietHours(early, "UTC", 22, 30, 7, 0))
        assertFalse(DayPolicy.isInQuietHours(midday, "UTC", 22, 30, 7, 0))
    }

    @Test
    fun `focus under 2 minutes never qualifies for streak`() {
        assertFalse(
            StreakCalculator.qualifies(
                category = ActivityCategory.FOCUS_INTERVAL,
                activeSeconds = 119,
                hasNonEmptyOutput = false,
                explicitConfirmation = true,
                isPredefinedAccessibleRecovery = false,
            ),
        )
        assertTrue(
            StreakCalculator.qualifies(
                category = ActivityCategory.FOCUS_INTERVAL,
                activeSeconds = 120,
                hasNonEmptyOutput = false,
                explicitConfirmation = true,
                isPredefinedAccessibleRecovery = false,
            ),
        )
    }

    @Test
    fun `date line repeated calendar label reuses existing earning day`() {
        val auckland = ZoneId.of("Pacific/Auckland")
        val (start, end) = DayPolicy.dayBounds(LocalDate.of(2026, 12, 10), auckland)
        val eDay = EarningDay(1L, "2026-12-10", "Pacific/Auckland", start.toEpochMilli(), end.toEpochMilli(), DayStatus.EARNED)
        // Later UTC instant that is still 2026-12-10 locally after crossing the Date Line to Honolulu
        val honoluluSameLabelInstant = Instant.parse("2026-12-10T22:00:00Z")
        val (assigned, _) = DayPolicy.assignDay(
            honoluluSameLabelInstant,
            DayZonePolicy("Pacific/Honolulu"),
            listOf(eDay),
        )
        assertEquals(1L, assigned.sequenceId)
    }

    @Test
    fun `blank output fails task qualification`() {
        assertFalse(
            StreakCalculator.qualifies(
                ActivityCategory.TASK_OUTPUT,
                activeSeconds = 0,
                hasNonEmptyOutput = false,
                explicitConfirmation = true,
                isPredefinedAccessibleRecovery = false,
            ),
        )
        assertNotNull(
            StreakCalculator.sevenDayStrip(
                StreakCalculator.compute(emptyList(), Instant.parse("2026-12-25T10:00:00Z"), policy),
                LocalDate.of(2026, 12, 25),
            ).lastOrNull(),
        )
        assertNull(
            StreakCalculator.compute(emptyList(), Instant.parse("2026-12-25T10:00:00Z"), policy).activeMilestoneDay,
        )
    }
}
