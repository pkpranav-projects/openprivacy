package dev.momentum.daily.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import dev.momentum.daily.R
import dev.momentum.daily.core.design.DockDestination
import dev.momentum.daily.core.design.MomentumAppTheme
import dev.momentum.daily.core.design.MomentumBottomDock
import dev.momentum.daily.core.design.MomentumTheme
import dev.momentum.daily.core.design.SkyBackdrop
import dev.momentum.daily.core.design.SkyMood
import dev.momentum.daily.domain.IntentValidator
import dev.momentum.daily.domain.UserPreferences
import dev.momentum.daily.feature.focus.FocusScreen
import dev.momentum.daily.feature.onboarding.OnboardingScreen
import dev.momentum.daily.feature.progress.ProgressScreen
import dev.momentum.daily.feature.projects.ProjectsScreen
import dev.momentum.daily.feature.settings.SettingsScreen
import dev.momentum.daily.feature.today.TodayScreen
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object TodayKey : NavKey
@Serializable data object ProjectsKey : NavKey
@Serializable data object FocusKey : NavKey
@Serializable data object ProgressKey : NavKey
@Serializable data object SettingsKey : NavKey
@Serializable data object DiagnosticsKey : NavKey
@Serializable data object TutorialKey : NavKey

class MainActivity : ComponentActivity() {

    private var pendingRoute by mutableStateOf<String?>(null)
    private var pendingSharedText by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeIntent(intent)

        val app = application as MomentumApplication
        var prefsLoaded by mutableStateOf(false)
        splashScreen.setKeepOnScreenCondition { !prefsLoaded }

        setContent {
            val prefsOrNull by app.container.repository.preferences.collectAsStateWithLifecycle(
                initialValue = null,
            )
            if (prefsOrNull != null) {
                prefsLoaded = true
            }
            val prefs = prefsOrNull ?: return@setContent
            MomentumAppTheme(
                appearanceMode = prefs.appearanceMode,
                inAppReduceMotion = prefs.reduceMotion,
            ) {
                if (!prefs.onboardingCompleted && pendingSharedText == null) {
                    OnboardingScreen(
                        container = app.container,
                        initialStep = prefs.onboardingStep,
                        onFinish = { /* StateFlow flips automatically when onboardingCompleted saves */ },
                    )
                } else {
                    MomentumScaffold(
                        container = app.container,
                        deepLinkRoute = pendingRoute,
                        onDeepLinkConsumed = { pendingRoute = null },
                        sharedText = pendingSharedText,
                        onSharedTextConsumed = { pendingSharedText = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        val app = application as? MomentumApplication ?: return
        lifecycleScope.launch {
            app.container.refreshConsentsAndCapabilities()
            app.container.repository.reconcileCalendarAndStreak()
        }
    }

    private fun consumeIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!shared.isNullOrBlank()) {
                pendingSharedText = shared.take(8_000)
                pendingRoute = "projects"
            }
            return
        }
        val rawRoute = intent.getStringExtra("momentum_route")
        if (rawRoute != null) {
            // Strictly sanitize external intents: navigation only, never mint rewards/credits (A35).
            pendingRoute = IntentValidator.sanitizeRoute(rawRoute)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MomentumScaffold(
    container: AppContainer,
    deepLinkRoute: String?,
    onDeepLinkConsumed: () -> Unit,
    sharedText: String?,
    onSharedTextConsumed: () -> Unit,
) {
    val backStack = rememberNavBackStack(TodayKey)
    var openBreakInitially by remember { mutableStateOf(false) }
    var focusInBreakMode by remember { mutableStateOf(false) }
    var openTaskSheetInitially by remember { mutableStateOf(false) }

    LaunchedEffect(deepLinkRoute) {
        when (deepLinkRoute) {
            "focus" -> {
                openBreakInitially = false
                backStack.add(FocusKey)
                onDeepLinkConsumed()
            }
            "break_choice" -> {
                openBreakInitially = true
                backStack.add(FocusKey)
                onDeepLinkConsumed()
            }
            "next_action" -> {
                openTaskSheetInitially = true
                backStack.add(TodayKey)
                onDeepLinkConsumed()
            }
            "projects" -> {
                backStack.add(ProjectsKey)
                onDeepLinkConsumed()
            }
            "settings" -> {
                backStack.add(SettingsKey)
                onDeepLinkConsumed()
            }
            "progress", "milestone" -> {
                backStack.add(ProgressKey)
                onDeepLinkConsumed()
            }
            "today", "today_win", "grace_info" -> {
                onDeepLinkConsumed()
            }
        }
    }

    val currentKey = backStack.lastOrNull() ?: TodayKey
    val showChrome = currentKey !is SettingsKey && currentKey !is DiagnosticsKey && currentKey !is TutorialKey
    val streak by container.repository.streakProjection.collectAsStateWithLifecycle(initialValue = dev.momentum.daily.domain.StreakProjection())
    val reduceMotion = MomentumTheme.reduceMotion
    val extras = MomentumTheme.extras

    val skyMood = when {
        currentKey is FocusKey && focusInBreakMode -> SkyMood.REST
        currentKey is FocusKey -> SkyMood.FOCUS
        currentKey is TodayKey && streak.earnedToday -> SkyMood.CELEBRATION
        currentKey is ProgressKey && streak.currentStreak >= 1 -> SkyMood.CELEBRATION
        else -> SkyMood.DAYLIGHT
    }

    val dockItems = remember {
        listOf(
            DockDestination("today", "Today", R.drawable.ic_nav_today),
            DockDestination("projects", "Projects", R.drawable.ic_nav_projects),
            DockDestination("focus", "Focus", R.drawable.ic_nav_focus),
            DockDestination("progress", "Progress", R.drawable.ic_nav_progress),
        )
    }
    val selectedDockId = when (currentKey) {
        is ProjectsKey -> "projects"
        is FocusKey -> "focus"
        is ProgressKey -> "progress"
        else -> "today"
    }

    SkyBackdrop(mood = skyMood) {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            topBar = {
                if (showChrome) {
                    TopAppBar(
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, extras.starGold))),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("Momentum", style = MaterialTheme.typography.titleLarge)
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent,
                            scrolledContainerColor = Color.Transparent,
                        ),
                        actions = {
                            IconButton(
                                onClick = { backStack.add(SettingsKey) },
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(extras.elevatedCard.copy(alpha = 0.72f))
                                    .border(1.dp, extras.subtleBorder.copy(alpha = 0.7f), CircleShape),
                            ) {
                                Icon(
                                    painterResource(R.drawable.ic_settings),
                                    contentDescription = "Settings",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        },
                    )
                }
            },
            bottomBar = {
                if (showChrome) {
                    MomentumBottomDock(
                        items = dockItems,
                        selectedId = selectedDockId,
                        onSelect = { id ->
                            when (id) {
                                "today" -> { backStack.clear(); backStack.add(TodayKey) }
                                "projects" -> { backStack.clear(); backStack.add(ProjectsKey) }
                                "focus" -> { openBreakInitially = false; backStack.clear(); backStack.add(FocusKey) }
                                "progress" -> { backStack.clear(); backStack.add(ProgressKey) }
                            }
                        },
                    )
                }
            },
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                NavDisplay(
                    backStack = backStack,
                    onBack = {
                        if (backStack.size > 1) backStack.removeLastOrNull()
                    },
                    transitionSpec = {
                        if (reduceMotion) {
                            ContentTransform(fadeIn(tween(0)), fadeOut(tween(0)))
                        } else {
                            (fadeIn(tween(260)) + slideInHorizontally(tween(260)) { it / 16 }) togetherWith
                                (fadeOut(tween(180)) + slideOutHorizontally(tween(180)) { -it / 20 })
                        }
                    },
                    popTransitionSpec = {
                        if (reduceMotion) {
                            ContentTransform(fadeIn(tween(0)), fadeOut(tween(0)))
                        } else {
                            (fadeIn(tween(240)) + slideInHorizontally(tween(240)) { -it / 16 }) togetherWith
                                (fadeOut(tween(180)) + slideOutHorizontally(tween(180)) { it / 20 })
                        }
                    },
                    entryProvider = entryProvider {
                        entry<TodayKey> {
                            TodayScreen(
                                container = container,
                                onOpenDiagnostics = { backStack.add(DiagnosticsKey) },
                                onOpenBreakChoice = {
                                    openBreakInitially = true
                                    backStack.add(FocusKey)
                                },
                                onOpenFocus = {
                                    openBreakInitially = false
                                    backStack.add(FocusKey)
                                },
                                onOpenProjects = {
                                    backStack.clear()
                                    backStack.add(ProjectsKey)
                                },
                                onOpenTaskSheetRequest = openTaskSheetInitially,
                            )
                        }
                        entry<ProjectsKey> {
                            ProjectsScreen(
                                container = container,
                                sharedTextFromIntent = sharedText,
                                onSharedTextConsumed = onSharedTextConsumed,
                            )
                        }
                        entry<FocusKey> {
                            FocusScreen(
                                container = container,
                                openBreakSheetInitially = openBreakInitially,
                                onBreakModeChanged = { focusInBreakMode = it },
                            )
                        }
                        entry<ProgressKey> {
                            ProgressScreen(container = container)
                        }
                        entry<SettingsKey> {
                            SettingsScreen(
                                container = container,
                                initialFocusDiagnostics = false,
                                onBack = { backStack.removeLastOrNull() },
                                onReopenTutorial = { backStack.add(TutorialKey) },
                            )
                        }
                        entry<DiagnosticsKey> {
                            SettingsScreen(
                                container = container,
                                initialFocusDiagnostics = true,
                                onBack = { backStack.removeLastOrNull() },
                                onReopenTutorial = { backStack.add(TutorialKey) },
                            )
                        }
                        entry<TutorialKey> {
                            OnboardingScreen(
                                container = container,
                                initialStep = 0,
                                reopenedFromSettings = true,
                                onFinish = { backStack.removeLastOrNull() },
                            )
                        }
                    },
                )
            }
        }
    }
}
