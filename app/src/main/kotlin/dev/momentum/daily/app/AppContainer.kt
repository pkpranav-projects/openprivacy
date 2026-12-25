package dev.momentum.daily.app

import android.app.Application
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import androidx.room.Room
import dev.momentum.daily.core.data.AndroidBootIdentityProvider
import dev.momentum.daily.core.data.AndroidMonotonicClock
import dev.momentum.daily.core.data.MomentumDatabase
import dev.momentum.daily.core.data.MomentumMetaStore
import dev.momentum.daily.core.data.MomentumMigrations
import dev.momentum.daily.core.data.MomentumRepository
import dev.momentum.daily.core.platform.FlavorPlatformFactory
import dev.momentum.daily.core.platform.ForegroundSignalSource
import dev.momentum.daily.core.platform.InterventionPresenter
import dev.momentum.daily.core.platform.LauncherAppCatalog
import dev.momentum.daily.core.platform.ReminderCoordinator
import dev.momentum.daily.core.platform.SessionCoordinator
import dev.momentum.daily.domain.MomentumClock
import dev.momentum.daily.domain.SystemMomentumClock
import dev.momentum.daily.domain.TaskPlanner
import dev.momentum.daily.domain.TemplatePlanner
import dev.momentum.daily.domain.UnavailableLocalAiPlanner
import dev.momentum.daily.widget.MomentumCompactGlanceWidget
import dev.momentum.daily.widget.MomentumCompactWidgetReceiver
import dev.momentum.daily.widget.MomentumGlanceWidget
import dev.momentum.daily.widget.MomentumWidgetReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * Clean manual dependency container (§14) — avoids heavy DI frameworks while preserving
 * strict single-source-of-truth and injectable clock/platform boundaries.
 */
class AppContainer(private val context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val clock: MomentumClock = SystemMomentumClock
    val monotonicClock = AndroidMonotonicClock
    val bootIdProvider = AndroidBootIdentityProvider(context)
    val metaStore = MomentumMetaStore(context)
    val appCatalog = LauncherAppCatalog(context)
    val templatePlanner = TemplatePlanner()
    val localAiPlanner: TaskPlanner = UnavailableLocalAiPlanner(templatePlanner)

    private var cachedConsents: Pair<Int, Int> = 0 to 0

    val database: MomentumDatabase = Room.databaseBuilder(
        context,
        MomentumDatabase::class.java,
        "momentum.db",
    )
        .addMigrations(*MomentumMigrations.ALL)
        .build()

    val repository: MomentumRepository = MomentumRepository(
        db = database,
        clock = clock,
        defaultZoneId = ZoneId.systemDefault().id,
        onPostCommitOutbox = { drainOutboxSafely() },
    )

    val signalSource: ForegroundSignalSource = FlavorPlatformFactory.createSignalSource(
        context = context,
        consentProvider = { cachedConsents },
    )

    val interventionPresenter: InterventionPresenter = FlavorPlatformFactory.createPresenter(context)

    val sessionCoordinator = SessionCoordinator(
        repository = repository,
        clock = clock,
        monotonicClock = monotonicClock,
        bootIdProvider = bootIdProvider,
        presenter = interventionPresenter,
        scope = appScope,
    )

    init {
        ReminderCoordinator.ensureChannels(context)
        ReminderCoordinator.scheduleBestEffortPeriodicWork(context)
        appScope.launch {
            runCatching {
                val prefs = repository.getPreferencesNow()
                cachedConsents = prefs.usageConsentVersion to prefs.accessibilityConsentVersion
                signalSource.refreshCapabilities()
                repository.reconcileCalendarAndStreak()
                sessionCoordinator.initializeAndRecover()
            }
        }
    }

    suspend fun refreshConsentsAndCapabilities() {
        val prefs = repository.getPreferencesNow()
        cachedConsents = prefs.usageConsentVersion to prefs.accessibilityConsentVersion
        signalSource.refreshCapabilities()
    }

    suspend fun drainOutboxSafely() {
        val pending = runCatching { repository.pendingOutbox() }.getOrDefault(emptyList())
        pending.forEach { item ->
            when (item.kind) {
                "widget_refresh" -> runCatching { updateAllWidgets() }
                "cancel_today_reminder" -> ReminderCoordinator.cancelTodayReminder(context)
                "celebration" -> Unit // Observed directly in UI from committed CompletionOutcome
            }
            runCatching { repository.ackOutbox(item.effectKey) }
        }
    }

    suspend fun updateAllWidgets() {
        runCatching { MomentumGlanceWidget().updateAll(context) }
        runCatching { MomentumCompactGlanceWidget().updateAll(context) }
    }

    suspend fun requestPinDefaultWidget(): Boolean = runCatching {
        GlanceAppWidgetManager(context).requestPinGlanceAppWidget(
            receiver = MomentumWidgetReceiver::class.java,
            preview = MomentumGlanceWidget(),
        )
    }.getOrDefault(false)

    suspend fun requestPinCompactWidget(): Boolean = runCatching {
        GlanceAppWidgetManager(context).requestPinGlanceAppWidget(
            receiver = MomentumCompactWidgetReceiver::class.java,
            preview = MomentumCompactGlanceWidget(),
        )
    }.getOrDefault(false)

    suspend fun eraseEverything() {
        sessionCoordinator.dispatch(
            dev.momentum.daily.domain.SessionEvent.Stop(
                eventId = sessionCoordinator.newEventId("erase"),
                wallEpochMs = sessionCoordinator.nowMs(),
                monotonicMs = sessionCoordinator.monoMs(),
                bootId = sessionCoordinator.bootId(),
            ),
        )
        interventionPresenter.dismiss("erase_all")
        ReminderCoordinator.cancelAll(context)
        metaStore.clear()
        repository.eraseAllData()
        cachedConsents = 0 to 0
        signalSource.refreshCapabilities()
        updateAllWidgets()
    }

    suspend fun getCelebratedEventOnce(eventId: String): Boolean {
        val last = metaStore.getLastCelebratedEventId()
        return if (last == eventId) {
            false
        } else {
            metaStore.setLastCelebratedEventId(eventId)
            true
        }
    }

    suspend fun hasAnyProject(): Boolean = runCatching { repository.projects.first().isNotEmpty() }.getOrDefault(false)
}

class MomentumApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
