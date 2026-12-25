package dev.momentum.daily.domain

import kotlinx.serialization.Serializable

@Serializable
enum class AppearanceMode {
    SYSTEM,
    LIGHT,
    DARK,
}

@Serializable
data class UserPreferences(
    val onboardingCompleted: Boolean = false,
    val onboardingStep: Int = 0, // 0..3 story, 4..11 personal setup
    val homeZoneId: String = "UTC",
    val pendingZoneId: String? = null,
    val pendingZoneEffectiveAfterDate: String? = null,
    val selectedInterests: Set<Interest> = emptySet(),
    val selectedTriggers: Set<TriggerType> = emptySet(),
    val triggersSkipped: Boolean = false,
    val pinnedAlternativeIds: Set<String> = emptySet(),
    val excludedAlternativeIds: Set<String> = emptySet(),
    val requireSeatedAlternatives: Boolean = false,
    val requireNoSocialAlternatives: Boolean = false,
    val requireNoWritingAlternatives: Boolean = false,
    val graceEnabled: Boolean = true,
    val dailyReminderEnabled: Boolean = false,
    val dailyReminderHour: Int = 19,
    val dailyReminderMinute: Int = 30,
    val lastRemindedDateLabel: String? = null,
    val quietHoursEnabled: Boolean = true,
    val quietStartHour: Int = 22,
    val quietStartMinute: Int = 30,
    val quietEndHour: Int = 7,
    val quietEndMinute: Int = 0,
    val appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    val reduceMotion: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val showMascot: Boolean = true,
    val showStreak: Boolean = true,
    val showXpAndLevels: Boolean = true,
    val earnedEntertainmentPolicy: EarnedEntertainmentPolicy = EarnedEntertainmentPolicy(),
    val usageConsentVersion: Int = 0,
    val accessibilityConsentVersion: Int = 0,
    val experimentalBanditEnabled: Boolean = false,
    val pilotEnrolled: Boolean = false,
    val pilotWeek: Int = 1,
    val retainAnonymizedDaysOnDelete: Boolean = true,
    val defaultWidgetPrivacy: WidgetPrivacyMode = WidgetPrivacyMode.STANDARD,
    val activeProjectId: String? = null,
    val lastObservedInstantEpochMs: Long? = null,
    val graceExplanationShown: Boolean = false,
    val acknowledgedMilestones: Set<Int> = emptySet(),
) {
    fun zonePolicy(): DayZonePolicy = DayZonePolicy(
        homeZoneId = homeZoneId,
        pendingZoneId = pendingZoneId,
        pendingEffectiveAfterDate = pendingZoneEffectiveAfterDate,
    )

    fun streakPolicy(): StreakPolicy = StreakPolicy(graceEnabled = graceEnabled)
}
