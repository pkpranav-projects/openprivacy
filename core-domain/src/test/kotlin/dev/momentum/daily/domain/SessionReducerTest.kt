package dev.momentum.daily.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.random.Random

class SessionReducerTest {

    private val utc = ZoneId.of("UTC")
    private val baseWall = ZonedDateTime.of(2026, 12, 25, 20, 0, 0, 0, utc).toInstant().toEpochMilli()
    private val group = AppGroupRule(
        id = "entertainment",
        label = "Entertainment",
        packageNames = setOf("com.instagram.android", "com.google.android.youtube"),
        defaultBreakSeconds = 300,
        resumeGapSeconds = 90,
        extensionSeconds = 120,
        maxExtensionsPerBreak = 1,
        launchPromptMode = LaunchPromptMode.OFF,
    )
    private val groups = mapOf(group.id to group)

    @Test
    fun `trace 1 - instagram 3 min plus youtube 2 min ends one 5 min break`() {
        var state = SessionState()
        val r1 = SessionReducer.handle(
            SessionEvent.EnterSelected("e1", baseWall, 0L, "b1", "com.instagram.android", group.id),
            state, groups, utc,
        )
        state = r1.state
        val r2 = SessionReducer.handle(
            SessionEvent.EnterSelected("e2", baseWall + 180_000L, 180_000L, "b1", "com.google.android.youtube", group.id),
            state, groups, utc,
        )
        state = r2.state
        assertEquals(180, state.activeSession?.measuredByPackage?.get("com.instagram.android"))
        assertEquals(120, state.activeSession?.remainingSeconds)

        val r3 = SessionReducer.handle(
            SessionEvent.DeadlineReached(
                "e3", baseWall + 300_000L, 300_000L, "b1",
                expectedSessionId = state.activeSession!!.sessionId,
                expectedRevision = state.activeSession.revision,
            ),
            state, groups, utc,
        )
        state = r3.state
        assertEquals(300, state.activeSession?.measuredActiveSeconds)
        assertEquals(180, state.activeSession?.measuredByPackage?.get("com.instagram.android"))
        assertEquals(120, state.activeSession?.measuredByPackage?.get("com.google.android.youtube"))
        assertEquals(SessionPhase.AT_LIMIT, state.activeSession?.phase)
        assertEquals(1, r3.effects.count { it is SessionEffect.ShowLimitScreen })
    }

    @Test
    fun `trace 2 - temporary Maps visit contributes zero seconds`() {
        var state = SessionState()
        state = SessionReducer.handle(
            SessionEvent.EnterSelected("e1", baseWall, 0L, "b1", "com.instagram.android", group.id),
            state, groups, utc,
        ).state
        // 2 min later leave for Maps (excluded)
        state = SessionReducer.handle(
            SessionEvent.EnterExcluded("e2", baseWall + 120_000L, 120_000L, "b1", "maps_excluded"),
            state, groups, utc,
        ).state
        assertEquals(120, state.activeSession?.measuredActiveSeconds)
        assertEquals(SessionPhase.SUSPENDED, state.activeSession?.phase)
        // Return 60s later (within 90s gap) -> resumes same break
        val r3 = SessionReducer.handle(
            SessionEvent.EnterSelected("e3", baseWall + 180_000L, 180_000L, "b1", "com.instagram.android", group.id),
            state, groups, utc,
        )
        state = r3.state
        assertEquals(SessionPhase.ACTIVE, state.activeSession?.phase)
        assertEquals(180, state.activeSession?.remainingSeconds)
        // 3 more min -> 300s total selected time
        val r4 = SessionReducer.handle(
            SessionEvent.EnterSelected("e4", baseWall + 360_000L, 360_000L, "b1", "com.instagram.android", group.id),
            state, groups, utc,
        )
        assertEquals(300, r4.state.activeSession?.measuredActiveSeconds)
        assertEquals(SessionPhase.AT_LIMIT, r4.state.activeSession?.phase)
        assertEquals(1, r4.effects.count { it is SessionEffect.ShowLimitScreen })
    }

    @Test
    fun `trace 3 - screen lock for 45 seconds pauses break and removes overlay`() {
        var state = SessionState()
        state = SessionReducer.handle(
            SessionEvent.EnterSelected("e1", baseWall, 0L, "b1", "com.instagram.android", group.id),
            state, groups, utc,
        ).state
        val lock = SessionReducer.handle(
            SessionEvent.ScreenOff("e2", baseWall + 120_000L, 120_000L, "b1"),
            state, groups, utc,
        )
        state = lock.state
        assertTrue(lock.effects.any { it is SessionEffect.RemoveIntervention })
        assertEquals(120, state.activeSession?.measuredActiveSeconds)
        state = SessionReducer.handle(
            SessionEvent.Unlock("e3", baseWall + 165_000L, 165_000L, "b1"),
            state, groups, utc,
        ).state
        state = SessionReducer.handle(
            SessionEvent.EnterSelected("e4", baseWall + 165_000L, 165_000L, "b1", "com.instagram.android", group.id),
            state, groups, utc,
        ).state
        assertEquals(180, state.activeSession?.remainingSeconds)
    }

    @Test
    fun `trace 4 - call screen at 299s rejects stale deadline callback`() {
        var state = SessionState()
        state = SessionReducer.handle(
            SessionEvent.EnterSelected("e1", baseWall, 0L, "b1", "com.instagram.android", group.id),
            state, groups, utc,
        ).state
        val staleRev = state.activeSession!!.revision
        val sid = state.activeSession!!.sessionId
        val callRes = SessionReducer.handle(
            SessionEvent.EnterExcluded("e2", baseWall + 299_000L, 299_000L, "b1", "incoming_call"),
            state, groups, utc,
        )
        state = callRes.state
        assertTrue(callRes.effects.any { it is SessionEffect.RemoveIntervention })
        assertEquals(1, state.activeSession?.remainingSeconds)

        // Old deadline fires 1 second later -> must be rejected, never cover the call
        val late = SessionReducer.handle(
            SessionEvent.DeadlineReached("e3", baseWall + 300_000L, 300_000L, "b1", sid, staleRev),
            state, groups, utc,
        )
        assertTrue(late.rejectedDuplicateOrStale)
        assertTrue(late.effects.isEmpty())
        assertEquals(1, late.state.activeSession?.remainingSeconds)
    }

    @Test
    fun `trace 5 - duplicated 2 min extension allows exactly 120 extra seconds`() {
        var state = SessionState()
        state = SessionReducer.handle(
            SessionEvent.EnterSelected("e1", baseWall, 0L, "b1", "com.instagram.android", group.id),
            state, groups, utc,
        ).state
        val sid = state.activeSession!!.sessionId
        val oldRev = state.activeSession!!.revision
        state = SessionReducer.handle(
            SessionEvent.DeadlineReached("e2", baseWall + 300_000L, 300_000L, "b1", sid, oldRev),
            state, groups, utc,
        ).state

        val ext1 = SessionReducer.handle(
            SessionEvent.Extend("ext1", baseWall + 301_000L, 301_000L, "b1", sid, 120),
            state, groups, utc,
        )
        state = ext1.state
        assertEquals(420, state.activeSession?.plannedSeconds)
        assertEquals(1, state.activeSession?.extensionUsedCount)

        // Second identical or new extension rejected by maxExtensionsPerBreak = 1
        val extDup = SessionReducer.handle(
            SessionEvent.Extend("ext2", baseWall + 301_500L, 301_500L, "b1", sid, 120),
            state, groups, utc,
        )
        assertTrue(extDup.rejectedDuplicateOrStale)
        assertEquals(420, extDup.state.activeSession?.plannedSeconds)

        // Stale original deadline ignored
        val stale = SessionReducer.handle(
            SessionEvent.DeadlineReached("oldDl", baseWall + 302_000L, 302_000L, "b1", sid, oldRev),
            state, groups, utc,
        )
        assertTrue(stale.rejectedDuplicateOrStale)
    }

    @Test
    fun `trace 6 - permission loss removes intervention and records coverage gap`() {
        var state = SessionState()
        state = SessionReducer.handle(
            SessionEvent.EnterSelected("e1", baseWall, 0L, "b1", "com.instagram.android", group.id),
            state, groups, utc,
        ).state
        val lost = SessionReducer.handle(
            SessionEvent.PermissionLost("e2", baseWall + 60_000L, 60_000L, "b1", "revoked"),
            state, groups, utc, hasActiveInterventionPermission = false,
        )
        assertTrue(lost.effects.any { it is SessionEffect.RemoveIntervention })
        assertTrue(lost.effects.any { it is SessionEffect.DowngradeCoverage })
        assertFalse(lost.state.permissionsActive)
        assertTrue(lost.state.activeSession?.coverageGapRecorded == true)
    }

    @Test
    fun `split screen ambiguous target fails open without charging`() {
        var state = SessionState()
        val res = SessionReducer.handle(
            SessionEvent.EnterSelected(
                "e1", baseWall, 0L, "b1", "com.instagram.android", group.id,
                isAmbiguousMultiWindow = true,
            ),
            state, groups, utc,
        )
        assertTrue(res.effects.any { it is SessionEffect.RemoveIntervention })
        assertEquals(null, res.state.activeSession)
    }

    @Test
    fun `reboot does not count unobserved hours across changed boot id`() {
        var state = SessionState()
        state = SessionReducer.handle(
            SessionEvent.EnterSelected("e1", baseWall, 10_000L, "boot-A", "com.instagram.android", group.id),
            state, groups, utc,
        ).state
        val reb = SessionReducer.handle(
            SessionEvent.Reboot("e2", baseWall + 3_600_000L, 500L, "boot-B"),
            state, groups, utc,
        )
        assertEquals(0, reb.state.activeSession?.measuredActiveSeconds)
        assertTrue(reb.state.activeSession?.coverageGapRecorded == true)
        assertEquals(SessionPhase.SUSPENDED, reb.state.activeSession?.phase)
    }

    @Test
    fun `overnight schedule spanning midnight evaluates correctly`() {
        val sched = ScheduleWindow("s1", "Wind down", 22, 0, 7, 0, daysOfWeekIso = setOf(5)) // Friday night -> Sat morning
        val friLate = ZonedDateTime.of(2026, 12, 25, 23, 0, 0, 0, utc).toInstant() // Friday
        val satEarly = ZonedDateTime.of(2026, 12, 26, 6, 30, 0, 0, utc).toInstant() // Saturday
        val satNoon = ZonedDateTime.of(2026, 12, 26, 12, 0, 0, 0, utc).toInstant()
        assertTrue(sched.isActiveAt(friLate, utc))
        assertTrue(sched.isActiveAt(satEarly, utc))
        assertFalse(sched.isActiveAt(satNoon, utc))
    }

    @Test
    fun `double tap begin focus never runs two timers`() {
        val r1 = SessionReducer.handle(
            SessionEvent.BeginFocus("f1", baseWall, 0L, "b1", "focus-1", 900),
            SessionState(), groups, utc,
        )
        val r2 = SessionReducer.handle(
            SessionEvent.BeginFocus("f2", baseWall + 200L, 200L, "b1", "focus-2", 900),
            r1.state, groups, utc,
        )
        assertTrue(r2.rejectedDuplicateOrStale)
        assertEquals("focus-1", r2.state.activeSession?.sessionId)
    }

    @Test
    fun `property check - generated event sequences preserve invariants`() {
        val rng = Random(42)
        var state = SessionState()
        var wall = baseWall
        var mono = 0L
        var lastEvent: SessionEvent? = null

        repeat(250) { i ->
            wall += rng.nextLong(1_000L, 45_000L)
            mono += rng.nextLong(1_000L, 45_000L)
            val ev: SessionEvent = when (rng.nextInt(8)) {
                0 -> SessionEvent.EnterSelected("ev-$i", wall, mono, "b1", "com.instagram.android", group.id)
                1 -> SessionEvent.EnterSelected("ev-$i", wall, mono, "b1", "com.google.android.youtube", group.id)
                2 -> SessionEvent.LeaveSelected("ev-$i", wall, mono, "b1")
                3 -> SessionEvent.ScreenOff("ev-$i", wall, mono, "b1")
                4 -> SessionEvent.Unlock("ev-$i", wall, mono, "b1")
                5 -> SessionEvent.EnterExcluded("ev-$i", wall, mono, "b1", "system")
                6 -> SessionEvent.Stop("ev-$i", wall, mono, "b1")
                else -> lastEvent ?: SessionEvent.Unlock("ev-$i", wall, mono, "b1")
            }
            val result = SessionReducer.handle(ev, state, groups, utc)
            if (ev === lastEvent) {
                assertTrue("Replay must be rejected", result.rejectedDuplicateOrStale)
            }
            state = result.state
            lastEvent = ev
            val s = state.activeSession
            if (s != null) {
                assertTrue("measuredActiveSeconds >= 0", s.measuredActiveSeconds >= 0)
                assertTrue("remainingSeconds >= 0", s.remainingSeconds >= 0)
                assertTrue("overrunSeconds >= 0", s.overrunSeconds >= 0)
                assertTrue("max 1 extension", s.extensionUsedCount <= 1)
            }
        }
    }
}
