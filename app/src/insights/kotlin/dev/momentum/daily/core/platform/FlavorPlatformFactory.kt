package dev.momentum.daily.core.platform

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings
import dev.momentum.daily.core.data.hasNotificationPermission
import dev.momentum.daily.domain.ProtectionCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object FlavorPlatformFactory {
    fun createSignalSource(
        context: Context,
        consentProvider: () -> Pair<Int, Int>,
    ): ForegroundSignalSource = InsightsSignalSource(context)

    fun createPresenter(context: Context): InterventionPresenter = ManualInterventionPresenter
}

private class InsightsSignalSource(private val context: Context) : ForegroundSignalSource {
    private var lastObservedMs: Long? = null
    private val _capabilities = MutableStateFlow(buildCaps())
    override val capabilities: StateFlow<ProtectionCapabilities> = _capabilities.asStateFlow()

    override fun refreshCapabilities() {
        _capabilities.value = buildCaps()
    }

    override fun queryRecentUsageEstimatesMinutes(packages: Set<String>, windowMs: Long): Map<String, Int>? {
        if (packages.isEmpty() || !isUsageAccessGranted(context)) return null
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val end = System.currentTimeMillis()
        val start = (end - windowMs.coerceIn(60_000L, 7L * 86_400_000L)).coerceAtLeast(0L)
        val totalsMs = mutableMapOf<String, Long>()
        val openStarts = mutableMapOf<String, Long>()
        val events = runCatching { usm.queryEvents(start, end) }.getOrNull() ?: return emptyMap()
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            // Immediately discard unrelated package identifiers (§08.2).
            if (pkg !in packages) continue
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> openStarts[pkg] = event.timeStamp
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED,
                -> {
                    val began = openStarts.remove(pkg) ?: continue
                    if (event.timeStamp > began) {
                        totalsMs[pkg] = (totalsMs[pkg] ?: 0L) + (event.timeStamp - began)
                    }
                }
            }
        }
        lastObservedMs = end
        refreshCapabilities()
        return totalsMs.mapValues { (_, ms) -> (ms / 60_000L).toInt().coerceAtLeast(0) }
    }

    override fun openUsageAccessSettings(context: Context): Boolean = runCatching {
        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)

    override fun openAccessibilitySettings(context: Context): Boolean = false

    private fun buildCaps(): ProtectionCapabilities {
        val granted = isUsageAccessGranted(context)
        return ProtectionCapabilities(
            flavor = "insights",
            supportsUsageInsights = true,
            usageAccessGranted = granted,
            supportsAssistedPause = false,
            accessibilityServiceEnabled = false,
            accessibilityConsentRecorded = false,
            notificationsGranted = hasNotificationPermission(context),
            lastObservationEpochMs = lastObservedMs,
            lastObservationSource = if (granted) "usage_stats_estimate" else "manual_fallback",
        )
    }
}

internal fun isUsageAccessGranted(context: Context): Boolean {
    val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
    val mode = appOps.checkOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS,
        Process.myUid(),
        context.packageName,
    )
    return mode == AppOpsManager.MODE_ALLOWED
}
