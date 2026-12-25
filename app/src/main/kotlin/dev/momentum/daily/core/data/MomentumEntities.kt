package dev.momentum.daily.core.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "preferences")
data class PreferencesEntity(
    @PrimaryKey val id: Int = 1,
    val payloadJson: String,
    val updatedEpochMs: Long,
)

@Entity(tableName = "projects", indices = [Index("orderIndex"), Index("status")])
data class ProjectEntity(
    @PrimaryKey val id: String,
    val title: String,
    val outcome: String,
    val starterTemplateId: String?,
    val status: String,
    val orderIndex: Int,
    val notes: String,
    val lastContextSummary: String,
    val createdEpochMs: Long,
    val completedEpochMs: Long?,
    val archivedEpochMs: Long?,
)

@Entity(
    tableName = "milestones",
    foreignKeys = [ForeignKey(entity = ProjectEntity::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("projectId")],
)
data class MilestoneEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val orderIndex: Int,
    val title: String,
    val finishCondition: String,
    val completedEpochMs: Long?,
)

@Entity(
    tableName = "tasks",
    foreignKeys = [ForeignKey(entity = ProjectEntity::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("projectId"), Index("milestoneId")],
)
data class TaskEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val milestoneId: String,
    val orderIndex: Int,
    val title: String,
    val actionVerb: String,
    val minutes: Int,
    val energy: String,
    val context: String,
    val expectedOutput: String,
    val smallerOption: String,
    val nextStep: String,
    val completedEpochMs: Long?,
    val savedOutput: String?,
    val isOfflineConfirmation: Boolean,
)

@Entity(
    tableName = "linked_resources",
    foreignKeys = [ForeignKey(entity = ProjectEntity::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("projectId")],
)
data class LinkedResourceEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val url: String?,
    val title: String,
    val userNote: String,
    val addedEpochMs: Long,
    val isApplied: Boolean,
)

@Entity(
    tableName = "task_occurrences",
    indices = [Index(value = ["occurrenceId"], unique = true), Index("projectId")],
)
data class TaskOccurrenceEntity(
    @PrimaryKey val occurrenceId: String,
    val taskId: String?,
    val projectId: String?,
    val completedEpochMs: Long,
    val savedContent: String,
    val isOfflineConfirmation: Boolean,
    val nextStepSnapshot: String,
)

@Entity(
    tableName = "activity_events",
    indices = [
        Index(value = ["occurrenceId"], unique = true),
        Index("dateLabel"),
        Index("daySequenceId"),
    ],
)
data class ActivityEventEntity(
    @PrimaryKey val eventId: String,
    val occurrenceId: String,
    val category: String,
    val isQualifying: Boolean,
    val completedEpochMs: Long,
    val daySequenceId: Long,
    val dateLabel: String,
    val zoneId: String,
    val activeSeconds: Int,
    val hasNonEmptyOutput: Boolean,
    val explicitConfirmation: Boolean,
    val isPredefinedAccessibleRecovery: Boolean,
    val title: String,
    val summary: String,
    val projectId: String?,
    val reversedByEventId: String?,
    val isReversed: Boolean,
)

@Entity(
    tableName = "earning_days",
    indices = [Index(value = ["dateLabel"], unique = true)],
)
data class EarningDayEntity(
    @PrimaryKey val sequenceId: Long,
    val dateLabel: String,
    val zoneId: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val status: String,
    val isZoneMigrationGap: Boolean,
)

@Entity(tableName = "streak_projection")
data class StreakProjectionEntity(
    @PrimaryKey val id: Int = 1,
    val currentStreak: Int,
    val bestStreak: Int,
    val totalActiveDays: Int,
    val totalProtectedDays: Int,
    val graceBalance: Int,
    val earnedDaysSinceGraceUsed: Int,
    val hasReceivedInitialGrace: Boolean,
    val earnedToday: Boolean,
    val graceUsedYesterday: Boolean,
    val returningAfterGap: Boolean,
    val clockAnomalyDetected: Boolean,
    val activeMilestoneDay: Int?,
    val reconciledThroughDate: String?,
    val revision: Long,
)

@Entity(tableName = "app_groups")
data class AppGroupEntity(
    @PrimaryKey val id: String,
    val label: String,
    val ruleJson: String,
    val enabled: Boolean,
)

@Entity(tableName = "active_session")
data class ActiveSessionEntity(
    @PrimaryKey val id: Int = 1,
    val sessionJson: String?,
    val processedEventIdsJson: String,
    val rapidReturnJson: String,
    val dailyUsedJson: String,
    val dailyUsedDateLabel: String?,
    val updatedEpochMs: Long,
)

@Entity(
    tableName = "session_slices",
    indices = [Index("dateLabel"), Index("sessionId")],
)
data class SessionSliceEntity(
    @PrimaryKey val sliceId: String,
    val sessionId: String,
    val groupId: String?,
    val packageName: String?,
    val dateLabel: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val activeSeconds: Int,
    val confidence: String,
)

@Entity(
    tableName = "reward_ledger",
    indices = [Index(value = ["sourceKey"], unique = true), Index("dateLabel"), Index("activityId")],
)
data class RewardLedgerEntity(
    @PrimaryKey val entryId: String,
    val sourceKey: String,
    val currency: String,
    val type: String,
    val amount: Int,
    val dateLabel: String,
    val createdEpochMs: Long,
    val reason: String,
    val reservationId: String?,
    val reversedEntryId: String?,
    val activityId: String?,
)

@Entity(tableName = "real_world_rewards")
data class RealWorldRewardEntity(
    @PrimaryKey val id: String,
    val title: String,
    val note: String,
    val triggerType: String,
    val targetCount: Int,
    val currentProgress: Int,
    val enjoyedEpochMs: Long?,
)

@Entity(
    tableName = "alternative_feedback",
    indices = [Index("alternativeId"), Index("timestampEpochMs")],
)
data class AlternativeFeedbackEntity(
    @PrimaryKey val id: String,
    val alternativeId: String,
    val rating: String,
    val timestampEpochMs: Long,
)

@Entity(tableName = "widget_configs")
data class WidgetConfigEntity(
    @PrimaryKey val appWidgetId: Int,
    val style: String,
    val privacyMode: String,
    val snapshotJson: String?,
    val renderedDateLabel: String?,
    val snapshotRevision: Long,
)

@Entity(
    tableName = "effect_outbox",
    indices = [Index(value = ["effectKey"], unique = true), Index("acknowledged")],
)
data class EffectOutboxEntity(
    @PrimaryKey val effectKey: String,
    val kind: String,
    val payloadJson: String,
    val createdEpochMs: Long,
    val retryCount: Int = 0,
    val acknowledged: Boolean = false,
)

@Entity(tableName = "observed_session_metrics", indices = [Index("endedEpochMs")])
data class ObservedSessionMetricEntity(
    @PrimaryKey val sessionId: String,
    val groupId: String,
    val originalPlannedSeconds: Int,
    val observedSelectedSeconds: Int,
    val extensionUsed: Boolean,
    val endingKnown: Boolean,
    val returnedWithinFiveMinutes: Boolean?,
    val hadExplicitReentryReason: Boolean,
    val endedEpochMs: Long,
)

@Entity(tableName = "bandit_state")
data class BanditStateEntity(
    @PrimaryKey val id: Int = 1,
    val stateJson: String,
)
