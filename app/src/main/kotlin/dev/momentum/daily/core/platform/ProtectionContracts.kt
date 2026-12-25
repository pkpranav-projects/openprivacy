package dev.momentum.daily.core.platform

import android.content.Context
import dev.momentum.daily.domain.ProtectionCapabilities
import kotlinx.coroutines.flow.StateFlow

/**
 * Contract for foreground transitions (§08).
 * Flavors supply the narrowest compliant implementation:
 * - `manual`: no sensitive access, always manual.
 * - `insights`: adds UsageStatsManager bounded summaries (no live overlay).
 * - `assisted`: adds optional user-enabled AccessibilityService (`isAccessibilityTool=false`,
 *   `canRetrieveWindowContent=false`, `typeWindowStateChanged` only).
 */
interface ForegroundSignalSource {
    val capabilities: StateFlow<ProtectionCapabilities>
    fun refreshCapabilities()
    fun queryRecentUsageEstimatesMinutes(packages: Set<String>, windowMs: Long): Map<String, Int>?
    fun openUsageAccessSettings(context: Context): Boolean
    fun openAccessibilitySettings(context: Context): Boolean
}

/**
 * Contract for showing an owner-chosen pause choice (§08).
 * Never fakes blocking; fails open when confidence is lost or permissions are revoked.
 */
interface InterventionPresenter {
    fun showPause(title: String, subtitle: String, sessionId: String?, groupId: String?)
    fun dismiss(reason: String)
    val isShowing: Boolean
}

/** Safe manual no-op presenter used when no live overlay capability is active. */
object ManualInterventionPresenter : InterventionPresenter {
    override fun showPause(title: String, subtitle: String, sessionId: String?, groupId: String?) = Unit
    override fun dismiss(reason: String) = Unit
    override val isShowing: Boolean = false
}

/** Exact disclosure copy matching the implemented binary (§08). */
object PlatformDisclosures {
    const val CONSENT_VERSION = 1

    const val USAGE_INSIGHTS =
        "Momentum uses app activity times to estimate minutes in the apps you choose. " +
            "It keeps those summaries on this phone. You can continue with manual timers."

    const val LIVE_ASSISTANCE =
        "This optional service receives app-window changes so it can recognize when a chosen app " +
            "is active and show your pause screen. It checks app identifiers, discards unrelated " +
            "identifiers and does not read screen text. You can turn it off in Android settings."

    const val REMINDERS =
        "Get an optional daily reminder and session alerts. You can turn either off."
}
