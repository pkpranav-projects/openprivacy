package dev.momentum.daily.core.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PreferencesDao {
    @Query("SELECT * FROM preferences WHERE id = 1")
    fun observe(): Flow<PreferencesEntity?>

    @Query("SELECT * FROM preferences WHERE id = 1")
    suspend fun get(): PreferencesEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PreferencesEntity)

    @Query("DELETE FROM preferences")
    suspend fun clear()
}

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY orderIndex ASC, createdEpochMs DESC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects ORDER BY orderIndex ASC, createdEpochMs DESC")
    suspend fun getAllProjects(): List<ProjectEntity>

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun getProject(id: String): ProjectEntity?

    @Upsert
    suspend fun upsertProject(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProject(id: String)

    @Query("SELECT * FROM milestones ORDER BY orderIndex ASC")
    fun observeAllMilestones(): Flow<List<MilestoneEntity>>

    @Query("SELECT * FROM milestones WHERE projectId = :projectId ORDER BY orderIndex ASC")
    suspend fun getMilestones(projectId: String): List<MilestoneEntity>

    @Upsert
    suspend fun upsertMilestones(items: List<MilestoneEntity>)

    @Query("SELECT * FROM tasks ORDER BY orderIndex ASC")
    fun observeAllTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE projectId = :projectId ORDER BY orderIndex ASC")
    suspend fun getTasks(projectId: String): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :taskId")
    suspend fun getTask(taskId: String): TaskEntity?

    @Upsert
    suspend fun upsertTasks(items: List<TaskEntity>)

    @Upsert
    suspend fun upsertTask(item: TaskEntity)

    @Query("SELECT * FROM linked_resources ORDER BY addedEpochMs DESC")
    fun observeAllResources(): Flow<List<LinkedResourceEntity>>

    @Query("SELECT * FROM linked_resources ORDER BY addedEpochMs DESC")
    suspend fun getAllResourcesList(): List<LinkedResourceEntity>

    @Upsert
    suspend fun upsertResource(resource: LinkedResourceEntity)

    @Query("DELETE FROM linked_resources WHERE id = :id")
    suspend fun deleteResource(id: String)

    @Query("DELETE FROM projects")
    suspend fun clearAll()
}

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activity_events ORDER BY completedEpochMs DESC")
    fun observeEvents(): Flow<List<ActivityEventEntity>>

    @Query("SELECT * FROM activity_events ORDER BY completedEpochMs ASC")
    suspend fun getAllEvents(): List<ActivityEventEntity>

    @Query("SELECT * FROM activity_events WHERE occurrenceId = :occurrenceId LIMIT 1")
    suspend fun findByOccurrenceId(occurrenceId: String): ActivityEventEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEventIgnore(event: ActivityEventEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOccurrenceIgnore(occ: TaskOccurrenceEntity): Long

    @Update
    suspend fun updateEvent(event: ActivityEventEntity)

    @Query("SELECT * FROM earning_days ORDER BY sequenceId ASC")
    fun observeEarningDays(): Flow<List<EarningDayEntity>>

    @Query("SELECT * FROM earning_days ORDER BY sequenceId ASC")
    suspend fun getEarningDays(): List<EarningDayEntity>

    @Query("DELETE FROM earning_days")
    suspend fun clearEarningDays()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEarningDays(days: List<EarningDayEntity>)

    @Query("SELECT * FROM streak_projection WHERE id = 1")
    fun observeStreak(): Flow<StreakProjectionEntity?>

    @Query("SELECT * FROM streak_projection WHERE id = 1")
    suspend fun getStreak(): StreakProjectionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStreak(streak: StreakProjectionEntity)

    @Query("DELETE FROM activity_events")
    suspend fun clearEvents()

    @Query("DELETE FROM task_occurrences")
    suspend fun clearOccurrences()

    @Query("DELETE FROM streak_projection")
    suspend fun clearStreak()
}

@Dao
interface SessionAndGroupDao {
    @Query("SELECT * FROM app_groups ORDER BY label ASC")
    fun observeGroups(): Flow<List<AppGroupEntity>>

    @Query("SELECT * FROM app_groups")
    suspend fun getGroups(): List<AppGroupEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGroup(group: AppGroupEntity)

    @Query("DELETE FROM app_groups WHERE id = :id")
    suspend fun deleteGroup(id: String)

    @Query("SELECT * FROM active_session WHERE id = 1")
    fun observeActiveSession(): Flow<ActiveSessionEntity?>

    @Query("SELECT * FROM active_session WHERE id = 1")
    suspend fun getActiveSession(): ActiveSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertActiveSession(entity: ActiveSessionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSliceIgnore(slice: SessionSliceEntity)

    @Query("SELECT * FROM session_slices ORDER BY startEpochMs DESC")
    fun observeSlices(): Flow<List<SessionSliceEntity>>

    @Query("DELETE FROM session_slices WHERE endEpochMs < :cutoffEpochMs")
    suspend fun pruneSlicesOlderThan(cutoffEpochMs: Long)

    @Query("DELETE FROM session_slices")
    suspend fun clearSlices()

    @Query("SELECT * FROM observed_session_metrics ORDER BY endedEpochMs DESC")
    fun observeMetrics(): Flow<List<ObservedSessionMetricEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMetric(metric: ObservedSessionMetricEntity)

    @Query("DELETE FROM observed_session_metrics")
    suspend fun clearMetrics()

    @Query("DELETE FROM app_groups")
    suspend fun clearGroups()

    @Query("DELETE FROM active_session")
    suspend fun clearActiveSession()
}

@Dao
interface RewardsAndMiscDao {
    @Query("SELECT * FROM reward_ledger ORDER BY createdEpochMs DESC")
    fun observeLedger(): Flow<List<RewardLedgerEntity>>

    @Query("SELECT * FROM reward_ledger ORDER BY createdEpochMs ASC")
    suspend fun getAllLedger(): List<RewardLedgerEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLedgerIgnore(entry: RewardLedgerEntity): Long

    @Query("DELETE FROM reward_ledger")
    suspend fun clearLedger()

    @Query("SELECT * FROM real_world_rewards ORDER BY title ASC")
    fun observeRewards(): Flow<List<RealWorldRewardEntity>>

    @Query("SELECT * FROM real_world_rewards")
    suspend fun getRewards(): List<RealWorldRewardEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReward(reward: RealWorldRewardEntity)

    @Query("DELETE FROM real_world_rewards WHERE id = :id")
    suspend fun deleteReward(id: String)

    @Query("DELETE FROM real_world_rewards")
    suspend fun clearRewards()

    @Query("SELECT * FROM alternative_feedback ORDER BY timestampEpochMs DESC")
    fun observeFeedback(): Flow<List<AlternativeFeedbackEntity>>

    @Query("SELECT * FROM alternative_feedback ORDER BY timestampEpochMs DESC")
    suspend fun getAllFeedback(): List<AlternativeFeedbackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFeedback(item: AlternativeFeedbackEntity)

    @Query("DELETE FROM alternative_feedback")
    suspend fun clearFeedback()

    @Query("SELECT * FROM widget_configs")
    fun observeWidgetConfigs(): Flow<List<WidgetConfigEntity>>

    @Query("SELECT * FROM widget_configs WHERE appWidgetId = :id")
    suspend fun getWidgetConfig(id: Int): WidgetConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWidgetConfig(config: WidgetConfigEntity)

    @Query("DELETE FROM widget_configs WHERE appWidgetId = :id")
    suspend fun deleteWidgetConfig(id: Int)

    @Query("DELETE FROM widget_configs")
    suspend fun clearWidgetConfigs()

    @Query("SELECT * FROM effect_outbox WHERE acknowledged = 0 ORDER BY createdEpochMs ASC")
    suspend fun pendingOutbox(): List<EffectOutboxEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun enqueueOutbox(effect: EffectOutboxEntity): Long

    @Query("UPDATE effect_outbox SET acknowledged = 1 WHERE effectKey = :key")
    suspend fun ackOutbox(key: String)

    @Query("DELETE FROM effect_outbox")
    suspend fun clearOutbox()

    @Query("SELECT * FROM bandit_state WHERE id = 1")
    suspend fun getBanditState(): BanditStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBanditState(entity: BanditStateEntity)

    @Query("DELETE FROM bandit_state")
    suspend fun clearBanditState()
}

@Database(
    entities = [
        PreferencesEntity::class,
        ProjectEntity::class,
        MilestoneEntity::class,
        TaskEntity::class,
        LinkedResourceEntity::class,
        TaskOccurrenceEntity::class,
        ActivityEventEntity::class,
        EarningDayEntity::class,
        StreakProjectionEntity::class,
        AppGroupEntity::class,
        ActiveSessionEntity::class,
        SessionSliceEntity::class,
        RewardLedgerEntity::class,
        RealWorldRewardEntity::class,
        AlternativeFeedbackEntity::class,
        WidgetConfigEntity::class,
        EffectOutboxEntity::class,
        ObservedSessionMetricEntity::class,
        BanditStateEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class MomentumDatabase : RoomDatabase() {
    abstract fun preferencesDao(): PreferencesDao
    abstract fun projectDao(): ProjectDao
    abstract fun activityDao(): ActivityDao
    abstract fun sessionAndGroupDao(): SessionAndGroupDao
    abstract fun rewardsAndMiscDao(): RewardsAndMiscDao
}
