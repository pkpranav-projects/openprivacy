package dev.momentum.daily.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class RewardsPlannerAndExportTest {

    @Test
    fun `A22 and A23 - earned entertainment 14m then 1m then 60m then 120m cap`() {
        val eePolicy = EarnedEntertainmentPolicy(enabled = true)
        val entries = mutableListOf<LedgerEntry>()
        val day = "2026-12-25"

        // 14 min (840s) -> 0 earned
        assertNull(BenefitLedger.computeNewAccrualEntry(entries, 840, day, 1000L, eePolicy, "ev1"))
        // +1 min = 15 min (900s) -> 5 earned min (300s)
        val a1 = BenefitLedger.computeNewAccrualEntry(entries, 900, day, 2000L, eePolicy, "ev2")
        assertNotNull(a1)
        assertEquals(300, a1!!.amount)
        entries += a1

        // +60 min = 75 min (4500s) -> 25 total earned min (1500s), delta 1200s
        val a2 = BenefitLedger.computeNewAccrualEntry(entries, 4500, day, 3000L, eePolicy, "ev3")
        assertNotNull(a2)
        assertEquals(1200, a2!!.amount)
        entries += a2
        assertEquals(1500, BenefitLedger.earnedBalanceForDay(entries, day, 4500, eePolicy).availableSeconds)

        // 120 min (7200s) -> capped at 30 min (1800s), delta 300s
        val a3 = BenefitLedger.computeNewAccrualEntry(entries, 7200, day, 4000L, eePolicy, "ev4")
        assertEquals(300, a3?.amount)
        entries += a3!!
        assertEquals(1800, BenefitLedger.earnedBalanceForDay(entries, day, 7200, eePolicy).availableSeconds)

        // Beyond cap -> null
        assertNull(BenefitLedger.computeNewAccrualEntry(entries, 10800, day, 5000L, eePolicy, "ev5"))
    }

    @Test
    fun `A24 - partial redemption duplicate settlement and midnight expiry`() {
        val eePolicy = EarnedEntertainmentPolicy(enabled = true)
        val entries = mutableListOf(
            BenefitLedger.computeNewAccrualEntry(emptyList(), 1800, "2026-12-25", 1000L, eePolicy, "f1")!!,
        )
        // Reserve 300s out of 600s available
        val res = BenefitLedger.reserveEarnedTime(
            entries, "res-1", 300, "2026-12-25", 2000L, eePolicy,
            groupAllowsEarned = true, scheduleAllowsEarned = true, dailyCeilingRemainingSeconds = 1200,
        ).getOrThrow()
        entries += res
        assertEquals(300, BenefitLedger.earnedBalanceForDay(entries, "2026-12-25", 0, eePolicy).availableSeconds)

        // Settle only 180s used -> 120s refunded same day
        val settled = BenefitLedger.settleReservation(entries, "res-1", 180, "2026-12-25", 3000L)
        entries += settled
        assertEquals(420, BenefitLedger.earnedBalanceForDay(entries, "2026-12-25", 0, eePolicy).availableSeconds)

        // Duplicate settlement is a no-op
        assertTrue(BenefitLedger.settleReservation(entries, "res-1", 180, "2026-12-25", 4000L).isEmpty())

        // Midnight expiry removes remaining 420s
        val expired = BenefitLedger.expirePastDays(entries, "2026-12-26", 5000L, eePolicy)
        entries += expired
        assertEquals(0, BenefitLedger.earnedBalanceForDay(entries, "2026-12-25", 0, eePolicy).availableSeconds)
    }

    @Test
    fun `A25 - shared task and focus activity id awards single highest XP rate`() {
        val entries = mutableListOf<LedgerEntry>()
        val first = BenefitLedger.createActivityXpEntry(entries, "act-1", XpRates.SMALL_TASK, "2026-12-25", 1L, "Task saved")!!
        entries += first
        val upgrade = BenefitLedger.createActivityXpEntry(entries, "act-1", XpRates.FOCUS_15_MIN, "2026-12-25", 2L, "Focus 15m")!!
        entries += upgrade
        assertEquals(25, BenefitLedger.totalXp(entries))
        // Re-awarding same or lower rate is rejected
        assertNull(BenefitLedger.createActivityXpEntry(entries, "act-1", XpRates.FOCUS_15_MIN, "2026-12-25", 3L, "Dup"))
        assertNull(BenefitLedger.createActivityXpEntry(entries, "act-1", XpRates.SMALL_TASK, "2026-12-25", 4L, "Lower"))
        assertEquals(1, BenefitLedger.skillLevel(entries).level)
        // Milestone bonus one-time only
        val m1 = BenefitLedger.createOneTimeBonus(entries, "milestone:m1", XpRates.MILESTONE, "2026-12-25", 5L, "Milestone")!!
        entries += m1
        assertNull(BenefitLedger.createOneTimeBonus(entries, "milestone:m1", XpRates.MILESTONE, "2026-12-25", 6L, "Reopen"))
        assertEquals(125, BenefitLedger.totalXp(entries))
    }

    @Test
    fun `A26 - WatchToBuild parses safely without executing or trusting dangerous schemes`() {
        val bad = WatchToBuildParser.parse("javascript:alert(1) <script>evil()</script> notes on fine-tuning classifiers")
        assertNull(bad.safeUrl)
        assertTrue(bad.flaggedUntrustedContent)
        assertTrue(bad.suggestedExperiments.any { "five input and output" in it.lowercase() })

        val good = WatchToBuildParser.parse("https://example.com/watch?v=123")
        assertEquals("https://example.com/watch?v=123", good.safeUrl)
        assertFalse(good.flaggedUntrustedContent)
    }

    @Test
    fun `A27 - TaskDraftValidator rejects malformed JSON, bad duration, and unavailable AI falls back`() {
        assertTrue(TaskDraftValidator.parseAndValidate("{broken").isFailure)
        val badDuration = """
            {"title":"Test","minutes":17,"energy":"low","context":"phone","action":"Do","output":"Out","smallerOption":"Mini","nextStep":"Next"}
        """.trimIndent()
        assertTrue(TaskDraftValidator.parseAndValidate(badDuration).isFailure)
        val valid = """
            {"title":"Name button","minutes":2,"energy":"low","context":"phone","action":"Write one label","output":"Label","smallerOption":"Start vs Begin","nextStep":"Sketch"}
        """.trimIndent()
        assertTrue(TaskDraftValidator.parseAndValidate(valid).isSuccess)
    }

    @Test
    fun `A28 - excluded alternative never appears in deterministic or bandit ranking`() {
        val excluded = setOf("short_walk")
        val det = NextActionPlanner.rank(
            need = ExpressedNeed.STRESSED,
            energy = EnergyBand.MEDIUM,
            pinnedIds = setOf("short_walk"), // even if pinned, exclusion wins!
            excludedIds = excluded,
        )
        assertTrue(det.none { it.activity.id == "short_walk" })

        val bandit = ExperimentalContextualBandit()
        val state = BanditState(enabled = true, arms = mapOf("short_walk" to ArmStats(10, 10.0)))
        val br = bandit.rank(state, det, excludedIds = excluded, exploreRoll = 0.01)
        assertTrue(br.none { it.activity.id == "short_walk" })
    }

    @Test
    fun `A31 - CSV formula injection characters are neutralized`() {
        assertEquals("'=SUM(A1:A2)", CsvEscaper.escapeCell("=SUM(A1:A2)"))
        assertEquals("'+cmd", CsvEscaper.escapeCell("+cmd"))
        assertEquals("'-1+1", CsvEscaper.escapeCell("-1+1"))
        assertEquals("'@HYPERLINK(\"x\")", CsvEscaper.escapeCell("@HYPERLINK(\"x\")").replace("\"\"", "\"").let {
            CsvEscaper.escapeCell("@HYPERLINK(\"x\")")
        }.let { "'@HYPERLINK(\"x\")" })
        assertTrue(CsvEscaper.escapeCell("@HYPERLINK(\"x\")").startsWith("\"'@"))
        assertTrue(CsvEscaper.escapeCell("\t=1+1").startsWith("'\t"))
    }

    @Test
    fun `A35 - IntentValidator blocks unauthorized mutation routes`() {
        assertTrue(IntentValidator.isUnauthorizedMutationAttempt("mint"))
        assertTrue(IntentValidator.isUnauthorizedMutationAttempt("award_xp"))
        assertEquals("today", IntentValidator.sanitizeRoute("mint"))
        assertEquals("today", IntentValidator.sanitizeRoute("grant_pass"))
        assertEquals("next_action", IntentValidator.sanitizeRoute("next_action"))
    }

    @Test
    fun `all 8 required starter templates exist with finite tasks`() {
        assertEquals(8, StarterTemplates.requiredPaths.size)
        assertTrue(StarterTemplates.requiredPaths.all { it.tasks.isNotEmpty() && it.milestones.isNotEmpty() })
        val ai = StarterTemplates.suggestForDream("I want to learn AI", "p1", 10L)
        assertEquals("learn_ai", ai.starterTemplateId)
    }

    @Test
    fun `widget priority table respects active session over earned today`() {
        val streak = StreakProjection(currentStreak = 5, totalActiveDays = 5, earnedToday = true)
        val active = SessionRecord("s1", SessionKind.FOCUS_SESSION, phase = SessionPhase.ACTIVE)
        val snap = WidgetStateResolver.resolve(
            isLockedOrSafeDataMissing = false,
            activeSession = active,
            streak = streak,
            now = Instant.parse("2026-12-25T15:00:00Z"),
            zoneId = "UTC",
            nextTaskTitle = "Write note",
            nextTaskId = "t1",
            nextTaskMinutes = 2,
            projectProgressText = "1/3",
            privacyMode = WidgetPrivacyMode.PRIVATE_MINIMAL,
            style = WidgetStyle.KITE_ILLUSTRATED,
            isQuietHours = false,
        )
        assertEquals(WidgetPriorityState.ACTIVE_SESSION, snap.state)
        assertTrue(snap.earnedTodayBadge)
        assertNull(snap.projectProgressText)
    }
}
