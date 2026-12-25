package dev.momentum.daily.core.platform

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.momentum.daily.R
import dev.momentum.daily.app.MainActivity
import dev.momentum.daily.app.MomentumApplication
import dev.momentum.daily.core.data.hasNotificationPermission
import dev.momentum.daily.domain.DayPolicy
import dev.momentum.daily.domain.SystemMomentumClock
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Opt-in gentle reminder & session alert coordinator (§15).
 * Never uses exact alarms for streaks, never nags, skips already-earned days and quiet hours,
 * and shows generic lock-screen text only.
 */
object ReminderCoordinator {
    const val CHANNEL_REMINDER = "momentum_daily_reminder"
    const val CHANNEL_SESSION = "momentum_session_alert"
    private const val NOTIF_ID_DAILY = 1001
    private const val NOTIF_ID_SESSION = 1002
    private const val WORK_DAILY_CHECK = "momentum_daily_reminder_check"
    private const val WORK_WIDGET_REFRESH = "momentum_widget_refresh_periodic"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_REMINDER,
                context.getString(R.string.notif_channel_reminder_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.notif_channel_reminder_desc)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_SESSION,
                context.getString(R.string.notif_channel_session_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notif_channel_session_desc)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            },
        )
    }

    fun scheduleBestEffortPeriodicWork(context: Context) {
        val wm = WorkManager.getInstance(context)
        val refreshReq = PeriodicWorkRequestBuilder<WidgetRefreshAndReconcileWorker>(
            60L, TimeUnit.MINUTES,
        ).build()
        wm.enqueueUniquePeriodicWork(
            WORK_WIDGET_REFRESH,
            ExistingPeriodicWorkPolicy.KEEP,
            refreshReq,
        )
    }

    fun scheduleDailyReminderCheck(context: Context, hour: Int, minute: Int, enabled: Boolean) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) {
            wm.cancelUniqueWork(WORK_DAILY_CHECK)
            cancelTodayReminder(context)
            return
        }
        val now = LocalDateTime.now()
        var target = now.withHour(hour.coerceIn(0, 23)).withMinute(minute.coerceIn(0, 59)).withSecond(0)
        if (!target.isAfter(now)) target = target.plusDays(1)
        val delay = Duration.between(now, target).coerceAtLeast(Duration.ofMinutes(1))
        val req = OneTimeWorkRequestBuilder<DailyReminderWorker>()
            .setInitialDelay(delay)
            .build()
        wm.enqueueUniqueWork(WORK_DAILY_CHECK, ExistingWorkPolicy.REPLACE, req)
    }

    fun cancelTodayReminder(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIF_ID_DAILY)
    }

    fun cancelAll(context: Context) {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork(WORK_DAILY_CHECK)
        wm.cancelUniqueWork(WORK_WIDGET_REFRESH)
        NotificationManagerCompat.from(context).cancelAll()
    }

    fun postGentleDailyReminder(context: Context) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("momentum_route", "next_action")
        }
        val pi = PendingIntent.getActivity(
            context,
            101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_REMINDER)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle("Your next small step is ready")
            .setContentText("Two minutes or a quiet break both count today.")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIF_ID_DAILY, notif) }
    }

    fun postSessionAlert(context: Context, title: String, text: String) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("momentum_route", "focus")
        }
        val pi = PendingIntent.getActivity(
            context,
            102,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_SESSION)
            .setSmallIcon(R.drawable.ic_nav_focus)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIF_ID_SESSION, notif) }
    }
}

class DailyReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? MomentumApplication ?: return Result.success()
        val repo = app.container.repository
        val prefs = repo.getPreferencesNow()
        if (!prefs.dailyReminderEnabled) return Result.success()

        val streak = repo.reconcileCalendarAndStreak()
        val now = SystemMomentumClock.now()
        val (_, today) = prefs.zonePolicy().activeZoneFor(now)
        val todayStr = today.toString()

        val inQuiet = prefs.quietHoursEnabled && DayPolicy.isInQuietHours(
            now, prefs.homeZoneId,
            prefs.quietStartHour, prefs.quietStartMinute,
            prefs.quietEndHour, prefs.quietEndMinute,
        )

        // Skip if already earned today, already reminded today, or inside quiet hours.
        if (!streak.earnedToday && prefs.lastRemindedDateLabel != todayStr && !inQuiet) {
            ReminderCoordinator.postGentleDailyReminder(applicationContext)
            repo.updatePreferences { it.copy(lastRemindedDateLabel = todayStr) }
        }

        // Schedule next day check (one gentle reminder per day, never a backlog).
        ReminderCoordinator.scheduleDailyReminderCheck(
            applicationContext,
            prefs.dailyReminderHour,
            prefs.dailyReminderMinute,
            enabled = true,
        )
        return Result.success()
    }
}

class WidgetRefreshAndReconcileWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? MomentumApplication ?: return Result.success()
        runCatching {
            app.container.repository.reconcileCalendarAndStreak()
            app.container.updateAllWidgets()
        }
        return Result.success()
    }
}
