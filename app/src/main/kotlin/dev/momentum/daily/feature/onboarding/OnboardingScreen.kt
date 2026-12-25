package dev.momentum.daily.feature.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import dev.momentum.daily.R
import dev.momentum.daily.app.AppContainer
import dev.momentum.daily.core.design.KiteCompanion
import dev.momentum.daily.core.design.KitePose
import dev.momentum.daily.core.design.MomentumPanel
import dev.momentum.daily.core.design.MomentumPrimaryButton
import dev.momentum.daily.core.design.MomentumSecondaryButton
import dev.momentum.daily.core.design.MomentumTheme
import dev.momentum.daily.core.design.SkyBackdrop
import dev.momentum.daily.core.design.SkyMood
import dev.momentum.daily.core.platform.LaunchableAppInfo
import dev.momentum.daily.core.platform.PlatformDisclosures
import dev.momentum.daily.core.platform.ReminderCoordinator
import dev.momentum.daily.domain.ActivityCategory
import dev.momentum.daily.domain.AppGroupRule
import dev.momentum.daily.domain.DefaultAlternatives
import dev.momentum.daily.domain.Interest
import dev.momentum.daily.domain.StarterTemplates
import dev.momentum.daily.domain.TriggerType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * First 90 seconds (§03):
 * Steps 0..3: 4 swipeable story screens (with Practice Mode — zero XP/streak/wallet side effects!).
 * Steps 4..11: 8-step personal setup (Interests, Dream, Triggers, Rest menu, Apps & limits,
 * Real Daily Action Save, Widget invite, Permissions in context).
 * Fast path: Skip to setup → choose goal → save first action offline with zero permissions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    container: AppContainer,
    initialStep: Int,
    reopenedFromSettings: Boolean = false,
    onFinish: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val totalSteps = 12
    val pagerState = rememberPagerState(initialPage = initialStep.coerceIn(0, totalSteps - 1)) { totalSteps }

    // Persist step progress safely across interruption/rotation.
    LaunchedEffect(pagerState.currentPage) {
        if (!reopenedFromSettings) {
            container.repository.updatePreferences { it.copy(onboardingStep = pagerState.currentPage) }
        }
    }

    // Personal setup state
    var selectedInterests by remember { mutableStateOf(setOf<Interest>()) }
    var dreamText by remember { mutableStateOf("") }
    var createdProjectId by remember { mutableStateOf<String?>(null) }
    var createdTaskTitle by remember { mutableStateOf("Name the main button") }
    var createdTaskId by remember { mutableStateOf<String?>(null) }
    var selectedTriggers by remember { mutableStateOf(setOf<TriggerType>()) }
    var triggersSkipped by remember { mutableStateOf(false) }
    var pinnedRests by remember { mutableStateOf(setOf("quiet_eye_rest", "screen_free_break_5")) }
    var excludedRests by remember { mutableStateOf(setOf<String>()) }

    // Apps & limits setup
    var appSearch by remember { mutableStateOf("") }
    var availableApps by remember { mutableStateOf<List<LaunchableAppInfo>>(emptyList()) }
    var selectedPackages by remember { mutableStateOf(setOf<String>()) }
    var groupLabel by remember { mutableStateOf("Entertainment") }
    var groupConfirmed by remember { mutableStateOf(false) }

    // Daily action state
    var firstActionDraft by remember { mutableStateOf("") }
    var firstActionError by remember { mutableStateOf<String?>(null) }
    var firstActionSaved by remember { mutableStateOf(false) }
    var firstActionSaving by remember { mutableStateOf(false) }

    // Dialog states
    var showGraceDialog by remember { mutableStateOf(false) }
    var showUsageDisclosure by remember { mutableStateOf(false) }
    var showA11yDisclosure by remember { mutableStateOf(false) }
    var pinFeedback by remember { mutableStateOf<String?>(null) }

    val context = androidx.compose.ui.platform.LocalContext.current

    val notifPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        scope.launch {
            container.repository.updatePreferences { it.copy(dailyReminderEnabled = granted) }
            ReminderCoordinator.scheduleDailyReminderCheck(context, 19, 30, enabled = granted)
            container.refreshConsentsAndCapabilities()
        }
    }

    LaunchedEffect(pagerState.currentPage, appSearch) {
        if (pagerState.currentPage == 8) {
            availableApps = container.appCatalog.loadEligibleApps(appSearch)
        }
    }

    fun finishOnboarding() {
        scope.launch {
            container.repository.updatePreferences {
                it.copy(
                    onboardingCompleted = true,
                    onboardingStep = 0,
                    selectedInterests = selectedInterests,
                    selectedTriggers = selectedTriggers,
                    triggersSkipped = triggersSkipped,
                    pinnedAlternativeIds = pinnedRests,
                    excludedAlternativeIds = excludedRests,
                )
            }
            if (groupConfirmed && selectedPackages.isNotEmpty()) {
                container.repository.upsertAppGroup(
                    AppGroupRule(
                        id = "grp-${UUID.randomUUID()}",
                        label = groupLabel.trim().ifEmpty { "Entertainment" },
                        packageNames = selectedPackages,
                        defaultBreakSeconds = 300,
                        enabled = true,
                    ),
                )
            }
            onFinish()
        }
    }

    if (showGraceDialog) {
        AlertDialog(
            onDismissRequest = { showGraceDialog = false },
            title = { Text("How grace days work") },
            text = {
                Text(
                    "Your first earned day gives you one free grace credit (max balance: 1). " +
                        "If you miss one closed day while a streak is active, that credit keeps your count safe " +
                        "without marking it as work. Earn 7 more distinct days to replenish it. " +
                        "No purchases, no ads, and you can turn automatic grace off anytime.",
                )
            },
            confirmButton = {
                TextButton(onClick = { showGraceDialog = false }) { Text("Got it") }
            },
        )
    }

    if (showUsageDisclosure) {
        AlertDialog(
            onDismissRequest = { showUsageDisclosure = false },
            title = { Text("Usage insights") },
            text = { Text(PlatformDisclosures.USAGE_INSIGHTS) },
            confirmButton = {
                TextButton(onClick = {
                    showUsageDisclosure = false
                    scope.launch {
                        container.repository.updatePreferences { it.copy(usageConsentVersion = PlatformDisclosures.CONSENT_VERSION) }
                        container.refreshConsentsAndCapabilities()
                        container.signalSource.openUsageAccessSettings(context)
                    }
                }) { Text("Open settings") }
            },
            dismissButton = {
                TextButton(onClick = { showUsageDisclosure = false }) { Text("Not now") }
            },
        )
    }

    if (showA11yDisclosure) {
        AlertDialog(
            onDismissRequest = { showA11yDisclosure = false },
            title = { Text("Optional pause assistance") },
            text = { Text(PlatformDisclosures.LIVE_ASSISTANCE) },
            confirmButton = {
                TextButton(onClick = {
                    showA11yDisclosure = false
                    scope.launch {
                        container.repository.updatePreferences { it.copy(accessibilityConsentVersion = PlatformDisclosures.CONSENT_VERSION) }
                        container.refreshConsentsAndCapabilities()
                        container.signalSource.openAccessibilitySettings(context)
                    }
                }) { Text("Open settings") }
            },
            dismissButton = {
                TextButton(onClick = { showA11yDisclosure = false }) { Text("Not now") }
            },
        )
    }

    val onboardingMood = when (pagerState.currentPage) {
        2 -> SkyMood.REST
        3 -> SkyMood.CELEBRATION
        9 -> if (firstActionSaved) SkyMood.CELEBRATION else SkyMood.MORNING
        else -> SkyMood.MORNING
    }
    SkyBackdrop(mood = onboardingMood) {
        Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            // Top bar: Back, morphing capsule progress pills, Skip
            Box(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                if (pagerState.currentPage > 0) {
                    IconButton(
                        onClick = { scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) } },
                        modifier = Modifier.align(Alignment.CenterStart),
                    ) {
                        Icon(painterResource(R.drawable.ic_back), contentDescription = "Back")
                    }
                }
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val isStory = pagerState.currentPage < 4
                    val dotCount = if (isStory) 4 else 8
                    val dotActive = if (isStory) pagerState.currentPage else pagerState.currentPage - 4
                    repeat(dotCount) { idx ->
                        val active = idx == dotActive
                        val pillWidth by animateDpAsState(
                            targetValue = if (active) 24.dp else 7.dp,
                            animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
                            label = "onboardPill",
                        )
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 3.dp)
                                .width(pillWidth)
                                .height(7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.primary, MomentumTheme.extras.primaryBright))
                                    else Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.outline, MaterialTheme.colorScheme.outline)),
                                ),
                        )
                    }
                }
                if (pagerState.currentPage < 4) {
                    TextButton(
                        onClick = { scope.launch { pagerState.animateScrollToPage(5) } },
                        modifier = Modifier.align(Alignment.CenterEnd),
                    ) {
                        Text("Skip")
                    }
                } else {
                    TextButton(
                        onClick = { finishOnboarding() },
                        modifier = Modifier.align(Alignment.CenterEnd),
                    ) {
                        Text(if (reopenedFromSettings) "Done" else "Skip")
                    }
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                userScrollEnabled = true,
            ) { page ->
                val scroll = rememberScrollState()
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scroll)
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (page) {
                        0 -> StoryOne { scope.launch { pagerState.animateScrollToPage(1) } }
                        1 -> StoryTwo { scope.launch { pagerState.animateScrollToPage(2) } }
                        2 -> StoryThree { scope.launch { pagerState.animateScrollToPage(3) } }
                        3 -> StoryFour(
                            onExplainGrace = { showGraceDialog = true },
                            onNext = { scope.launch { pagerState.animateScrollToPage(4) } },
                        )
                        4 -> {
                            Text("What do you lose track of time doing in a good way?", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                            Text("Pick as many as fit. We’ll suggest a tiny starting project right away.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Interest.entries.forEach { interest ->
                                    FilterChip(
                                        selected = interest in selectedInterests,
                                        onClick = {
                                            selectedInterests = if (interest in selectedInterests) selectedInterests - interest else selectedInterests + interest
                                        },
                                        label = { Text(interest.label) },
                                    )
                                }
                            }
                            if (selectedInterests.isNotEmpty()) {
                                val rec = StarterTemplates.recommendForInterests(selectedInterests)
                                MomentumPanel {
                                    Column(Modifier.padding(16.dp)) {
                                        Text("Suggested starting project", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                        Text(rec.projectTitle, style = MaterialTheme.typography.titleMedium)
                                        Text(rec.outcome, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            MomentumPrimaryButton("Next", modifier = Modifier.fillMaxWidth(), onClick = {
                                scope.launch { pagerState.animateScrollToPage(5) }
                            })
                        }
                        5 -> {
                            Text("What would you like to make or get better at?", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                            Text("No forced deadline. Pick an example, type your own, or skip.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedTextField(
                                value = dreamText,
                                onValueChange = { dreamText = it },
                                label = { Text("Your dream or goal") },
                                placeholder = { Text("e.g., Learn Android") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )
                            val preview = StarterTemplates.suggestForDream(dreamText.ifBlank { "Build an Android study app" }, "preview", 0L)
                            MomentumPanel {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Editable small project", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    Text(preview.title, style = MaterialTheme.typography.titleMedium)
                                    Text("First 2-min step: ${preview.nextTask?.title ?: "Name your first step"}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                StarterTemplates.requiredPaths.forEach { t ->
                                    FilterChip(
                                        selected = dreamText.equals(t.dreamLabel, ignoreCase = true),
                                        onClick = { dreamText = t.dreamLabel },
                                        label = { Text(t.dreamLabel) },
                                    )
                                }
                            }
                            MomentumPrimaryButton("Keep this project & continue", modifier = Modifier.fillMaxWidth(), onClick = {
                                scope.launch {
                                    if (!reopenedFromSettings) {
                                        val proj = StarterTemplates.suggestForDream(
                                            dreamText.ifBlank { "Build an Android study app" },
                                            "proj-${UUID.randomUUID()}",
                                            container.clock.now().toEpochMilli(),
                                        )
                                        container.repository.createProject(proj, makeActive = true)
                                        createdProjectId = proj.id
                                        createdTaskTitle = proj.nextTask?.title ?: "Name your first step"
                                        createdTaskId = proj.nextTask?.id
                                    }
                                    pagerState.animateScrollToPage(6)
                                }
                            })
                            TextButton(onClick = { scope.launch { pagerState.animateScrollToPage(6) } }) { Text("Skip for now") }
                        }
                        6 -> {
                            Text("What usually pulls you into scrolling?", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                            Text("Optional. Knowing common triggers helps Momentum offer gentler exits without guessing your mood.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                TriggerType.entries.forEach { tr ->
                                    FilterChip(
                                        selected = tr in selectedTriggers,
                                        onClick = {
                                            triggersSkipped = false
                                            selectedTriggers = if (tr in selectedTriggers) selectedTriggers - tr else selectedTriggers + tr
                                        },
                                        label = { Text(tr.label) },
                                    )
                                }
                            }
                            MomentumPrimaryButton("Next", modifier = Modifier.fillMaxWidth(), onClick = { scope.launch { pagerState.animateScrollToPage(7) } })
                            TextButton(onClick = {
                                triggersSkipped = true
                                selectedTriggers = emptySet()
                                scope.launch { pagerState.animateScrollToPage(7) }
                            }) { Text("Prefer not to say") }
                        }
                        7 -> {
                            Text("Your rest menu", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                            Text("Pin up to two low-effort breaks, or exclude options you can’t or don’t want to do. Rest always counts.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            DefaultAlternatives.catalog.take(8).forEach { alt ->
                                val pinned = alt.id in pinnedRests
                                val excluded = alt.id in excludedRests
                                MomentumPanel {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(alt.title, style = MaterialTheme.typography.titleMedium)
                                            val tags = buildList {
                                                if (alt.isSeatedAccessible) add("seated")
                                                if (alt.isSilent) add("silent")
                                                if (alt.isScreenFree) add("screen-free")
                                            }.joinToString(" · ")
                                            Text("${alt.minutes} min · $tags", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        FilterChip(
                                            selected = pinned && !excluded,
                                            onClick = {
                                                excludedRests = excludedRests - alt.id
                                                pinnedRests = if (pinned) pinnedRests - alt.id else (pinnedRests + alt.id).take(2).toSet()
                                            },
                                            label = { Text(if (pinned) "Pinned" else "Pin") },
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        FilterChip(
                                            selected = excluded,
                                            onClick = {
                                                pinnedRests = pinnedRests - alt.id
                                                excludedRests = if (excluded) excludedRests - alt.id else excludedRests + alt.id
                                            },
                                            label = { Text(if (excluded) "Excluded" else "Hide") },
                                        )
                                    }
                                }
                            }
                            MomentumPrimaryButton("Next", modifier = Modifier.fillMaxWidth(), onClick = { scope.launch { pagerState.animateScrollToPage(8) } })
                        }
                        8 -> {
                            Text("Apps & shared breaks", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                            Text("Pick apps to share a 5-minute break, or keep manual mode and skip protection entirely. Nothing turns on without your confirmation.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedTextField(
                                value = groupLabel,
                                onValueChange = { groupLabel = it },
                                label = { Text("Group label") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )
                            OutlinedTextField(
                                value = appSearch,
                                onValueChange = { appSearch = it },
                                label = { Text("Search installed apps") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )
                            availableApps.take(12).forEach { app ->
                                val checked = app.packageName in selectedPackages
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MomentumTheme.extras.elevatedCard,
                                    border = BorderStroke(1.dp, MomentumTheme.extras.subtleBorder),
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        selectedPackages = if (checked) selectedPackages - app.packageName else selectedPackages + app.packageName
                                    },
                                ) {
                                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        app.icon?.let { d ->
                                            val bmp = remember(app.packageName) { d.toBitmap(72, 72).asImageBitmap() }
                                            Image(bmp, contentDescription = null, modifier = Modifier.size(32.dp))
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Text(app.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                        Checkbox(checked = checked, onCheckedChange = {
                                            selectedPackages = if (checked) selectedPackages - app.packageName else selectedPackages + app.packageName
                                        })
                                    }
                                }
                            }
                            if (selectedPackages.isNotEmpty()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = groupConfirmed, onCheckedChange = { groupConfirmed = it })
                                    Text("Confirm 5-min shared break for ${selectedPackages.size} selected app(s)", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            MomentumPrimaryButton("Continue", modifier = Modifier.fillMaxWidth(), onClick = { scope.launch { pagerState.animateScrollToPage(9) } })
                            TextButton(onClick = {
                                groupConfirmed = false
                                selectedPackages = emptySet()
                                scope.launch { pagerState.animateScrollToPage(9) }
                            }) { Text("Use manual mode for now") }
                        }
                        9 -> {
                            Text("Your first 2-minute step", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                            Text(createdTaskTitle, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                            Text("Write a real short output below. Unlike the story screens, saving this records Day 1 atomically.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            KiteCompanion(
                                pose = if (firstActionSaved) KitePose.PROUD_EARNED else KitePose.PEEKING_NEW,
                                size = 96.dp,
                                celebrateTriggerKey = if (firstActionSaved) "onboarding-win" else null,
                            )
                            OutlinedTextField(
                                value = firstActionDraft,
                                onValueChange = {
                                    firstActionDraft = it
                                    firstActionError = null
                                },
                                label = { Text("Your short result") },
                                placeholder = { Text("e.g., Start a 5-minute quiz") },
                                modifier = Modifier.fillMaxWidth(),
                                isError = firstActionError != null,
                                supportingText = firstActionError?.let { { Text(it) } },
                            )
                            if (firstActionSaved) {
                                MomentumPanel {
                                    Text(
                                        "Day 1 saved! Your first streak day and project step are recorded.",
                                        modifier = Modifier.padding(16.dp),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MomentumTheme.extras.success,
                                    )
                                }
                                MomentumPrimaryButton("Next", modifier = Modifier.fillMaxWidth(), onClick = { scope.launch { pagerState.animateScrollToPage(10) } })
                            } else {
                                MomentumPrimaryButton(
                                    text = if (firstActionSaving) "Saving..." else "Save first win",
                                    enabled = !firstActionSaving,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        if (firstActionDraft.trim().isEmpty()) {
                                            firstActionError = "Write one short result before saving."
                                            return@MomentumPrimaryButton
                                        }
                                        firstActionSaving = true
                                        scope.launch {
                                            val res = container.repository.completeAction(
                                                occurrenceId = "first-win-${createdTaskId ?: "starter"}",
                                                category = ActivityCategory.TASK_OUTPUT,
                                                title = createdTaskTitle,
                                                outputText = firstActionDraft,
                                                explicitConfirmation = true,
                                                projectId = createdProjectId,
                                                taskId = createdTaskId,
                                            )
                                            firstActionSaving = false
                                            res.onSuccess {
                                                firstActionSaved = true
                                            }.onFailure {
                                                firstActionError = it.message
                                            }
                                        }
                                    },
                                )
                                TextButton(onClick = { scope.launch { pagerState.animateScrollToPage(10) } }) { Text("Later") }
                            }
                        }
                        10 -> {
                            Text("Start tomorrow from your home screen", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                            Text("Pin Momentum’s widget so Kite and your next tiny step stay one tap away.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MomentumPanel {
                                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                                    KiteCompanion(pose = if (firstActionSaved) KitePose.PROUD_EARNED else KitePose.CURIOUS_MORNING, size = 68.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(if (firstActionSaved) "1 day · Done today" else "0 days · Start day one", style = MaterialTheme.typography.titleMedium)
                                        Text(createdTaskTitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            MomentumPrimaryButton("Add widget", modifier = Modifier.fillMaxWidth(), onClick = {
                                scope.launch {
                                    val sent = container.requestPinDefaultWidget()
                                    pinFeedback = if (sent) {
                                        "Pin prompt sent to your launcher."
                                    } else {
                                        "Your launcher didn’t accept automatic pinning. Long-press your home screen → Widgets → Momentum."
                                    }
                                }
                            })
                            pinFeedback?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            MomentumSecondaryButton("Continue", modifier = Modifier.fillMaxWidth(), onClick = { scope.launch { pagerState.animateScrollToPage(11) } })
                        }
                        11 -> {
                            Text("Optional permissions", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                            Text("Everything core works offline with zero permissions. Turn on only what helps you.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MomentumPanel {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Daily reminder", style = MaterialTheme.typography.titleMedium)
                                    Text(PlatformDisclosures.REMINDERS, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    TextButton(onClick = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            scope.launch {
                                                container.repository.updatePreferences { it.copy(dailyReminderEnabled = true) }
                                                ReminderCoordinator.scheduleDailyReminderCheck(context, 19, 30, true)
                                            }
                                        }
                                    }) { Text("Enable gentle reminder") }
                                }
                            }
                            if (container.signalSource.capabilities.value.supportsUsageInsights) {
                                MomentumPanel {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("Usage insights", style = MaterialTheme.typography.titleMedium)
                                        Text(PlatformDisclosures.USAGE_INSIGHTS, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        TextButton(onClick = { showUsageDisclosure = true }) { Text("Review & allow") }
                                    }
                                }
                            }
                            if (container.signalSource.capabilities.value.supportsAssistedPause) {
                                MomentumPanel {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("Assisted pause", style = MaterialTheme.typography.titleMedium)
                                        Text(PlatformDisclosures.LIVE_ASSISTANCE, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        TextButton(onClick = { showA11yDisclosure = true }) { Text("Review & enable") }
                                    }
                                }
                            }
                            MomentumPrimaryButton("Go to Today", modifier = Modifier.fillMaxWidth(), onClick = { finishOnboarding() })
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun StoryOne(onNext: () -> Unit) {
    val reduceMotion = MomentumTheme.reduceMotion
    val extras = MomentumTheme.extras
    var frame by remember { mutableIntStateOf(if (reduceMotion) 2 else 0) }
    val times = listOf("7:00", "7:05", "7:26")
    val captions = listOf("Just opening for a minute", "Break time reached", "21 minutes slipped past")
    LaunchedEffect(reduceMotion) {
        if (!reduceMotion) {
            delay(750)
            frame = 1
            delay(850)
            frame = 2
        }
    }
    val infinite = rememberInfiniteTransition(label = "storyOneFeed")
    val scrollShiftState = infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2_800, easing = LinearEasing), RepeatMode.Restart),
        label = "feedScroll",
    )
    val clockPulseState = infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing), RepeatMode.Reverse),
        label = "clockPulse",
    )
    val clockBg by animateColorAsState(
        targetValue = if (frame == 2) extras.starGold else MaterialTheme.colorScheme.surfaceVariant,
        animationSpec = tween(420),
        label = "clockBg",
    )

    Text("You wanted five minutes.", style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() })
    MomentumPanel(tintColor = if (frame == 2) extras.starGold else MaterialTheme.colorScheme.primary) {
        Column(
            Modifier.fillMaxWidth().padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            KiteCompanion(pose = KitePose.CURIOUS_MORNING, size = 122.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                // Animated mini scrolling phone tile
                Box(
                    modifier = Modifier
                        .size(56.dp, 72.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.graphicsLayer {
                            translationY = -(if (reduceMotion) 0f else scrollShiftState.value) * 14.dp.toPx()
                        },
                    ) {
                        repeat(5) { idx ->
                            Box(
                                Modifier
                                    .size(38.dp, 12.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(
                                        if (idx % 2 == 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                        else extras.restBright.copy(alpha = 0.45f),
                                    ),
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            val sc = if (reduceMotion || frame < 2) 1f else clockPulseState.value
                            scaleX = sc
                            scaleY = sc
                        }
                        .then(
                            if (frame == 2) Modifier.shadow(12.dp, RoundedCornerShape(16.dp), ambientColor = extras.starGold, spotColor = extras.starGold)
                            else Modifier,
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .background(clockBg)
                        .border(1.dp, if (frame == 2) Color.White.copy(alpha = 0.6f) else extras.subtleBorder, RoundedCornerShape(16.dp)),
                ) {
                    AnimatedContent(
                        targetState = times[frame],
                        transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(180)) },
                        label = "timeText",
                    ) { t ->
                        Text(
                            t,
                            style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = if (frame == 2) extras.starInk else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(56.dp, 72.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("▷", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
            AnimatedContent(
                targetState = if (reduceMotion) "Frames: 7:00 → 7:05 → 7:26" else captions[frame],
                transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) },
                label = "storyOneCap",
            ) { cap ->
                Text(cap, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Text("A short break can turn into a long scroll. It’s easy to lose track of time when there’s always something else to watch.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    MomentumPrimaryButton("Show me how it happens", modifier = Modifier.fillMaxWidth(), onClick = onNext)
}

@Composable
private fun StoryTwo(onNext: () -> Unit) {
    val extras = MomentumTheme.extras
    val reduceMotion = MomentumTheme.reduceMotion
    var photoMins by remember { mutableIntStateOf(3) }
    var videoMins by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    Text("The timer follows your break.", style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() })
    MomentumPanel(tintColor = MaterialTheme.colorScheme.primary) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                repeat(5) { idx ->
                    val fill = when {
                        idx < photoMins -> 1f
                        idx < photoMins + videoMins -> 1f
                        else -> 0f
                    }
                    val fillAnim by animateFloatAsState(
                        targetValue = fill,
                        animationSpec = if (reduceMotion) tween(0) else spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
                        label = "segFill",
                    )
                    val isPhoto = idx < photoMins
                    val isVideo = !isPhoto && idx < photoMins + videoMins
                    Box(
                        Modifier
                            .weight(1f)
                            .height(28.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        if (fillAnim > 0f) {
                            Box(
                                Modifier
                                    .fillMaxWidth(fillAnim.coerceIn(0f, 1f))
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isVideo) Brush.horizontalGradient(listOf(extras.starGold, extras.starGoldBright))
                                        else Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.primary, extras.primaryBright)),
                                    ),
                            )
                        }
                    }
                }
            }
            AnimatedContent(
                targetState = "$photoMins min + $videoMins min = ${photoMins + videoMins} min of one break",
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                label = "breakSum",
            ) { txt ->
                Text(txt, style = MaterialTheme.typography.titleMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(11.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                    Text("Photo app", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(11.dp).clip(CircleShape).background(extras.starGold))
                    Text("Video app", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                MomentumSecondaryButton("Tap video (+2m)", onClick = { videoMins = 2 }, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    scope.launch {
                        photoMins = 0; videoMins = 0
                        delay(320); photoMins = 3
                        delay(420); videoMins = 2
                    }
                }) { Text("Replay") }
            }
        }
    }
    Text("Pick the apps that pull you in. Switch between them and the same timer keeps counting. When time’s up, you get a chance to choose again.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    MomentumPrimaryButton("Next", modifier = Modifier.fillMaxWidth(), onClick = onNext)
}

@Composable
private fun StoryThree(onNext: () -> Unit) {
    val extras = MomentumTheme.extras
    var selected by remember { mutableStateOf<String?>(null) }
    Text("What do you need right now?", style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() })
    Text("Practice — no streak, XP, wallet, or usage data is changed here.", style = MaterialTheme.typography.labelMedium, color = extras.restAccent)
    val options = listOf(
        Triple("I need rest", "Preview: 2-minute quiet window break. No task required.", extras.restAccent),
        Triple("I’m curious", "Preview: Try one tiny puzzle or prediction instead of scrolling.", MaterialTheme.colorScheme.primary),
        Triple("I have a reason to open it", "Preview: Start a deliberate 5-minute timed pass.", extras.starGold),
    )
    options.forEach { (title, preview, accent) ->
        val isSelected = selected == title
        MomentumPanel(
            tintColor = if (isSelected) accent else null,
            borderColor = if (isSelected) accent else null,
            modifier = Modifier.clickable { selected = title },
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(accent))
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface,
                    )
                }
                AnimatedContent(targetState = isSelected, label = "practice") { show ->
                    if (show) {
                        Text(preview, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp, start = 20.dp))
                    }
                }
            }
        }
    }
    Text("Sometimes you need a break. Sometimes you want to start something. Both are okay.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    MomentumPrimaryButton("Continue", modifier = Modifier.fillMaxWidth(), useRestAccent = true, onClick = onNext)
}

@Composable
private fun StoryFour(onExplainGrace: () -> Unit, onNext: () -> Unit) {
    val extras = MomentumTheme.extras
    val reduceMotion = MomentumTheme.reduceMotion
    var litUpTo by remember { mutableIntStateOf(if (reduceMotion) 7 else 3) }
    LaunchedEffect(reduceMotion) {
        if (!reduceMotion) {
            delay(300); litUpTo = 4
            delay(260); litUpTo = 5
            delay(260); litUpTo = 6
            delay(260); litUpTo = 7
        }
    }
    Text("One small win keeps your streak going.", style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() })
    MomentumPanel(tintColor = extras.starGold, borderColor = extras.starGold.copy(alpha = 0.55f)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                KiteCompanion(pose = KitePose.PROUD_EARNED, size = 94.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Example: “Start a 5-min quiz”", style = MaterialTheme.typography.titleMedium)
                    Text("★ Today lit on your home-screen widget", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEachIndexed { idx, label ->
                    val earned = idx in 4 until litUpTo
                    val scale by animateFloatAsState(
                        targetValue = if (earned) 1.08f else 1f,
                        animationSpec = if (reduceMotion) tween(0) else spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium),
                        label = "s4Star",
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .graphicsLayer { scaleX = scale; scaleY = scale }
                                .then(
                                    if (earned) Modifier.shadow(6.dp, CircleShape, ambientColor = extras.starGold, spotColor = extras.starGold)
                                    else Modifier,
                                )
                                .clip(CircleShape)
                                .background(
                                    if (earned) Brush.verticalGradient(listOf(extras.starGoldBright, extras.starGold))
                                    else Brush.verticalGradient(listOf(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.surfaceVariant)),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(if (earned) "★" else "·", color = if (earned) extras.starInk else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
    Text("Finish one small action a day. Opening the app alone doesn’t count. Miss a day and your projects and rewards are still here.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    TextButton(onClick = onExplainGrace) { Text("How grace days work") }
    MomentumPrimaryButton("Choose my first step", modifier = Modifier.fillMaxWidth(), onClick = onNext)
}
