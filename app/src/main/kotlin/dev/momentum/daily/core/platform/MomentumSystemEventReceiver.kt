package dev.momentum.daily.core.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.momentum.daily.app.MomentumApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Handles clock, timezone, date rollover, and app-update broadcasts safely (§06, A08). */
class MomentumSystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val allowed = setOf(
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
        )
        if (action !in allowed) return

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? MomentumApplication
                app?.container?.repository?.reconcileCalendarAndStreak()
                app?.container?.updateAllWidgets()
            } finally {
                pending.finish()
            }
        }
    }
}
