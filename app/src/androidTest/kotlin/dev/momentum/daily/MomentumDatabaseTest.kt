package dev.momentum.daily

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.momentum.daily.core.data.MomentumDatabase
import dev.momentum.daily.core.data.MomentumRepository
import dev.momentum.daily.domain.ActivityCategory
import dev.momentum.daily.domain.MomentumClock
import dev.momentum.daily.domain.StarterTemplates
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class MomentumDatabaseTest {

    private lateinit var db: MomentumDatabase
    private lateinit var repo: MomentumRepository
    private val fixedClock = MomentumClock { Instant.parse("2026-12-25T10:00:00Z") }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MomentumDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = MomentumRepository(db, fixedClock, defaultZoneId = "UTC")
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun roundTripAndIdempotentDoubleSave() = runBlocking {
        val proj = StarterTemplates.instantiate(StarterTemplates.requiredPaths.first(), "p1", fixedClock.now().toEpochMilli())
        repo.createProject(proj)

        val first = repo.completeAction(
            occurrenceId = "occ-dup",
            category = ActivityCategory.TASK_OUTPUT,
            title = "Name button",
            outputText = "Start quiz",
            projectId = "p1",
            taskId = proj.tasks.first().id,
        ).getOrThrow()
        assertFalse(first.alreadyProcessed)
        assertTrue(first.newlyEarnedDay)
        assertEquals(1, first.streakAfter.currentStreak)

        val dup = repo.completeAction(
            occurrenceId = "occ-dup",
            category = ActivityCategory.TASK_OUTPUT,
            title = "Name button",
            outputText = "Start quiz",
            projectId = "p1",
            taskId = proj.tasks.first().id,
        ).getOrThrow()
        assertTrue(dup.alreadyProcessed)
        assertEquals(1, dup.streakAfter.currentStreak)
        assertEquals(1, db.activityDao().getAllEvents().size)
    }

    @Test
    fun concurrentCompletionsProduceOneDailyCredit() = runBlocking {
        val results = listOf(
            async {
                repo.completeAction(
                    occurrenceId = "conc-1",
                    category = ActivityCategory.TASK_OUTPUT,
                    title = "Step 1",
                    outputText = "Result 1",
                ).getOrThrow()
            },
            async {
                repo.completeAction(
                    occurrenceId = "conc-2",
                    category = ActivityCategory.FOCUS_INTERVAL,
                    title = "Focus 5m",
                    activeSeconds = 300,
                ).getOrThrow()
            },
        ).awaitAll()

        assertEquals(2, db.activityDao().getAllEvents().size)
        val streak = db.activityDao().getStreak()!!
        assertEquals(1, streak.currentStreak)
        assertEquals(1, streak.totalActiveDays)
        assertEquals(1, results.count { it.newlyEarnedDay })
    }

    @Test
    fun eraseAllClearsAllTables() = runBlocking {
        repo.completeAction("occ-x", ActivityCategory.OFFLINE_CONFIRMATION, "Offline win")
        repo.addRealWorldReward("Treat", "", dev.momentum.daily.domain.RewardTriggerType.SMALL_ACTIONS_COUNT, 2)
        repo.eraseAllData()
        assertTrue(db.activityDao().getAllEvents().isEmpty())
        assertTrue(db.rewardsAndMiscDao().getRewards().isEmpty())
    }
}
