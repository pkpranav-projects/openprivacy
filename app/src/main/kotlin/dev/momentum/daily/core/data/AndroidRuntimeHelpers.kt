package dev.momentum.daily.core.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.momentum.daily.domain.BootIdentityProvider
import dev.momentum.daily.domain.MonotonicClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.momentumMetaStore by preferencesDataStore(name = "momentum_meta")

/** Tiny DataStore strictly for non-authoritative widget/UI metadata (never a second streak store). */
class MomentumMetaStore(private val context: Context) {
    private val lastCelebratedEventKey = stringPreferencesKey("last_celebrated_event")

    suspend fun getLastCelebratedEventId(): String? =
        context.momentumMetaStore.data.map { it[lastCelebratedEventKey] }.first()

    suspend fun setLastCelebratedEventId(eventId: String) {
        context.momentumMetaStore.edit { it[lastCelebratedEventKey] = eventId }
    }

    suspend fun clear() {
        context.momentumMetaStore.edit { it.clear() }
    }
}

/** Real Android monotonic clock. */
object AndroidMonotonicClock : MonotonicClock {
    override fun elapsedRealtimeMs(): Long = SystemClock.elapsedRealtime()
}

/** Stable per-boot identifier so monotonic deltas never span reboots (§09). */
class AndroidBootIdentityProvider(private val context: Context) : BootIdentityProvider {
    override fun currentBootId(): String {
        val bootCount = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
        }.getOrDefault(-1)
        return if (bootCount >= 0) {
            "boot-$bootCount"
        } else {
            val approxBootSec = (System.currentTimeMillis() - SystemClock.elapsedRealtime()) / 60_000L
            "approx-$approxBootSec"
        }
    }
}

fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}
