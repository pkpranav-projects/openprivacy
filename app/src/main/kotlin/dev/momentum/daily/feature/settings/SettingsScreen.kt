package dev.momentum.daily.feature.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.momentum.daily.BuildConfig
import dev.momentum.daily.app.AppContainer
import dev.momentum.daily.core.design.MomentumPanel
import dev.momentum.daily.core.design.MomentumSecondaryButton
import dev.momentum.daily.core.design.MomentumTheme
import dev.momentum.daily.core.platform.PlatformDisclosures
import dev.momentum.daily.core.platform.ReminderCoordinator
import dev.momentum.daily.domain.AppGroupRule
import dev.momentum.daily.domain.AppearanceMode
import dev.momentum.daily.domain.DefaultAlternatives
import dev.momentum.daily.domain.ExportSerializer
import dev.momentum.daily.domain.PilotSummaryBuilder
import dev.momentum.daily.domain.WidgetPrivacyMode
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.util.UUID

/**
 * All 11 grouped Settings sections + Diagnostics (§04, §08, §13, §15, §16).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    initialFocusDiagnostics: Boolean = false,
    onBack: () -> Unit,
    onReopenTutorial: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by container.repository.preferences.collectAsStateWithLifecycle(initialValue = dev.momentum.daily.domain.UserPreferences())
    val groups by container.repository.appGroups.collectAsStateWithLifecycle(initialValue = emptyList())
    val caps by container.signalSource.capabilities.collectAsStateWithLifecycle()

    var statusMsg by remember { mutableStateOf<String?>(null) }
    var showEraseDialog by remember { mutableStateOf(false) }
    var showUsageDisclosure by remember { mutableStateOf(false) }
    var showA11yDisclosure by remember { mutableStateOf(false) }
    var newGroupName by remember { mutableStateOf("") }
    var pendingExportFormat by remember { mutableStateOf("json") }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val payload = container.repository.buildExportPayload(BuildConfig.VERSION_NAME, includePilot = prefs.pilotEnrolled)
                val body = if (pendingExportFormat == "csv") ExportSerializer.toCsvSummaries(payload) else ExportSerializer.toJson(payload)
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }.onSuccess {
                    statusMsg = "Exported $pendingExportFormat summary successfully."
                }.onFailure {
                    statusMsg = "Export failed: ${it.message}"
                }
            }
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        scope.launch {
            container.repository.updatePreferences { it.copy(dailyReminderEnabled = granted) }
            ReminderCoordinator.scheduleDailyReminderCheck(context, prefs.dailyReminderHour, prefs.dailyReminderMinute, granted)
            container.refreshConsentsAndCapabilities()
        }
    }

    if (showEraseDialog) {
        AlertDialog(
            onDismissRequest = { showEraseDialog = false },
            title = { Text("Erase all Momentum data?") },
            text = {
                Text(
                    "Stops timers, clears projects, tasks, streak history, rewards, settings, reminders, and resets widgets to empty safe states. " +
                        "External exports are not deleted. You can also revoke optional Android permissions in system settings.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        container.eraseEverything()
                        showEraseDialog = false
                        statusMsg = "All Momentum data erased."
                    }
                }) { Text("Erase all", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showEraseDialog = false }) { Text("Cancel") } },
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
            dismissButton = { TextButton(onClick = { showUsageDisclosure = false }) { Text("Not now") } },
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
            dismissButton = { TextButton(onClick = { showA11yDisclosure = false }) { Text("Not now") } },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Back") }
            Text("Settings", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
        }

        statusMsg?.let { msg ->
            MomentumPanel { Text(msg, modifier = Modifier.padding(14.dp), color = MaterialTheme.colorScheme.primary) }
        }

        // 1 & 10. Protection & Diagnostics (highlighted first when opened from pill)
        if (initialFocusDiagnostics) {
            DiagnosticsPanel(caps = caps, flavor = BuildConfig.PROTECTION_FLAVOR)
        }

        SectionHeader("Protection")
        MomentumPanel {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Mode: ${caps.statusLabel}", style = MaterialTheme.typography.titleMedium)
                Text("Build flavor: ${BuildConfig.PROTECTION_FLAVOR} (no INTERNET permission, no QUERY_ALL_PACKAGES).", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (caps.supportsUsageInsights) {
                    MomentumSecondaryButton(
                        if (caps.usageAccessGranted) "Manage Usage Access" else "Enable Usage Insights",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { showUsageDisclosure = true },
                    )
                }
                if (caps.supportsAssistedPause) {
                    MomentumSecondaryButton(
                        if (caps.accessibilityServiceEnabled) "Manage Assisted Pause" else "Enable Assisted Pause",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { showA11yDisclosure = true },
                    )
                }
            }
        }

        SectionHeader("Apps and schedules")
        MomentumPanel {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (groups.isEmpty()) {
                    Text("No timed groups configured yet. Manual focus timers work anytime.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    groups.forEach { g ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text("${g.label} (${g.defaultBreakSeconds / 60} min break)", style = MaterialTheme.typography.bodyLarge)
                                Text("${g.packageNames.size} app(s) · ${g.resumeGapSeconds}s resume gap", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { scope.launch { container.repository.deleteAppGroup(g.id) } }) { Text("Remove") }
                        }
                    }
                }
                OutlinedTextField(
                    value = newGroupName,
                    onValueChange = { newGroupName = it },
                    label = { Text("Add group label") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                MomentumSecondaryButton("Add 5-min group", onClick = {
                    val label = newGroupName.trim().ifEmpty { "Social" }
                    scope.launch {
                        container.repository.upsertAppGroup(
                            AppGroupRule(id = "grp-${UUID.randomUUID()}", label = label, defaultBreakSeconds = 300),
                        )
                        newGroupName = ""
                    }
                })
            }
        }

        SectionHeader("Goals and rest options")
        MomentumPanel {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ToggleRow("Seated-accessible only", prefs.requireSeatedAlternatives) { v ->
                    scope.launch { container.repository.updatePreferences { it.copy(requireSeatedAlternatives = v) } }
                }
                ToggleRow("No social contact required", prefs.requireNoSocialAlternatives) { v ->
                    scope.launch { container.repository.updatePreferences { it.copy(requireNoSocialAlternatives = v) } }
                }
                ToggleRow("No writing required", prefs.requireNoWritingAlternatives) { v ->
                    scope.launch { container.repository.updatePreferences { it.copy(requireNoWritingAlternatives = v) } }
                }
                Text("Excluded alternatives: ${prefs.excludedAlternativeIds.size} of ${DefaultAlternatives.catalog.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        SectionHeader("Streak and reminders")
        MomentumPanel {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ToggleRow("Automatic grace day (max 1)", prefs.graceEnabled) { v ->
                    scope.launch {
                        container.repository.updatePreferences { it.copy(graceEnabled = v) }
                        container.repository.reconcileCalendarAndStreak()
                    }
                }
                ToggleRow("Gentle daily reminder (${prefs.dailyReminderHour}:${"%02d".format(prefs.dailyReminderMinute)})", prefs.dailyReminderEnabled) { v ->
                    if (v && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        scope.launch {
                            container.repository.updatePreferences { it.copy(dailyReminderEnabled = v) }
                            ReminderCoordinator.scheduleDailyReminderCheck(context, prefs.dailyReminderHour, prefs.dailyReminderMinute, v)
                        }
                    }
                }
                ToggleRow("Quiet hours (${prefs.quietStartHour}:${"%02d".format(prefs.quietStartMinute)}–${prefs.quietEndHour}:${"%02d".format(prefs.quietEndMinute)})", prefs.quietHoursEnabled) { v ->
                    scope.launch { container.repository.updatePreferences { it.copy(quietHoursEnabled = v) } }
                }
                Text("Home time zone: ${prefs.homeZoneId}" + (prefs.pendingZoneId?.let { " (switching to $it after today)" } ?: ""), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = {
                    scope.launch {
                        container.repository.requestHomeZoneChange(ZoneId.systemDefault().id)
                        statusMsg = "Zone change scheduled safely after the current earning day closes."
                    }
                }) { Text("Sync home zone to device (${ZoneId.systemDefault().id})") }
            }
        }

        SectionHeader("Widget privacy")
        MomentumPanel {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = prefs.defaultWidgetPrivacy == WidgetPrivacyMode.STANDARD,
                        onClick = { scope.launch { container.repository.updatePreferences { it.copy(defaultWidgetPrivacy = WidgetPrivacyMode.STANDARD) } } },
                        label = { Text("Short label") },
                    )
                    FilterChip(
                        selected = prefs.defaultWidgetPrivacy == WidgetPrivacyMode.PRIVATE_MINIMAL,
                        onClick = { scope.launch { container.repository.updatePreferences { it.copy(defaultWidgetPrivacy = WidgetPrivacyMode.PRIVATE_MINIMAL) } } },
                        label = { Text("Private minimal") },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MomentumSecondaryButton("Pin wide widget", onClick = {
                        scope.launch {
                            statusMsg = if (container.requestPinDefaultWidget()) "Pin prompt sent." else "Long-press home screen → Widgets → Momentum."
                        }
                    })
                    MomentumSecondaryButton("Pin compact", onClick = {
                        scope.launch {
                            statusMsg = if (container.requestPinCompactWidget()) "Pin prompt sent." else "Long-press home screen → Widgets → Momentum Compact."
                        }
                    })
                }
            }
        }

        SectionHeader("Motion and appearance")
        MomentumPanel {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppearanceMode.entries.forEach { mode ->
                        FilterChip(
                            selected = prefs.appearanceMode == mode,
                            onClick = { scope.launch { container.repository.updatePreferences { it.copy(appearanceMode = mode) } } },
                            label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) },
                        )
                    }
                }
                ToggleRow("Reduce motion", prefs.reduceMotion) { v -> scope.launch { container.repository.updatePreferences { it.copy(reduceMotion = v) } } }
                ToggleRow("Single haptic on win", prefs.hapticsEnabled) { v -> scope.launch { container.repository.updatePreferences { it.copy(hapticsEnabled = v) } } }
                ToggleRow("Show Kite mascot", prefs.showMascot) { v -> scope.launch { container.repository.updatePreferences { it.copy(showMascot = v) } } }
                ToggleRow("Show streak counter", prefs.showStreak) { v -> scope.launch { container.repository.updatePreferences { it.copy(showStreak = v) } } }
                ToggleRow("Show XP & skill levels", prefs.showXpAndLevels) { v -> scope.launch { container.repository.updatePreferences { it.copy(showXpAndLevels = v) } } }
            }
        }

        SectionHeader("Rewards")
        MomentumPanel {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ToggleRow("Earned entertainment (disabled by default)", prefs.earnedEntertainmentPolicy.enabled) { v ->
                    scope.launch {
                        container.repository.updatePreferences {
                            it.copy(earnedEntertainmentPolicy = it.earnedEntertainmentPolicy.copy(enabled = v))
                        }
                    }
                }
                Text("5 min earned per 15 active focus min · Daily cap 30 min · Disabling preserves streaks and XP.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        SectionHeader("Personalization & optional AI")
        MomentumPanel {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Planner: ${container.localAiPlanner.sourceName}", style = MaterialTheme.typography.bodyMedium)
                Text("No multi-gigabyte model bundled. Offline templates always work and are never labeled as AI output.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ToggleRow("Experimental local ranking (opt-in)", prefs.experimentalBanditEnabled) { v ->
                    scope.launch { container.repository.updatePreferences { it.copy(experimentalBanditEnabled = v) } }
                }
                TextButton(onClick = {
                    scope.launch {
                        container.repository.resetBanditState()
                        statusMsg = "Experimental ranking reset to deterministic baseline."
                    }
                }) { Text("Reset experimental ranking") }
            }
        }

        SectionHeader("Exploratory pilot (local only)")
        MomentumPanel {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ToggleRow("Opt into 4-week self-pilot", prefs.pilotEnrolled) { v ->
                    scope.launch { container.repository.updatePreferences { it.copy(pilotEnrolled = v) } }
                }
                Text(PilotSummaryBuilder.weekLabel(prefs.pilotWeek) + " · Stays on device until you export.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        SectionHeader("Data and privacy")
        MomentumPanel {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MomentumSecondaryButton("Export JSON", onClick = {
                        pendingExportFormat = "json"
                        exportLauncher.launch("momentum-export.json")
                    })
                    MomentumSecondaryButton("Export CSV", onClick = {
                        pendingExportFormat = "csv"
                        exportLauncher.launch("momentum-export.csv")
                    })
                }
                TextButton(onClick = {
                    scope.launch {
                        container.repository.clearBehaviorHistory()
                        statusMsg = "Behavior history cleared."
                    }
                }) { Text("Clear behavior history") }
                TextButton(onClick = {
                    scope.launch {
                        container.repository.resetSuggestions()
                        statusMsg = "Suggestions reset."
                    }
                }) { Text("Reset suggestions") }
                TextButton(onClick = { showEraseDialog = true }) { Text("Erase all Momentum data", color = MaterialTheme.colorScheme.error) }
            }
        }

        if (!initialFocusDiagnostics) {
            SectionHeader("Diagnostics")
            DiagnosticsPanel(caps = caps, flavor = BuildConfig.PROTECTION_FLAVOR)
        }

        SectionHeader("How Momentum works")
        MomentumPanel {
            Column(Modifier.padding(16.dp)) {
                MomentumSecondaryButton("Replay intro story", modifier = Modifier.fillMaxWidth(), onClick = onReopenTutorial)
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun DiagnosticsPanel(
    caps: dev.momentum.daily.domain.ProtectionCapabilities,
    flavor: String,
) {
    MomentumPanel {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Diagnostics", style = MaterialTheme.typography.titleMedium)
            Text("Flavor: $flavor · Active mode: ${caps.activeMode.name}", style = MaterialTheme.typography.bodyMedium)
            Text("Usage insights: ${if (!caps.supportsUsageInsights) "Not in this build" else if (caps.usageAccessGranted) "Granted" else "Off"}", style = MaterialTheme.typography.bodyMedium)
            Text("Assisted pause: ${if (!caps.supportsAssistedPause) "Not in this build" else if (caps.accessibilityServiceEnabled) "Enabled" else "Off"}", style = MaterialTheme.typography.bodyMedium)
            Text("Notifications: ${if (caps.notificationsGranted) "Granted" else "Off"}", style = MaterialTheme.typography.bodyMedium)
            Text("Last observation source: ${caps.lastObservationSource}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("To test safely: create a group with a harmless sample app and try switching away for 30s vs 2m.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Row(
        modifier = Modifier.padding(top = 6.dp, start = 4.dp).semantics { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(end = 8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
