package dev.momentum.daily.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.momentum.daily.R
import dev.momentum.daily.app.MainActivity
import dev.momentum.daily.app.MomentumApplication
import dev.momentum.daily.domain.DayPolicy
import dev.momentum.daily.domain.DayStatus
import dev.momentum.daily.domain.SystemMomentumClock
import dev.momentum.daily.domain.WidgetPriorityState
import dev.momentum.daily.domain.WidgetPrivacyMode
import dev.momentum.daily.domain.WidgetSnapshot
import dev.momentum.daily.domain.WidgetStateResolver
import dev.momentum.daily.domain.WidgetStyle
import kotlinx.coroutines.flow.first

private val COMPACT_SIZE = DpSize(110.dp, 110.dp)
private val WIDE_SIZE = DpSize(240.dp, 110.dp)
private val LARGE_SIZE = DpSize(250.dp, 190.dp)

private fun drawableForState(state: WidgetPriorityState): Int = when (state) {
    WidgetPriorityState.BEFORE_UNLOCK_OR_EMPTY,
    WidgetPriorityState.GRACE_USED_YESTERDAY,
    WidgetPriorityState.RETURNING_AFTER_GAP,
    -> R.drawable.kite_cloud
    WidgetPriorityState.ACTIVE_SESSION -> R.drawable.kite_active
    WidgetPriorityState.MILESTONE_ACHIEVED -> R.drawable.kite_milestone
    WidgetPriorityState.EARNED_TODAY -> R.drawable.kite_earned
    WidgetPriorityState.INCOMPLETE_EVENING -> R.drawable.kite_resting
    WidgetPriorityState.NO_HISTORY -> R.drawable.kite_peeking
    WidgetPriorityState.INCOMPLETE_MORNING,
    WidgetPriorityState.INCOMPLETE_AFTERNOON,
    -> R.drawable.kite_neutral
}

private fun launchIntent(context: Context, route: String, taskId: String? = null, sessionId: String? = null): Intent =
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra("momentum_route", route)
        taskId?.let { putExtra("momentum_task_id", it) }
        sessionId?.let { putExtra("momentum_session_id", it) }
    }

/**
 * Responsive Jetpack Glance AppWidget (§06).
 * Reads directly from the single persisted Room source of truth via [WidgetStateResolver].
 * Uses static Android Vector Drawables (safe on every launcher, minimal RemoteViews memory).
 */
open class MomentumGlanceWidget(private val forceCompact: Boolean = false) : GlanceAppWidget() {

    override val sizeMode: SizeMode = if (forceCompact) {
        SizeMode.Single
    } else {
        SizeMode.Responsive(setOf(COMPACT_SIZE, WIDE_SIZE, LARGE_SIZE))
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = loadSnapshotFor(context, id, forceCompact)
        provideContent {
            val size = LocalSize.current
            when {
                forceCompact || size.width < 200.dp -> CompactWidgetContent(context, snapshot)
                size.height >= 180.dp -> LargeWidgetContent(context, snapshot)
                else -> WideWidgetContent(context, snapshot)
            }
        }
    }

    private suspend fun loadSnapshotFor(
        context: Context,
        glanceId: GlanceId,
        compactDefault: Boolean,
    ): WidgetSnapshot {
        val app = context.applicationContext as? MomentumApplication
        val now = SystemMomentumClock.now()
        if (app == null) {
            return WidgetStateResolver.resolve(
                isLockedOrSafeDataMissing = true,
                activeSession = null,
                streak = dev.momentum.daily.domain.StreakProjection(),
                now = now,
                zoneId = "UTC",
                nextTaskTitle = null,
                nextTaskId = null,
                nextTaskMinutes = null,
                projectProgressText = null,
                privacyMode = WidgetPrivacyMode.PRIVATE_MINIMAL,
                style = WidgetStyle.KITE_COMPACT,
                isQuietHours = true,
            )
        }
        val repo = app.container.repository
        val appWidgetId = runCatching {
            GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
        }.getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)

        val cfg = if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            runCatching { repo.getWidgetConfig(appWidgetId) }.getOrNull()
        } else {
            null
        }

        val prefs = runCatching { repo.getPreferencesNow() }.getOrElse {
            return WidgetStateResolver.resolve(
                true, null, dev.momentum.daily.domain.StreakProjection(), now, "UTC",
                null, null, null, null, WidgetPrivacyMode.PRIVATE_MINIMAL, WidgetStyle.KITE_COMPACT, true,
            )
        }
        val style = cfg?.style?.let { runCatching { WidgetStyle.valueOf(it) }.getOrNull() }
            ?: if (!prefs.showMascot) WidgetStyle.NUMERIC_MINIMAL
            else if (compactDefault) WidgetStyle.KITE_COMPACT
            else WidgetStyle.KITE_ILLUSTRATED
        val privacy = cfg?.privacyMode?.let { runCatching { WidgetPrivacyMode.valueOf(it) }.getOrNull() }
            ?: prefs.defaultWidgetPrivacy

        val streak = runCatching { repo.reconcileCalendarAndStreak() }.getOrDefault(dev.momentum.daily.domain.StreakProjection())
        val activeSession = runCatching { repo.activeSession.first() }.getOrNull()
        val projects = runCatching { repo.projects.first() }.getOrDefault(emptyList())
        val activeProject = projects.firstOrNull { it.id == prefs.activeProjectId } ?: projects.firstOrNull()
        val nextTask = activeProject?.nextTask
        val progText = activeProject?.let { "${it.completedTaskCount}/${it.totalTaskCount} steps" }
        val quiet = prefs.quietHoursEnabled && DayPolicy.isInQuietHours(
            now, prefs.homeZoneId,
            prefs.quietStartHour, prefs.quietStartMinute,
            prefs.quietEndHour, prefs.quietEndMinute,
        )

        return WidgetStateResolver.resolve(
            isLockedOrSafeDataMissing = false,
            activeSession = activeSession,
            streak = streak,
            now = now,
            zoneId = prefs.homeZoneId,
            nextTaskTitle = nextTask?.title,
            nextTaskId = nextTask?.id,
            nextTaskMinutes = nextTask?.minutes,
            projectProgressText = progText,
            privacyMode = privacy,
            style = if (!prefs.showMascot) WidgetStyle.NUMERIC_MINIMAL else style,
            isQuietHours = quiet,
        )
    }
}

@Composable
private fun CompactWidgetContent(context: Context, snap: WidgetSnapshot) {
    val bg = ColorProvider(Color(0xFFFFFFFF))
    val ink = ColorProvider(Color(0xFF152942))
    val muted = ColorProvider(Color(0xFF485D77))
    val gold = ColorProvider(Color(0xFFFFBD55))
    val intent = launchIntent(context, snap.routeAction, snap.taskId, snap.activeSessionId)

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(20.dp)
            .background(bg)
            .clickable(actionStartActivity(intent))
            .padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (snap.style != WidgetStyle.NUMERIC_MINIMAL) {
                Image(
                    provider = ImageProvider(drawableForState(snap.state)),
                    contentDescription = null,
                    modifier = GlanceModifier.size(44.dp),
                )
            } else {
                Text(
                    text = if (snap.earnedTodayBadge) "★" else "○",
                    style = TextStyle(color = if (snap.earnedTodayBadge) gold else muted, fontSize = 20.sp, fontWeight = FontWeight.Bold),
                )
            }
            Spacer(GlanceModifier.height(2.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = snap.streakCount.toString(),
                    style = TextStyle(color = ink, fontSize = 26.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.width(4.dp))
                Text(
                    text = snap.dayWord,
                    style = TextStyle(color = muted, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1,
                )
            }
            Text(
                text = snap.headline,
                style = TextStyle(color = muted, fontSize = 11.sp),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun WideWidgetContent(context: Context, snap: WidgetSnapshot) {
    val bg = ColorProvider(Color(0xFFFFFFFF))
    val ink = ColorProvider(Color(0xFF152942))
    val muted = ColorProvider(Color(0xFF485D77))
    val primary = ColorProvider(Color(0xFF2457C5))
    val softChip = ColorProvider(Color(0xFFDCE8FF))
    val mainIntent = launchIntent(context, snap.routeAction, snap.taskId, snap.activeSessionId)
    val breakIntent = launchIntent(context, "break_choice")

    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(22.dp)
            .background(bg)
            .clickable(actionStartActivity(mainIntent))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (snap.style != WidgetStyle.NUMERIC_MINIMAL) {
            Image(
                provider = ImageProvider(drawableForState(snap.state)),
                contentDescription = null,
                modifier = GlanceModifier.size(64.dp),
            )
            Spacer(GlanceModifier.width(12.dp))
        }
        Column(modifier = GlanceModifier.defaultWeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${snap.streakCount} ${snap.dayWord}",
                    style = TextStyle(color = ink, fontSize = 20.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
                if (snap.earnedTodayBadge) {
                    Spacer(GlanceModifier.width(6.dp))
                    Text(
                        text = "★ Today",
                        style = TextStyle(color = primary, fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    )
                }
            }
            Text(
                text = snap.headline,
                style = TextStyle(color = ink, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
            Text(
                text = snap.subtitle,
                style = TextStyle(color = muted, fontSize = 12.sp),
                maxLines = 1,
            )
            if (snap.sevenDayStrip.isNotEmpty()) {
                Spacer(GlanceModifier.height(6.dp))
                Row {
                    snap.sevenDayStrip.forEach { (_, st) ->
                        val sym = when (st) {
                            DayStatus.EARNED -> "★"
                            DayStatus.PROTECTED -> "☁"
                            DayStatus.OPEN -> "○"
                            DayStatus.MISSED -> "·"
                            DayStatus.FUTURE -> " "
                        }
                        Text(
                            text = sym,
                            style = TextStyle(
                                color = if (st == DayStatus.EARNED) ColorProvider(Color(0xFFC27C00)) else muted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            modifier = GlanceModifier.padding(end = 6.dp),
                        )
                    }
                }
            }
        }
        Spacer(GlanceModifier.width(6.dp))
        Box(
            modifier = GlanceModifier
                .cornerRadius(14.dp)
                .background(softChip)
                .clickable(actionStartActivity(breakIntent))
                .padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Break",
                style = TextStyle(color = ink, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun LargeWidgetContent(context: Context, snap: WidgetSnapshot) {
    val bg = ColorProvider(Color(0xFFFFFFFF))
    val ink = ColorProvider(Color(0xFF152942))
    val muted = ColorProvider(Color(0xFF485D77))
    val primary = ColorProvider(Color(0xFF2457C5))
    val softChip = ColorProvider(Color(0xFFDCE8FF))
    val mainIntent = launchIntent(context, snap.routeAction, snap.taskId, snap.activeSessionId)
    val focusIntent = launchIntent(context, "focus")
    val breakIntent = launchIntent(context, "break_choice")

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(24.dp)
            .background(bg)
            .clickable(actionStartActivity(mainIntent))
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
            if (snap.style != WidgetStyle.NUMERIC_MINIMAL) {
                Image(
                    provider = ImageProvider(drawableForState(snap.state)),
                    contentDescription = null,
                    modifier = GlanceModifier.size(58.dp),
                )
                Spacer(GlanceModifier.width(12.dp))
            }
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = "${snap.streakCount} ${snap.dayWord}",
                    style = TextStyle(color = ink, fontSize = 24.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
                Text(
                    text = snap.headline,
                    style = TextStyle(color = primary, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1,
                )
            }
        }
        Spacer(GlanceModifier.height(10.dp))
        Text(
            text = snap.subtitle,
            style = TextStyle(color = ink, fontSize = 15.sp, fontWeight = FontWeight.Medium),
            maxLines = 2,
        )
        snap.projectProgressText?.let { prog ->
            Text(
                text = prog,
                style = TextStyle(color = muted, fontSize = 12.sp),
                maxLines = 1,
            )
        }
        if (snap.sevenDayStrip.isNotEmpty()) {
            Spacer(GlanceModifier.height(10.dp))
            Row {
                snap.sevenDayStrip.forEach { (_, st) ->
                    val sym = when (st) {
                        DayStatus.EARNED -> "★"
                        DayStatus.PROTECTED -> "☁"
                        DayStatus.OPEN -> "○"
                        DayStatus.MISSED -> "·"
                        DayStatus.FUTURE -> " "
                    }
                    Text(
                        text = sym,
                        style = TextStyle(color = if (st == DayStatus.EARNED) ColorProvider(Color(0xFFC27C00)) else muted, fontSize = 14.sp),
                        modifier = GlanceModifier.padding(end = 10.dp),
                    )
                }
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Box(
                modifier = GlanceModifier
                    .defaultWeight()
                    .cornerRadius(14.dp)
                    .background(primary)
                    .clickable(actionStartActivity(focusIntent))
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "Focus", style = TextStyle(color = ColorProvider(Color.White), fontSize = 13.sp, fontWeight = FontWeight.Bold))
            }
            Spacer(GlanceModifier.width(8.dp))
            Box(
                modifier = GlanceModifier
                    .defaultWeight()
                    .cornerRadius(14.dp)
                    .background(softChip)
                    .clickable(actionStartActivity(breakIntent))
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "Take a break", style = TextStyle(color = ink, fontSize = 13.sp, fontWeight = FontWeight.Bold))
            }
        }
    }
}

class MomentumCompactGlanceWidget : MomentumGlanceWidget(forceCompact = true)

class MomentumWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MomentumGlanceWidget(forceCompact = false)
}

class MomentumCompactWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MomentumCompactGlanceWidget()
}
