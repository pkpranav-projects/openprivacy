package dev.momentum.daily.domain

import kotlinx.serialization.Serializable

@Serializable
enum class ExpressedNeed(val label: String) {
    TIRED("I need rest"),
    STRESSED("Stressed"),
    LONELY("Lonely"),
    BORED("Bored"),
    CURIOUS("I’m curious"),
    AVOIDING_TASK("Avoiding a task"),
    HABITUAL("Automatic habit"),
    ENTERTAINMENT("I have a reason to open it"),
}

@Serializable
enum class FeedbackRating {
    YES,
    A_LITTLE,
    NO,
    SKIP,
}

@Serializable
data class ReplacementActivity(
    val id: String,
    val title: String,
    val shortPrompt: String,
    val minutes: Int,
    val supportedNeeds: Set<ExpressedNeed>,
    val energy: EnergyBand,
    val isSeatedAccessible: Boolean = true,
    val isSilent: Boolean = true,
    val isScreenFree: Boolean = false,
    val requiresWriting: Boolean = false,
    val requiresSocialContact: Boolean = false,
    val requiresMovement: Boolean = false,
    val isNonTimedQualifying: Boolean = false,
    val isAlwaysFreeQuietBreak: Boolean = false,
)

@Serializable
data class AlternativeFeedback(
    val alternativeId: String,
    val rating: FeedbackRating,
    val timestampEpochMs: Long,
)

@Serializable
data class RankedAlternative(
    val activity: ReplacementActivity,
    val score: Int,
    val reason: String,
    val sourcePolicy: String = "deterministic",
)

object DefaultAlternatives {
    /** Full §10 library across all 8 needs, with seated/silent/no-writing/no-social & free quiet break. */
    val catalog: List<ReplacementActivity> = listOf(
        ReplacementActivity(
            id = "quiet_eye_rest",
            title = "Quiet eye & window rest",
            shortPrompt = "Look away from the screen and rest your eyes quietly for 2 minutes.",
            minutes = 2,
            supportedNeeds = setOf(ExpressedNeed.TIRED, ExpressedNeed.STRESSED, ExpressedNeed.HABITUAL),
            energy = EnergyBand.LOW,
            isSeatedAccessible = true, isSilent = true, isScreenFree = true,
            isAlwaysFreeQuietBreak = true,
        ),
        ReplacementActivity(
            id = "screen_free_break_5",
            title = "Screen-free quiet break",
            shortPrompt = "Set the phone face down for 5 calm minutes. No task required.",
            minutes = 5,
            supportedNeeds = setOf(ExpressedNeed.TIRED, ExpressedNeed.STRESSED),
            energy = EnergyBand.LOW,
            isSeatedAccessible = true, isSilent = true, isScreenFree = true,
            isAlwaysFreeQuietBreak = true,
        ),
        ReplacementActivity(
            id = "notice_room",
            title = "Notice the room",
            shortPrompt = "Sit comfortably, drop your shoulders, and quietly notice three shapes nearby.",
            minutes = 2,
            supportedNeeds = setOf(ExpressedNeed.STRESSED, ExpressedNeed.TIRED),
            energy = EnergyBand.LOW,
            isSeatedAccessible = true, isSilent = true, isScreenFree = true,
        ),
        ReplacementActivity(
            id = "short_walk",
            title = "Short walk",
            shortPrompt = "Step away for a comfortable 5-minute walk without checking feeds.",
            minutes = 5,
            supportedNeeds = setOf(ExpressedNeed.STRESSED, ExpressedNeed.BORED, ExpressedNeed.TIRED),
            energy = EnergyBand.MEDIUM,
            isSeatedAccessible = false, isSilent = true, isScreenFree = true, requiresMovement = true,
        ),
        ReplacementActivity(
            id = "private_note",
            title = "Write a private note",
            shortPrompt = "Jot down one honest line about what feels heavy right now.",
            minutes = 5,
            supportedNeeds = setOf(ExpressedNeed.STRESSED, ExpressedNeed.AVOIDING_TASK),
            energy = EnergyBand.LOW,
            isSeatedAccessible = true, isSilent = true, requiresWriting = true,
        ),
        ReplacementActivity(
            id = "pick_friend_contact",
            title = "Decide who to contact",
            shortPrompt = "Pick one friend or family member you’d like to check in with later. No automatic messages sent.",
            minutes = 2,
            supportedNeeds = setOf(ExpressedNeed.LONELY),
            energy = EnergyBand.LOW,
            isSeatedAccessible = true, isSilent = true, requiresSocialContact = true,
            isNonTimedQualifying = true,
        ),
        ReplacementActivity(
            id = "one_puzzle",
            title = "Try one tiny puzzle",
            shortPrompt = "Predict the next step of a small pattern or logic question before checking.",
            minutes = 2,
            supportedNeeds = setOf(ExpressedNeed.BORED, ExpressedNeed.CURIOUS),
            energy = EnergyBand.LOW,
            isSeatedAccessible = true, isSilent = true,
        ),
        ReplacementActivity(
            id = "draw_object",
            title = "Sketch one nearby object",
            shortPrompt = "Draw the outline of a cup, lamp, or leaf for 2 minutes.",
            minutes = 2,
            supportedNeeds = setOf(ExpressedNeed.BORED),
            energy = EnergyBand.LOW,
            isSeatedAccessible = true, isSilent = true, isScreenFree = true,
        ),
        ReplacementActivity(
            id = "predict_experiment",
            title = "Run a tiny prediction",
            shortPrompt = "Write one quick prediction about something you’re curious about, then test it.",
            minutes = 5,
            supportedNeeds = setOf(ExpressedNeed.CURIOUS),
            energy = EnergyBand.MEDIUM,
            isSeatedAccessible = true, isSilent = true, requiresWriting = true,
        ),
        ReplacementActivity(
            id = "name_first_action",
            title = "Name the first concrete action",
            shortPrompt = "Write just the very first 2-minute verb for the task you’re avoiding.",
            minutes = 2,
            supportedNeeds = setOf(ExpressedNeed.AVOIDING_TASK, ExpressedNeed.HABITUAL),
            energy = EnergyBand.LOW,
            isSeatedAccessible = true, isSilent = true, requiresWriting = true,
        ),
        ReplacementActivity(
            id = "short_focus_step",
            title = "Start a 5-minute focus step",
            shortPrompt = "Open your current project and work gently for just 5 minutes.",
            minutes = 5,
            supportedNeeds = setOf(ExpressedNeed.AVOIDING_TASK, ExpressedNeed.CURIOUS),
            energy = EnergyBand.MEDIUM,
            isSeatedAccessible = true, isSilent = true,
        ),
        ReplacementActivity(
            id = "return_intention",
            title = "Return to your last intention",
            shortPrompt = "Pause, close the feed, and pick up what you came here meaning to do.",
            minutes = 2,
            supportedNeeds = setOf(ExpressedNeed.HABITUAL),
            energy = EnergyBand.LOW,
            isSeatedAccessible = true, isSilent = true,
        ),
        ReplacementActivity(
            id = "bounded_break",
            title = "Choose a timed break",
            shortPrompt = "Pick a clear stopping point and enjoy your break guilt-free.",
            minutes = 5,
            supportedNeeds = setOf(ExpressedNeed.ENTERTAINMENT, ExpressedNeed.TIRED),
            energy = EnergyBand.LOW,
            isSeatedAccessible = true, isSilent = true,
        ),
    )
}

/**
 * Deterministic transparent replacement ranker (§13).
 * Hard exclusions ALWAYS exclude an item regardless of feedback or pinning.
 * Scoring rule: +3 pinned, +2 matching need, +1 matching energy,
 * +1 recently helpful, -2 recent repeat, -2 after two explicit dislikes.
 */
object NextActionPlanner {

    fun rank(
        candidates: List<ReplacementActivity> = DefaultAlternatives.catalog,
        need: ExpressedNeed?,
        energy: EnergyBand,
        pinnedIds: Set<String> = emptySet(),
        excludedIds: Set<String> = emptySet(),
        recentShownIds: List<String> = emptyList(),
        feedbackHistory: List<AlternativeFeedback> = emptyList(),
        maxDurationMinutes: Int? = null,
        requireSeated: Boolean = false,
        requireNoSocial: Boolean = false,
        requireNoWriting: Boolean = false,
    ): List<RankedAlternative> {
        val eligible = candidates.filter { item ->
            item.id !in excludedIds &&
                (maxDurationMinutes == null || item.minutes <= maxDurationMinutes) &&
                (!requireSeated || item.isSeatedAccessible) &&
                (!requireNoSocial || !item.requiresSocialContact) &&
                (!requireNoWriting || !item.requiresWriting)
        }
        if (eligible.isEmpty()) {
            // Guaranteed safe fallback: always return free quiet eye rest if somehow excluded?
            // No — respect hard exclusions (A28)! Return empty so UI shows "No matching activity; quiet pause is free."
            return emptyList()
        }

        val recentSet = recentShownIds.takeLast(2).toSet()
        val feedbackById = feedbackHistory.groupBy { it.alternativeId }

        return eligible.mapIndexed { idx, item ->
            var score = 0
            val reasons = mutableListOf<String>()

            if (item.id in pinnedIds) {
                score += 3
                reasons += "Pinned by you"
            }
            if (need != null && need in item.supportedNeeds) {
                score += 2
                reasons += "Fits \"${need.label}\""
            }
            if (item.energy == energy) {
                score += 1
                reasons += "Matches ${energy.name.lowercase()} energy"
            }
            val itemFeedback = feedbackById[item.id].orEmpty().sortedByDescending { it.timestampEpochMs }
            val recentHelpful = itemFeedback.take(3).any { it.rating == FeedbackRating.YES }
            val dislikeCount = itemFeedback.count { it.rating == FeedbackRating.NO }

            if (recentHelpful) {
                score += 1
                reasons += "Helpful recently"
            }
            if (item.id in recentSet) {
                score -= 2
            }
            if (dislikeCount >= 2) {
                score -= 2
                reasons += "Shown less often after skips"
            }

            val finalReason = reasons.firstOrNull() ?: if (item.isAlwaysFreeQuietBreak) {
                "Quiet, free, and always available"
            } else {
                "Low-effort option"
            }

            IndexedRanked(RankedAlternative(item, score, finalReason), idx)
        }
            .sortedWith(compareByDescending<IndexedRanked> { it.ranked.score }.thenBy { it.originalIndex })
            .map { it.ranked }
    }

    private data class IndexedRanked(val ranked: RankedAlternative, val originalIndex: Int)
}

/**
 * Optional local experimental contextual bandit (§13).
 * Disabled by default. Only ranks preapproved, non-excluded replacement activities.
 * Never governs blocking, safety, overrides, or wallet balances.
 */
@Serializable
data class ArmStats(
    val pulls: Int = 0,
    val helpfulSum: Double = 0.0,
) {
    val meanReward: Double get() = if (pulls == 0) 0.5 else helpfulSum / pulls
}

@Serializable
data class BanditState(
    val enabled: Boolean = false,
    val arms: Map<String, ArmStats> = emptyMap(),
    val banditWins: Int = 0,
    val baselineComparisons: Int = 0,
)

class ExperimentalContextualBandit(
    private val epsilon: Double = 0.15,
) {
    fun rank(
        state: BanditState,
        baselineRanked: List<RankedAlternative>,
        excludedIds: Set<String>,
        exploreRoll: Double = 0.9, // deterministic testable roll [0, 1)
    ): List<RankedAlternative> {
        val safeBaseline = baselineRanked.filter { it.activity.id !in excludedIds }
        if (!state.enabled || safeBaseline.size <= 1) return safeBaseline

        val withBandit = safeBaseline.sortedByDescending { item ->
            val stats = state.arms[item.activity.id] ?: ArmStats()
            // Blend deterministic baseline score gently with observed helpfulness
            item.score + stats.meanReward * 2.0
        }

        // Bounded exploration only across non-excluded safe candidates
        return if (exploreRoll >= 0.0 && exploreRoll < epsilon && withBandit.size >= 2) {
            val second = withBandit[1].copy(
                reason = "Experimental pick · trying a safe alternative",
                sourcePolicy = "experimental_bandit",
            )
            listOf(second, withBandit[0]) + withBandit.drop(2)
        } else {
            withBandit.mapIndexed { idx, r ->
                if (idx == 0) {
                    r.copy(
                        reason = "${r.reason} (experimental rank)",
                        sourcePolicy = "experimental_bandit",
                    )
                } else {
                    r
                }
            }
        }
    }

    fun recordOutcome(state: BanditState, alternativeId: String, rating: FeedbackRating): BanditState {
        if (!state.enabled || rating == FeedbackRating.SKIP) return state
        val reward = when (rating) {
            FeedbackRating.YES -> 1.0
            FeedbackRating.A_LITTLE -> 0.5
            FeedbackRating.NO -> 0.0
            FeedbackRating.SKIP -> return state
        }
        val current = state.arms[alternativeId] ?: ArmStats()
        val updated = current.copy(pulls = current.pulls + 1, helpfulSum = current.helpfulSum + reward)
        return state.copy(
            arms = state.arms + (alternativeId to updated),
            banditWins = if (reward >= 0.5) state.banditWins + 1 else state.banditWins,
            baselineComparisons = state.baselineComparisons + 1,
        )
    }

    fun reset(): BanditState = BanditState(enabled = false)
}
