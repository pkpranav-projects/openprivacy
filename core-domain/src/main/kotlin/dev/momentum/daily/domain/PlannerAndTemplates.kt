package dev.momentum.daily.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI

@Serializable
enum class EnergyBand { LOW, MEDIUM, HIGH }

@Serializable
enum class WorkContext { PHONE_ONLY, DESK, OUTDOOR, OFFLINE, ANY }

@Serializable
enum class ProjectStatus { ACTIVE, COMPLETED, ARCHIVED }

@Serializable
enum class Interest(val label: String) {
    PROGRAMMING("Programming"),
    CYBERSECURITY("Cybersecurity"),
    AI("AI"),
    DESIGN("Design"),
    ENTREPRENEURSHIP("Entrepreneurship"),
    FITNESS("Fitness"),
    PHOTOGRAPHY("Photography"),
    WRITING("Writing"),
    ART("Art & drawing"),
    READING("Reading"),
    MUSIC("Music"),
    LANGUAGES("Languages"),
    COMMUNICATION("Communication"),
    EXPLORING("I’m still exploring"),
}

@Serializable
enum class TriggerType(val label: String) {
    BOREDOM("Boredom"),
    STRESS("Stress"),
    TIREDNESS("Tiredness"),
    LONELINESS("Loneliness"),
    PROCRASTINATION("Procrastination"),
    CURIOSITY("Curiosity"),
    AUTOMATIC_HABIT("Automatic habit"),
}

@Serializable
data class ProjectTask(
    val id: String,
    val projectId: String,
    val milestoneId: String,
    val orderIndex: Int,
    val title: String,
    val actionVerb: String,
    val minutes: Int,
    val energy: EnergyBand,
    val context: WorkContext,
    val expectedOutput: String,
    val smallerOption: String,
    val nextStep: String,
    val completedEpochMs: Long? = null,
    val savedOutput: String? = null,
    val isOfflineConfirmation: Boolean = false,
) {
    val isDone: Boolean get() = completedEpochMs != null
}

@Serializable
data class Milestone(
    val id: String,
    val projectId: String,
    val orderIndex: Int,
    val title: String,
    val finishCondition: String,
    val completedEpochMs: Long? = null,
) {
    val isDone: Boolean get() = completedEpochMs != null
}

@Serializable
data class LinkedResource(
    val id: String,
    val url: String?,
    val title: String,
    val userNote: String = "",
    val addedEpochMs: Long,
    val isApplied: Boolean = false,
)

@Serializable
data class Project(
    val id: String,
    val title: String,
    val outcome: String,
    val starterTemplateId: String? = null,
    val status: ProjectStatus = ProjectStatus.ACTIVE,
    val orderIndex: Int = 0,
    val notes: String = "",
    val lastContextSummary: String = "",
    val createdEpochMs: Long = 0L,
    val completedEpochMs: Long? = null,
    val archivedEpochMs: Long? = null,
    val milestones: List<Milestone> = emptyList(),
    val tasks: List<ProjectTask> = emptyList(),
    val resources: List<LinkedResource> = emptyList(),
) {
    val nextTask: ProjectTask? get() = tasks.sortedBy { it.orderIndex }.firstOrNull { !it.isDone }
    val completedTaskCount: Int get() = tasks.count { it.isDone }
    val totalTaskCount: Int get() = tasks.size
    val isAllDone: Boolean get() = tasks.isNotEmpty() && tasks.all { it.isDone }
}

@Serializable
data class StarterTemplate(
    val id: String,
    val interest: Interest,
    val dreamLabel: String,
    val projectTitle: String,
    val outcome: String,
    val milestones: List<Pair<String, String>>,
    val tasks: List<TemplateTaskDef>,
)

@Serializable
data class TemplateTaskDef(
    val milestoneIndex: Int,
    val title: String,
    val actionVerb: String,
    val minutes: Int,
    val energy: EnergyBand,
    val context: WorkContext,
    val expectedOutput: String,
    val smallerOption: String,
    val nextStep: String,
)

val ALLOWED_TASK_MINUTES: Set<Int> = setOf(2, 5, 10, 20, 40, 60)

object StarterTemplates {

    /**
     * All 8 required complete finite starter paths (§11), each with a 2-minute entry,
     * 5–10 minute step, 20–60 minute core step, and clear saved output.
     */
    val requiredPaths: List<StarterTemplate> = listOf(
        StarterTemplate(
            id = "android_study_app",
            interest = Interest.PROGRAMMING,
            dreamLabel = "Build an Android study app",
            projectTitle = "Build a simple study timer",
            outcome = "A small working countdown screen with a clear Start button and test note.",
            milestones = listOf(
                "Plan the main action" to "Button name and first-screen sketch saved.",
                "Build & check countdown" to "Countdown test note recorded.",
            ),
            tasks = listOf(
                TemplateTaskDef(
                    0, "Name the main button", "Name", 2, EnergyBand.LOW, WorkContext.PHONE_ONLY,
                    "One short button label", "Choose between Start and Begin", "Sketch what happens after tapping Start.",
                ),
                TemplateTaskDef(
                    0, "Sketch the first screen", "Sketch", 10, EnergyBand.MEDIUM, WorkContext.OFFLINE,
                    "Rough layout note or sketch", "List just 3 elements on paper", "Implement a minimal countdown state.",
                ),
                TemplateTaskDef(
                    1, "Implement and test a countdown", "Build", 40, EnergyBand.HIGH, WorkContext.DESK,
                    "Test note confirming pause/finish", "Write the timer state rules in 4 lines", "Review what to improve next week.",
                ),
            ),
        ),
        StarterTemplate(
            id = "learn_ai",
            interest = Interest.AI,
            dreamLabel = "Learn AI",
            projectTitle = "Test one tiny classifier",
            outcome = "One clear use case, five labeled examples, and honest evaluation notes.",
            milestones = listOf(
                "Define the problem" to "Use case and 5 labeled examples saved.",
                "Run a small check" to "Observations recorded on those examples.",
            ),
            tasks = listOf(
                TemplateTaskDef(
                    0, "Define one use case", "Write", 2, EnergyBand.LOW, WorkContext.PHONE_ONLY,
                    "One sentence describing input → output", "Pick from spam, study notes, or tags", "Write five labeled examples.",
                ),
                TemplateTaskDef(
                    0, "Write five labeled examples", "List", 10, EnergyBand.MEDIUM, WorkContext.PHONE_ONLY,
                    "5 example inputs with expected labels", "Write just 2 clear examples", "Evaluate a small rule or model on them.",
                ),
                TemplateTaskDef(
                    1, "Evaluate a small local model", "Test", 40, EnergyBand.HIGH, WorkContext.DESK,
                    "Accuracy & failure notes", "Check 3 tricky edge cases by hand", "Decide one fix to try next.",
                ),
            ),
        ),
        StarterTemplate(
            id = "defensive_cyber",
            interest = Interest.CYBERSECURITY,
            dreamLabel = "Learn defensive cybersecurity",
            projectTitle = "Personal backup & safety check",
            outcome = "A practical backup checklist and one verified harmless file restore (no credentials stored).",
            milestones = listOf(
                "Choose & draft checklist" to "Account review choice and safe backup list saved.",
                "Practice restoring" to "Restore test result noted with harmless sample file.",
            ),
            tasks = listOf(
                TemplateTaskDef(
                    0, "Choose one account to review privately", "Choose", 2, EnergyBand.LOW, WorkContext.PHONE_ONLY,
                    "Account type name only (no passwords)", "Pick email or notes app", "Draft a safe backup checklist.",
                ),
                TemplateTaskDef(
                    0, "Draft a safe backup checklist", "Draft", 10, EnergyBand.MEDIUM, WorkContext.PHONE_ONLY,
                    "3–5 step checklist (no credentials)", "Write 2 backup steps", "Test restoring a harmless sample file.",
                ),
                TemplateTaskDef(
                    1, "Test restoring a harmless sample file", "Verify", 20, EnergyBand.MEDIUM, WorkContext.DESK,
                    "Short restore result note", "Restore one text file from a copy", "Store checklist offline.",
                ),
            ),
        ),
        StarterTemplate(
            id = "improve_speaking",
            interest = Interest.COMMUNICATION,
            dreamLabel = "Improve speaking",
            projectTitle = "Deliver a crisp 2-minute talk",
            outcome = "One topic explained clearly out loud with a self-review note (no recording required).",
            milestones = listOf(
                "Shape the explanation" to "Topic and 3 bullet points ready.",
                "Practice out loud" to "Self-review saved after one rehearsal.",
            ),
            tasks = listOf(
                TemplateTaskDef(
                    0, "Pick one topic to explain", "Pick", 2, EnergyBand.LOW, WorkContext.PHONE_ONLY,
                    "One topic sentence", "Pick something you used today", "Practice a 60-second explanation.",
                ),
                TemplateTaskDef(
                    0, "Practice a short explanation", "Explain", 5, EnergyBand.MEDIUM, WorkContext.OFFLINE,
                    "One note on what felt clear", "Say the opening sentence twice", "Rehearse the full talk once.",
                ),
                TemplateTaskDef(
                    1, "Rehearse a short presentation", "Rehearse", 20, EnergyBand.HIGH, WorkContext.OFFLINE,
                    "Self-review of pacing and ending", "Do one 3-minute standing run-through", "Note one tweak for next time.",
                ),
            ),
        ),
        StarterTemplate(
            id = "draw_more",
            interest = Interest.ART,
            dreamLabel = "Draw more",
            projectTitle = "Finish one small observational study",
            outcome = "One relaxed leaf/object study completed on paper or tablet (optional private confirmation).",
            milestones = listOf(
                "Warm up shapes" to "Leaf sketch and silhouettes done.",
                "Complete study" to "Finished study confirmed privately.",
            ),
            tasks = listOf(
                TemplateTaskDef(
                    0, "Sketch one leaf or mug", "Sketch", 2, EnergyBand.LOW, WorkContext.OFFLINE,
                    "Private sketch confirmation or note", "Draw just the outer contour", "Try three quick silhouettes.",
                ),
                TemplateTaskDef(
                    0, "Try three silhouettes", "Draw", 10, EnergyBand.MEDIUM, WorkContext.OFFLINE,
                    "Note on which shape reads best", "Draw 2 tiny thumbnail shapes", "Spend 20 min on one calm study.",
                ),
                TemplateTaskDef(
                    1, "Finish a small study", "Finish", 20, EnergyBand.MEDIUM, WorkContext.OFFLINE,
                    "Optional note on lighting or line", "Add simple shading to one silhouette", "Date the page and close.",
                ),
            ),
        ),
        StarterTemplate(
            id = "start_writing",
            interest = Interest.WRITING,
            dreamLabel = "Start writing",
            projectTitle = "Draft one short scene",
            outcome = "One finished short scene or paragraph saved in your own words.",
            milestones = listOf(
                "Find the opening" to "One sentence and brief outline saved.",
                "Draft the scene" to "Finished draft saved or confirmed.",
            ),
            tasks = listOf(
                TemplateTaskDef(
                    0, "Write one honest sentence", "Write", 2, EnergyBand.LOW, WorkContext.PHONE_ONLY,
                    "One sentence draft", "Describe the room right now", "Draft a 3-beat outline.",
                ),
                TemplateTaskDef(
                    0, "Draft a scene outline", "Outline", 10, EnergyBand.MEDIUM, WorkContext.PHONE_ONLY,
                    "Start, turn, ending in 3 lines", "Write just the ending image", "Write the short scene straight through.",
                ),
                TemplateTaskDef(
                    1, "Finish a short scene", "Draft", 20, EnergyBand.HIGH, WorkContext.DESK,
                    "Short scene text or offline note", "Write 5 rough sentences without editing", "Save and close cleanly.",
                ),
            ),
        ),
        StarterTemplate(
            id = "fitness_movement",
            interest = Interest.FITNESS,
            dreamLabel = "Fitness or movement",
            projectTitle = "Build a comfortable movement habit",
            outcome = "One chosen routine completed comfortably at your own pace.",
            milestones = listOf(
                "Pick comfortable options" to "Choice and short break completed.",
                "Complete routine" to "Private completion recorded.",
            ),
            tasks = listOf(
                TemplateTaskDef(
                    0, "Choose one comfortable activity", "Choose", 2, EnergyBand.LOW, WorkContext.PHONE_ONLY,
                    "Chosen activity name", "Pick stretching, walk, or seated mobility", "Take a 5-min movement break.",
                ),
                TemplateTaskDef(
                    0, "Take a suitable movement break", "Move", 5, EnergyBand.LOW, WorkContext.OUTDOOR,
                    "Private completion confirmation", "Stand or roll shoulders for 2 minutes", "Complete your chosen routine.",
                ),
                TemplateTaskDef(
                    1, "Complete a user-selected routine", "Complete", 20, EnergyBand.MEDIUM, WorkContext.OUTDOOR,
                    "Private completion & how it felt", "Do 10 relaxed minutes instead", "Save what felt sustainable.",
                ),
            ),
        ),
        StarterTemplate(
            id = "launch_product",
            interest = Interest.ENTREPRENEURSHIP,
            dreamLabel = "Launch a product",
            projectTitle = "Validate one small user problem",
            outcome = "Clear problem statement, three interview questions, and one low-fidelity experiment.",
            milestones = listOf(
                "Frame the problem" to "Problem statement and questions saved.",
                "Test lightly" to "Low-fidelity experiment noted.",
            ),
            tasks = listOf(
                TemplateTaskDef(
                    0, "Describe one user problem", "Write", 2, EnergyBand.LOW, WorkContext.PHONE_ONLY,
                    "One sentence: who struggles with what", "Write a frustration you noticed today", "Write three interview questions.",
                ),
                TemplateTaskDef(
                    0, "Write three interview questions", "Write", 10, EnergyBand.MEDIUM, WorkContext.PHONE_ONLY,
                    "3 open-ended questions", "Write 1 unbiased question", "Draft a low-fidelity experiment.",
                ),
                TemplateTaskDef(
                    1, "Build a low-fidelity experiment", "Prototype", 40, EnergyBand.HIGH, WorkContext.DESK,
                    "Paper mockup or landing copy note", "Outline the smallest testable promise", "Share with one trusted tester.",
                ),
            ),
        ),
    )

    /** Generic editable templates covering remaining interests (§11). */
    val additionalInterestTemplates: List<StarterTemplate> = listOf(
        genericTemplate("design_ui", Interest.DESIGN, "Practice UI design", "Redesign one calm card", "One improved card sketch with clearer hierarchy."),
        genericTemplate("photo_walk", Interest.PHOTOGRAPHY, "Take better photos", "One light-and-shadow set", "Three thoughtful photos or framing notes."),
        genericTemplate("reading_habit", Interest.READING, "Read more consistently", "Finish one chapter note", "One takeaway saved in your own words."),
        genericTemplate("music_practice", Interest.MUSIC, "Practice music", "One focused motif session", "A tiny rhythm or chord loop practiced."),
        genericTemplate("languages_daily", Interest.LANGUAGES, "Learn a language", "Five usable everyday phrases", "Five phrases spoken or written once."),
        genericTemplate("explore_starter", Interest.EXPLORING, "Try something small", "Discover one small curiosity", "One short note on what felt worth exploring."),
    )

    val allTemplates: List<StarterTemplate> = requiredPaths + additionalInterestTemplates

    private fun genericTemplate(
        id: String,
        interest: Interest,
        dream: String,
        title: String,
        outcome: String,
    ) = StarterTemplate(
        id = id,
        interest = interest,
        dreamLabel = dream,
        projectTitle = title,
        outcome = outcome,
        milestones = listOf(
            "Start tiny" to "First 2-minute step saved.",
            "Finish a small piece" to outcome,
        ),
        tasks = listOf(
            TemplateTaskDef(0, "Pick the smallest focus for today", "Pick", 2, EnergyBand.LOW, WorkContext.PHONE_ONLY, "One short note", "Write 3 words", "Try a 10-minute practice step."),
            TemplateTaskDef(0, "Do one calm 10-minute practice", "Practice", 10, EnergyBand.MEDIUM, WorkContext.OFFLINE, "Short result note", "Stop after 5 minutes if tired", "Finish one small piece."),
            TemplateTaskDef(1, "Complete and review your result", "Review", 20, EnergyBand.MEDIUM, WorkContext.ANY, outcome, "Write one line about what you learned", "Archive or pick one next step."),
        ),
    )

    fun instantiate(template: StarterTemplate, projectId: String, nowEpochMs: Long): Project {
        val milestones = template.milestones.mapIndexed { idx, (title, cond) ->
            Milestone(
                id = "$projectId-m$idx",
                projectId = projectId,
                orderIndex = idx,
                title = title,
                finishCondition = cond,
            )
        }
        val tasks = template.tasks.mapIndexed { idx, t ->
            ProjectTask(
                id = "$projectId-t$idx",
                projectId = projectId,
                milestoneId = "$projectId-m${t.milestoneIndex.coerceIn(0, milestones.lastIndex)}",
                orderIndex = idx,
                title = t.title,
                actionVerb = t.actionVerb,
                minutes = t.minutes,
                energy = t.energy,
                context = t.context,
                expectedOutput = t.expectedOutput,
                smallerOption = t.smallerOption,
                nextStep = t.nextStep,
            )
        }
        return Project(
            id = projectId,
            title = template.projectTitle,
            outcome = template.outcome,
            starterTemplateId = template.id,
            status = ProjectStatus.ACTIVE,
            createdEpochMs = nowEpochMs,
            milestones = milestones,
            tasks = tasks,
        )
    }

    /** Matches free-text dream to the closest starter template or builds a custom editable plan. */
    fun suggestForDream(dreamText: String, projectId: String, nowEpochMs: Long): Project {
        val q = dreamText.trim().lowercase()
        val matched = when {
            q.contains("android") || q.contains("app") || q.contains("code") || q.contains("program") -> requiredPaths[0]
            q.contains("ai") || q.contains("model") || q.contains("ml") || q.contains("classifier") -> requiredPaths[1]
            q.contains("cyber") || q.contains("security") || q.contains("backup") -> requiredPaths[2]
            q.contains("speak") || q.contains("present") || q.contains("talk") -> requiredPaths[3]
            q.contains("draw") || q.contains("art") || q.contains("sketch") -> requiredPaths[4]
            q.contains("writ") || q.contains("story") || q.contains("blog") -> requiredPaths[5]
            q.contains("fit") || q.contains("walk") || q.contains("run") || q.contains("workout") || q.contains("move") -> requiredPaths[6]
            q.contains("product") || q.contains("startup") || q.contains("launch") || q.contains("business") -> requiredPaths[7]
            else -> null
        }
        if (matched != null) {
            return instantiate(matched, projectId, nowEpochMs)
        }
        val cleanTitle = dreamText.trim().ifEmpty { "My next small project" }.take(60)
        return Project(
            id = projectId,
            title = cleanTitle,
            outcome = "One small observable piece finished for \"$cleanTitle\".",
            createdEpochMs = nowEpochMs,
            milestones = listOf(
                Milestone("$projectId-m0", projectId, 0, "Define finished", "Smallest observable result written."),
                Milestone("$projectId-m1", projectId, 1, "Make the first version", "Draft or practice completed."),
            ),
            tasks = listOf(
                ProjectTask(
                    "$projectId-t0", projectId, "$projectId-m0", 0,
                    "Describe what finished looks like", "Write", 2, EnergyBand.LOW, WorkContext.PHONE_ONLY,
                    "One sentence describing the outcome", "Write 5 words", "Make the smallest version.",
                ),
                ProjectTask(
                    "$projectId-t1", projectId, "$projectId-m0", 1,
                    "Outline the smallest version you can make", "Outline", 5, EnergyBand.LOW, WorkContext.PHONE_ONLY,
                    "2–3 concrete steps", "List just the first step", "Spend 20 focused minutes on it.",
                ),
                ProjectTask(
                    "$projectId-t2", projectId, "$projectId-m1", 2,
                    "Complete the first small version", "Create", 20, EnergyBand.MEDIUM, WorkContext.ANY,
                    "Saved output or private completion note", "Work for 5 minutes and stop cleanly", "Review and archive or plan next.",
                ),
            ),
        )
    }

    fun recommendForInterests(interests: Set<Interest>): StarterTemplate {
        val first = interests.firstOrNull() ?: Interest.EXPLORING
        return allTemplates.firstOrNull { it.interest == first } ?: requiredPaths.first()
    }
}

/** Validated task suggestion contract (§13). */
@Serializable
data class TaskDraft(
    val title: String,
    val minutes: Int,
    val energy: String,
    val context: String,
    val action: String,
    val output: String,
    val smallerOption: String,
    val nextStep: String,
)

data class PlannerResponse(
    val drafts: List<TaskDraft>,
    val sourceLabel: String, // "template" vs verified runtime name — never fake AI output
    val isModelGenerated: Boolean,
    val fallbackReason: String? = null,
)

interface TaskPlanner {
    val sourceName: String
    suspend fun suggestTasks(goalOrNotes: String, preferredEnergy: EnergyBand): PlannerResponse
}

/** Strict validator rejecting invalid schemas, bad durations, excessive lengths, or command injection. */
object TaskDraftValidator {
    private val json = Json { ignoreUnknownKeys = false; isLenient = false }
    private val allowedEnergy = setOf("low", "medium", "high")
    private val allowedContext = setOf("phone", "desk", "outdoor", "offline", "any")

    fun parseAndValidate(rawJson: String): Result<TaskDraft> {
        if (rawJson.length > 4_000) {
            return Result.failure(IllegalArgumentException("Draft payload exceeds maximum length."))
        }
        val parsed = runCatching { json.decodeFromString<TaskDraft>(rawJson) }
            .getOrElse { return Result.failure(IllegalArgumentException("Malformed task draft JSON: ${it.message}")) }
        return validate(parsed)
    }

    fun validate(draft: TaskDraft): Result<TaskDraft> {
        if (draft.title.isBlank() || draft.title.length > 80) {
            return Result.failure(IllegalArgumentException("Title must be 1–80 characters."))
        }
        if (draft.minutes !in ALLOWED_TASK_MINUTES) {
            return Result.failure(IllegalArgumentException("Minutes must be one of $ALLOWED_TASK_MINUTES."))
        }
        if (draft.energy.lowercase() !in allowedEnergy) {
            return Result.failure(IllegalArgumentException("Unsupported energy band: ${draft.energy}"))
        }
        if (draft.context.lowercase() !in allowedContext) {
            return Result.failure(IllegalArgumentException("Unsupported context: ${draft.context}"))
        }
        if (draft.action.isBlank() || draft.action.length > 240 ||
            draft.output.isBlank() || draft.output.length > 160 ||
            draft.smallerOption.isBlank() || draft.smallerOption.length > 160 ||
            draft.nextStep.isBlank() || draft.nextStep.length > 160
        ) {
            return Result.failure(IllegalArgumentException("Task draft fields missing or too long."))
        }
        val combined = "${draft.title} ${draft.action} ${draft.output}".lowercase()
        val suspicious = listOf("rm -rf", "adb shell", "su -c", "javascript:", "<script", "grant-permission")
        if (suspicious.any { it in combined }) {
            return Result.failure(IllegalArgumentException("Draft contains disallowed instruction text."))
        }
        return Result.success(draft)
    }
}

/** Always-working offline deterministic template planner. */
class TemplatePlanner : TaskPlanner {
    override val sourceName: String = "Offline templates"

    override suspend fun suggestTasks(goalOrNotes: String, preferredEnergy: EnergyBand): PlannerResponse {
        val project = StarterTemplates.suggestForDream(goalOrNotes, "draft", 0L)
        val drafts = project.tasks.map { t ->
            TaskDraft(
                title = t.title,
                minutes = if (t.minutes in ALLOWED_TASK_MINUTES) t.minutes else 5,
                energy = t.energy.name.lowercase(),
                context = when (t.context) {
                    WorkContext.PHONE_ONLY -> "phone"
                    WorkContext.DESK -> "desk"
                    WorkContext.OUTDOOR -> "outdoor"
                    WorkContext.OFFLINE -> "offline"
                    WorkContext.ANY -> "any"
                },
                action = "${t.actionVerb}: ${t.title}.",
                output = t.expectedOutput,
                smallerOption = t.smallerOption,
                nextStep = t.nextStep,
            )
        }
        return PlannerResponse(
            drafts = drafts,
            sourceLabel = "Offline template",
            isModelGenerated = false,
        )
    }
}

/**
 * Honest unavailable local AI adapter boundary (§13).
 * No multi-gigabyte weights are bundled; falls back safely to [TemplatePlanner]
 * and explicitly reports why no model output was generated.
 */
class UnavailableLocalAiPlanner(
    private val fallback: TemplatePlanner = TemplatePlanner(),
    private val reason: String = "No on-device model is installed. Using offline templates.",
) : TaskPlanner {
    override val sourceName: String = "On-device model (not installed)"

    override suspend fun suggestTasks(goalOrNotes: String, preferredEnergy: EnergyBand): PlannerResponse {
        val template = fallback.suggestTasks(goalOrNotes, preferredEnergy)
        return template.copy(fallbackReason = reason)
    }
}

@Serializable
data class ParsedShareInput(
    val safeUrl: String? = null,
    val plainNotes: String = "",
    val suggestedTitle: String = "",
    val suggestedExperiments: List<String> = emptyList(),
    val flaggedUntrustedContent: Boolean = false,
    val truncated: Boolean = false,
)

/**
 * Safe Watch-to-Build parser (§11, A26).
 * Never fetches URLs, scrapes websites, executes commands, or pretends to know video contents.
 */
object WatchToBuildParser {
    const val MAX_INPUT_CHARS = 8_000
    private val urlRegex = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)
    private val dangerousSchemeRegex = Regex("""\b(javascript|data|file|content|intent|vbscript):""", RegexOption.IGNORE_CASE)

    fun parse(rawText: String?): ParsedShareInput {
        val safeRaw = rawText.orEmpty()
        val truncated = safeRaw.length > MAX_INPUT_CHARS
        val bounded = safeRaw.take(MAX_INPUT_CHARS).trim()
        val hasDangerous = dangerousSchemeRegex.containsMatchIn(bounded) ||
            bounded.contains("<script", ignoreCase = true) ||
            bounded.contains("adb shell", ignoreCase = true)

        val candidateUrl = urlRegex.find(bounded)?.value?.let { rawUrl ->
            runCatching {
                val uri = URI(rawUrl)
                val scheme = uri.scheme?.lowercase()
                if ((scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()) {
                    rawUrl.take(500)
                } else {
                    null
                }
            }.getOrNull()
        }

        val notesWithoutUrl = if (candidateUrl != null) {
            bounded.replace(candidateUrl, "").trim()
        } else {
            bounded
        }

        val lower = notesWithoutUrl.lowercase()
        val experiments = when {
            "classifier" in lower || "fine-tun" in lower || "model" in lower || "prompt" in lower -> listOf(
                "Write five input and output examples",
                "State how you’ll judge one answer",
                "List two mistakes the model should avoid",
            )
            notesWithoutUrl.isNotBlank() -> listOf(
                "Summarize the one idea worth trying in your own words",
                "Write one 2-minute example or checklist",
                "Test one small piece without opening another tutorial",
            )
            else -> listOf(
                "Add a title and one idea you want to try",
                "Pick a 5-minute experiment based on the video",
                "Write one question before watching on a timed pass",
            )
        }

        val suggestedTitle = when {
            notesWithoutUrl.isNotBlank() -> notesWithoutUrl.lineSequence().first().trim().take(60)
            candidateUrl != null -> "Saved link — add one idea"
            else -> "New applied learning note"
        }

        return ParsedShareInput(
            safeUrl = candidateUrl,
            plainNotes = if (hasDangerous) sanitizeUntrustedText(notesWithoutUrl) else notesWithoutUrl,
            suggestedTitle = if (hasDangerous) sanitizeUntrustedText(suggestedTitle) else suggestedTitle,
            suggestedExperiments = experiments,
            flaggedUntrustedContent = hasDangerous,
            truncated = truncated,
        )
    }

    private fun sanitizeUntrustedText(text: String): String =
        text.replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]"), " ").trim()
}
