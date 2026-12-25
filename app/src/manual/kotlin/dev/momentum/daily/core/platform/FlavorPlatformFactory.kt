package dev.momentum.daily.core.platform

import android.content.Context
import dev.momentum.daily.core.data.hasNotificationPermission
import dev.momentum.daily.domain.ProtectionCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object FlavorPlatformFactory {
    fun createSignalSource(
        context: Context,
        consentProvider: () -> Pair<Int, Int>,
    ): ForegroundSignalSource = ManualSignalSource(context)

    fun createPresenter(context: Context): InterventionPresenter = ManualInterventionPresenter
}

private class ManualSignalSource(private val context: Context) : ForegroundSignalSource {
    private val _capabilities = MutableStateFlow(buildCaps())
    override val capabilities: StateFlow<ProtectionCapabilities> = _capabilities.asStateFlow()

    override fun refreshCapabilities() {
        _capabilities.value = buildCaps()
    }

    override fun queryRecentUsageEstimatesMinutes(packages: Set<String>, windowMs: Long): Map<String, Int>? = null

    override fun openUsageAccessSettings(context: Context): Boolean = false

    override fun openAccessibilitySettings(context: Context): Boolean = false

    private fun buildCaps() = ProtectionCapabilities(
        flavor = "manual",
        supportsUsageInsights = false,
        usageAccessGranted = false,
        supportsAssistedPause = false,
        accessibilityServiceEnabled = false,
        accessibilityConsentRecorded = false,
        notificationsGranted = hasNotificationPermission(context),
        lastObservationSource = "manual_only",
    )
}
