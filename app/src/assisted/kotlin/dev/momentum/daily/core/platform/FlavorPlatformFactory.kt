package dev.momentum.daily.core.platform

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Process
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import dev.momentum.daily.app.MainActivity
import dev.momentum.daily.app.MomentumApplication
import dev.momentum.daily.core.data.hasNotificationPermission
import dev.momentum.daily.domain.AppGroupMembershipPolicy
import dev.momentum.daily.domain.ProtectionCapabilities
import dev.momentum.daily.domain.SessionEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

object FlavorPlatformFactory {
    fun createSignalSource(
        context: Context,
        consentProvider: () -> Pair<Int, Int>,
    ): ForegroundSignalSource = AssistedSignalSource(context, consentProvider)

    fun createPresenter(context: Context): InterventionPresenter = AssistedOverlayPresenter
}

private object AssistedOverlayPresenter : InterventionPresenter {
    private var serviceRef: WeakReference<MomentumAccessibilityService>? = null

    fun attach(service: MomentumAccessibilityService) {
        serviceRef = WeakReference(service)
    }

    fun detach() {
        serviceRef?.get()?.removeOverlaySafely()
        serviceRef = null
    }

    override fun showPause(title: String, subtitle: String, sessionId: String?, groupId: String?) {
        serviceRef?.get()?.showOverlaySafely(title, subtitle)
    }

    override fun dismiss(reason: String) {
        serviceRef?.get()?.removeOverlaySafely()
    }

    override val isShowing: Boolean
        get() = serviceRef?.get()?.hasOverlay() == true
}

/**
 * Optional, strictly deterministic AccessibilityService (§08.3–08.6).
 * - Checks ONLY event.packageName from TYPE_WINDOW_STATE_CHANGED.
 * - Immediately discards unrelated package identifiers without logging or storing them.
 * - Fails open on lock screen, calls, Settings, permission dialogs, launcher, Momentum itself, or revoked consent.
 * - Never reads UI trees, text, passwords, media, screenshots, or injects gestures.
 */
class MomentumAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var overlayView: LinearLayout? = null
    private var catalog: LauncherAppCatalog? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        catalog = LauncherAppCatalog(this)
        AssistedOverlayPresenter.attach(this)
        (application as? MomentumApplication)?.container?.signalSource?.refreshCapabilities()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return

        val app = application as? MomentumApplication ?: return
        val container = app.container
        val kg = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (kg?.isKeyguardLocked == true) {
            removeOverlaySafely()
            return
        }

        // Exclude self, Settings, dialer, emergency, permission dialogs — fail open immediately.
        if (catalog?.isEssentialOrExcluded(pkg) == true || pkg.contains("launcher", ignoreCase = true)) {
            removeOverlaySafely()
            scope.launch {
                container.sessionCoordinator.dispatch(
                    SessionEvent.EnterExcluded(
                        eventId = container.sessionCoordinator.newEventId("excl"),
                        wallEpochMs = container.sessionCoordinator.nowMs(),
                        monotonicMs = container.sessionCoordinator.monoMs(),
                        bootId = container.sessionCoordinator.bootId(),
                        reason = "excluded_surface",
                    ),
                )
            }
            return
        }

        scope.launch {
            val prefs = container.repository.getPreferencesNow()
            if (prefs.accessibilityConsentVersion < PlatformDisclosures.CONSENT_VERSION) {
                removeOverlaySafely()
                return@launch
            }
            val groups = container.repository.getAppGroupsNow()
            val matched = AppGroupMembershipPolicy.findGroupForPackage(groups, pkg)
            if (matched == null) {
                // Immediately discard unrelated package identity without logging or retaining.
                removeOverlaySafely()
                container.sessionCoordinator.dispatch(
                    SessionEvent.LeaveSelected(
                        eventId = container.sessionCoordinator.newEventId("leave"),
                        wallEpochMs = container.sessionCoordinator.nowMs(),
                        monotonicMs = container.sessionCoordinator.monoMs(),
                        bootId = container.sessionCoordinator.bootId(),
                    ),
                )
                return@launch
            }
            container.sessionCoordinator.dispatch(
                SessionEvent.EnterSelected(
                    eventId = container.sessionCoordinator.newEventId("enter"),
                    wallEpochMs = container.sessionCoordinator.nowMs(),
                    monotonicMs = container.sessionCoordinator.monoMs(),
                    bootId = container.sessionCoordinator.bootId(),
                    packageName = pkg,
                    groupId = matched.id,
                    isAmbiguousMultiWindow = false,
                ),
            )
        }
    }

    override fun onInterrupt() {
        removeOverlaySafely()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        removeOverlaySafely()
        AssistedOverlayPresenter.detach()
        (application as? MomentumApplication)?.container?.signalSource?.refreshCapabilities()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        removeOverlaySafely()
        AssistedOverlayPresenter.detach()
        scope.cancel()
        super.onDestroy()
    }

    fun hasOverlay(): Boolean = overlayView != null

    fun showOverlaySafely(titleText: String, subtitleText: String) {
        scope.launch {
            removeOverlaySafely()
            val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@launch
            val container = LinearLayout(this@MomentumAccessibilityService).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(64, 96, 64, 96)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#F5F6F8FD"))
                }
                val title = TextView(context).apply {
                    text = titleText
                    textSize = 24f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(Color.parseColor("#152942"))
                    gravity = Gravity.CENTER
                }
                val sub = TextView(context).apply {
                    text = subtitleText
                    textSize = 16f
                    setTextColor(Color.parseColor("#485D77"))
                    gravity = Gravity.CENTER
                    setPadding(0, 24, 0, 48)
                }
                val finishBtn = Button(context).apply {
                    text = "Finish break in Momentum"
                    setOnClickListener {
                        removeOverlaySafely()
                        val open = Intent(context, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra("momentum_route", "break_choice")
                        }
                        runCatching { startActivity(open) }
                    }
                }
                val dismissBtn = Button(context).apply {
                    text = "Close pause screen"
                    setOnClickListener {
                        removeOverlaySafely()
                    }
                }
                addView(title)
                addView(sub)
                addView(finishBtn)
                addView(dismissBtn)
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            )
            runCatching {
                wm.addView(container, params)
                overlayView = container
            }
        }
    }

    fun removeOverlaySafely() {
        val view = overlayView ?: return
        overlayView = null
        val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        runCatching { wm.removeViewImmediate(view) }
    }
}

private class AssistedSignalSource(
    private val context: Context,
    private val consentProvider: () -> Pair<Int, Int>,
) : ForegroundSignalSource {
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

    override fun openAccessibilitySettings(context: Context): Boolean = runCatching {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)

    private fun buildCaps(): ProtectionCapabilities {
        val usageGranted = isUsageAccessGranted(context)
        val a11yEnabled = isAccessibilityServiceEnabled(context)
        val (_, a11yConsent) = consentProvider()
        return ProtectionCapabilities(
            flavor = "assisted",
            supportsUsageInsights = true,
            usageAccessGranted = usageGranted,
            supportsAssistedPause = true,
            accessibilityServiceEnabled = a11yEnabled,
            accessibilityConsentRecorded = a11yConsent >= PlatformDisclosures.CONSENT_VERSION,
            notificationsGranted = hasNotificationPermission(context),
            lastObservationEpochMs = lastObservedMs,
            lastObservationSource = when {
                a11yEnabled && a11yConsent >= PlatformDisclosures.CONSENT_VERSION -> "accessibility_window_events"
                usageGranted -> "usage_stats_estimate"
                else -> "manual_fallback"
            },
        )
    }

    private fun isUsageAccessGranted(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager ?: return false
        val enabled = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_GENERIC)
        return enabled.any {
            it.resolveInfo?.serviceInfo?.packageName == context.packageName &&
                it.resolveInfo?.serviceInfo?.name == MomentumAccessibilityService::class.java.name
        }
    }
}
