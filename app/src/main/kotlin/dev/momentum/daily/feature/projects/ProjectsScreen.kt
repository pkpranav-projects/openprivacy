package dev.momentum.daily.feature.projects

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.momentum.daily.app.AppContainer
import dev.momentum.daily.core.design.KiteCompanion
import dev.momentum.daily.core.design.KitePose
import dev.momentum.daily.core.design.MomentumPanel
import dev.momentum.daily.core.design.MomentumPrimaryButton
import dev.momentum.daily.core.design.MomentumProgressBar
import dev.momentum.daily.core.design.MomentumSecondaryButton
import dev.momentum.daily.core.design.MomentumTheme
import dev.momentum.daily.core.design.StaggeredEntrance
import dev.momentum.daily.domain.ActivityCategory
import dev.momentum.daily.domain.LinkedResource
import dev.momentum.daily.domain.Project
import dev.momentum.daily.domain.ProjectStatus
import dev.momentum.daily.domain.ProjectTask
import dev.momentum.daily.domain.StarterTemplates
import dev.momentum.daily.domain.WatchToBuildParser
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Projects & Watch-to-Build screen (§04, §11).
 * Finite starter paths (all 8 required), custom dream builder, reorder/archive/resume/delete,
 * milestones, saved outputs, "Last time you…" context, and safe share import (zero auto-fetch).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectsScreen(
    container: AppContainer,
    sharedTextFromIntent: String? = null,
    onSharedTextConsumed: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val projects by container.repository.projects.collectAsStateWithLifecycle(initialValue = emptyList())
    val prefs by container.repository.preferences.collectAsStateWithLifecycle(initialValue = dev.momentum.daily.domain.UserPreferences())

    var selectedProjectId by remember { mutableStateOf<String?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showWatchDialog by remember { mutableStateOf(false) }
    var watchRawInput by remember { mutableStateOf("") }
    var customDream by remember { mutableStateOf("") }
    var showArchived by remember { mutableStateOf(false) }
    var taskToComplete by remember { mutableStateOf<Pair<Project, ProjectTask>?>(null) }
    var taskOutputDraft by remember { mutableStateOf("") }
    var taskOffline by remember { mutableStateOf(false) }
    var projectToDelete by remember { mutableStateOf<Project?>(null) }
    var feedbackBanner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(sharedTextFromIntent) {
        if (!sharedTextFromIntent.isNullOrBlank()) {
            watchRawInput = sharedTextFromIntent
            showWatchDialog = true
            onSharedTextConsumed()
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New small project") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = customDream,
                        onValueChange = { customDream = it },
                        label = { Text("What would you like to make?") },
                        placeholder = { Text("e.g., Learn AI, Draw more") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Or pick a finite starter path (8 included):", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        StarterTemplates.requiredPaths.forEach { tpl ->
                            FilterChip(
                                selected = customDream == tpl.dreamLabel,
                                onClick = { customDream = tpl.dreamLabel },
                                label = { Text(tpl.dreamLabel) },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val proj = StarterTemplates.suggestForDream(
                            customDream.ifBlank { "My next small project" },
                            "proj-${UUID.randomUUID()}",
                            container.clock.now().toEpochMilli(),
                        )
                        container.repository.createProject(proj, makeActive = true)
                        customDream = ""
                        showCreateDialog = false
                        selectedProjectId = proj.id
                    }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") } },
        )
    }

    if (showWatchDialog) {
        val parsed = remember(watchRawInput) { WatchToBuildParser.parse(watchRawInput) }
        var experimentOutput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showWatchDialog = false },
            title = { Text("Watch to build") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Momentum never fetches or scrapes links automatically. Turn one idea into a small saved experiment.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = watchRawInput,
                        onValueChange = { watchRawInput = it },
                        label = { Text("Paste link, note, or transcript") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                    )
                    if (parsed.flaggedUntrustedContent) {
                        Text(
                            "Some text looked like script/command content and is treated strictly as plain inert notes.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    parsed.safeUrl?.let {
                        Text("Saved link: ${it.take(48)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    Text("Suggested experiment: ${parsed.suggestedExperiments.first()}", style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = experimentOutput,
                        onValueChange = { experimentOutput = it },
                        label = { Text("Write your small result (to earn today)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val targetProj = projects.firstOrNull { it.id == prefs.activeProjectId } ?: projects.firstOrNull()
                        if (targetProj != null) {
                            container.repository.addResourceToProject(
                                targetProj.id,
                                LinkedResource(
                                    id = "res-${UUID.randomUUID()}",
                                    url = parsed.safeUrl,
                                    title = parsed.suggestedTitle,
                                    userNote = parsed.plainNotes,
                                    addedEpochMs = container.clock.now().toEpochMilli(),
                                    isApplied = experimentOutput.isNotBlank(),
                                ),
                            )
                        }
                        if (experimentOutput.isNotBlank()) {
                            container.repository.completeAction(
                                occurrenceId = "wtb-${UUID.randomUUID()}",
                                category = ActivityCategory.APPLIED_LEARNING,
                                title = "Applied learning: ${parsed.suggestedTitle.take(40)}",
                                outputText = experimentOutput,
                                explicitConfirmation = true,
                                isStructuredPractice = true,
                                projectId = targetProj?.id,
                            )
                            feedbackBanner = "Experiment saved — counts as applied learning!"
                        } else {
                            feedbackBanner = "Saved note/link only. Importing alone does not earn streak credit."
                        }
                        watchRawInput = ""
                        showWatchDialog = false
                    }
                }) { Text(if (experimentOutput.isNotBlank()) "Save experiment" else "Save note only") }
            },
            dismissButton = { TextButton(onClick = { showWatchDialog = false }) { Text("Cancel") } },
        )
    }

    taskToComplete?.let { (proj, task) ->
        AlertDialog(
            onDismissRequest = { taskToComplete = null },
            title = { Text(task.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Expected output: ${task.expectedOutput}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Smaller option: ${task.smallerOption}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !taskOffline, onClick = { taskOffline = false }, label = { Text("Save output") })
                        FilterChip(selected = taskOffline, onClick = { taskOffline = true }, label = { Text("Did it offline") })
                    }
                    if (!taskOffline) {
                        OutlinedTextField(
                            value = taskOutputDraft,
                            onValueChange = { taskOutputDraft = it },
                            label = { Text("Result") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        container.repository.completeAction(
                            occurrenceId = "task-${task.id}",
                            category = if (taskOffline) ActivityCategory.OFFLINE_CONFIRMATION else ActivityCategory.TASK_OUTPUT,
                            title = task.title,
                            outputText = if (taskOffline) "" else taskOutputDraft,
                            explicitConfirmation = true,
                            projectId = proj.id,
                            taskId = task.id,
                        )
                        taskToComplete = null
                        taskOutputDraft = ""
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { taskToComplete = null }) { Text("Cancel") } },
        )
    }

    projectToDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { projectToDelete = null },
            title = { Text("Delete “${p.title}”?") },
            text = { Text("This deletes the project’s milestones, tasks, and linked notes. Past daily streak records remain separate unless you erase all data.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        container.repository.deleteProject(p.id)
                        if (selectedProjectId == p.id) selectedProjectId = null
                        projectToDelete = null
                    }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { projectToDelete = null }) { Text("Cancel") } },
        )
    }

    val detail = projects.firstOrNull { it.id == selectedProjectId }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (detail != null) {
            TextButton(onClick = { selectedProjectId = null }) { Text("← All projects") }
            Text(detail.title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            Text("Outcome: ${detail.outcome}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (detail.lastContextSummary.isNotBlank()) {
                MomentumPanel {
                    Text(detail.lastContextSummary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(14.dp), color = MaterialTheme.colorScheme.primary)
                }
            }
            if (detail.status == ProjectStatus.COMPLETED) {
                MomentumPanel {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Project complete", style = MaterialTheme.typography.titleMedium, color = MomentumTheme.extras.success)
                        Text("Completed ${detail.completedTaskCount}/${detail.totalTaskCount} steps.", style = MaterialTheme.typography.bodyMedium)
                        MomentumSecondaryButton("Archive project", onClick = {
                            scope.launch { container.repository.setProjectStatus(detail.id, ProjectStatus.ARCHIVED) }
                        })
                    }
                }
            }

            detail.milestones.forEach { ms ->
                Text("${if (ms.isDone) "★" else "○"} ${ms.title}", style = MaterialTheme.typography.titleMedium)
                Text("Done when: ${ms.finishCondition}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                detail.tasks.filter { it.milestoneId == ms.id }.forEach { task ->
                    MomentumPanel(modifier = Modifier.clickable(enabled = !task.isDone) {
                        taskOffline = false
                        taskOutputDraft = ""
                        taskToComplete = detail to task
                    }) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "${if (task.isDone) "✓ " else ""}${task.title}",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (task.isDone) MomentumTheme.extras.success else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                if (task.isDone) "Saved: ${task.savedOutput ?: "Done"}" else "${task.minutes} min · ${task.energy.name.lowercase()} · ${task.context.name.lowercase().replace('_', ' ')}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            var notesDraft by remember(detail.id, detail.notes) { mutableStateOf(detail.notes) }
            OutlinedTextField(
                value = notesDraft,
                onValueChange = { notesDraft = it },
                label = { Text("Project notes") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
            )
            MomentumSecondaryButton("Save notes", onClick = {
                scope.launch { container.repository.updateProjectNotes(detail.id, notesDraft) }
            })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    scope.launch {
                        val nextStatus = if (detail.status == ProjectStatus.ARCHIVED) ProjectStatus.ACTIVE else ProjectStatus.ARCHIVED
                        container.repository.setProjectStatus(detail.id, nextStatus)
                    }
                }) { Text(if (detail.status == ProjectStatus.ARCHIVED) "Resume" else "Archive") }
                TextButton(onClick = { projectToDelete = detail }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            }
        } else {
            Text("Projects", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            feedbackBanner?.let {
                MomentumPanel { Text(it, modifier = Modifier.padding(14.dp), color = MaterialTheme.colorScheme.primary) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MomentumPrimaryButton("New project", modifier = Modifier.weight(1f), onClick = { showCreateDialog = true })
                MomentumSecondaryButton("Watch to build", modifier = Modifier.weight(1f), onClick = { showWatchDialog = true })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !showArchived, onClick = { showArchived = false }, label = { Text("Active") })
                FilterChip(selected = showArchived, onClick = { showArchived = true }, label = { Text("Archived") })
            }
            val visible = projects.filter {
                if (showArchived) it.status == ProjectStatus.ARCHIVED else it.status != ProjectStatus.ARCHIVED
            }
            if (visible.isEmpty()) {
                StaggeredEntrance(index = 0) {
                    MomentumPanel(tintColor = MaterialTheme.colorScheme.primary) {
                        Column(
                            Modifier.fillMaxWidth().padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            KiteCompanion(pose = KitePose.PLAN_AFTERNOON, size = 84.dp)
                            Text(if (showArchived) "No archived projects." else "No active projects yet.", style = MaterialTheme.typography.titleMedium)
                            Text("Pick one of the 8 finite starter paths or create a custom small goal.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            visible.forEachIndexed { idx, proj ->
                val isActive = prefs.activeProjectId == proj.id
                StaggeredEntrance(index = idx) {
                    MomentumPanel(
                        tintColor = if (isActive) MaterialTheme.colorScheme.primary else null,
                        borderColor = if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else null,
                        modifier = Modifier.clickable { selectedProjectId = proj.id },
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(proj.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Text("${proj.completedTaskCount}/${proj.totalTaskCount}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            }
                            MomentumProgressBar(
                                progress = proj.completedTaskCount.toFloat() / proj.totalTaskCount.coerceAtLeast(1).toFloat(),
                                height = 7.dp,
                                useGold = proj.completedTaskCount > 0 && proj.completedTaskCount == proj.totalTaskCount,
                            )
                            Text(proj.outcome, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = { scope.launch { container.repository.reorderProject(proj.id, moveUp = true) } }) { Text("↑") }
                                TextButton(onClick = { scope.launch { container.repository.reorderProject(proj.id, moveUp = false) } }) { Text("↓") }
                                TextButton(onClick = {
                                    scope.launch {
                                        container.repository.updatePreferences { it.copy(activeProjectId = proj.id) }
                                        feedbackBanner = "Set “${proj.title}” as Today’s focus."
                                    }
                                }) { Text(if (isActive) "Active ★" else "Set active") }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
