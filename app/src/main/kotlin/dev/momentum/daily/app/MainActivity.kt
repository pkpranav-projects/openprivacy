package dev.momentum.daily.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import dev.momentum.daily.R
import dev.momentum.daily.core.design.MomentumAppTheme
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
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeIntent(intent)

        val app = application as MomentumApplication

        setContent {
            val prefs by app.container.repository.preferences.collectAsStateWithLifecycle(
                initialValue = UserPreferences(onboardingCompleted = false),
            )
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

    Scaffold(
        topBar = {
            if (showChrome) {
                TopAppBar(
                    title = { Text("Momentum", style = MaterialTheme.typography.titleLarge) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                    actions = {
                        IconButton(onClick = { backStack.add(SettingsKey) }) {
                            Icon(painterResource(R.drawable.ic_settings), contentDescription = "Settings")
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (showChrome) {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentKey is TodayKey,
                        onClick = { backStack.clear(); backStack.add(TodayKey) },
                        icon = { Icon(painterResource(R.drawable.ic_nav_today), contentDescription = null) },
                        label = { Text("Today") },
                    )
                    NavigationBarItem(
                        selected = currentKey is ProjectsKey,
                        onClick = { backStack.clear(); backStack.add(ProjectsKey) },
                        icon = { Icon(painterResource(R.drawable.ic_nav_projects), contentDescription = null) },
                        label = { Text("Projects") },
                    )
                    NavigationBarItem(
                        selected = currentKey is FocusKey,
                        onClick = {
                            openBreakInitially = false
                            backStack.clear()
                            backStack.add(FocusKey)
                        },
                        icon = { Icon(painterResource(R.drawable.ic_nav_focus), contentDescription = null) },
                        label = { Text("Focus") },
                    )
                    NavigationBarItem(
                        selected = currentKey is ProgressKey,
                        onClick = { backStack.clear(); backStack.add(ProgressKey) },
                        icon = { Icon(painterResource(R.drawable.ic_nav_progress), contentDescription = null) },
                        label = { Text("Progress") },
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            NavDisplay(
                backStack = backStack,
                onBack = {
                    if (backStack.size > 1) backStack.removeLastOrNull()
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
