package dev.momentum.daily.core.platform

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LaunchableAppInfo(
    val packageName: String,
    val label: String,
    val icon: Drawable?,
    val isCurrentlyInstalled: Boolean = true,
)

/**
 * Scoped package discovery (§08.1): relies strictly on `<queries>` for MAIN/LAUNCHER.
 * Never requests QUERY_ALL_PACKAGES, deduplicates packages, excludes Momentum itself
 * and essential OS/telecom/permission surfaces, and loads icons off the main thread.
 */
class LauncherAppCatalog(private val context: Context) {

    private val excludedPrefixes = listOf(
        "com.android.settings",
        "com.android.systemui",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.android.phone",
        "com.android.emergency",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
    )

    suspend fun loadEligibleApps(query: String = ""): List<LaunchableAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolves = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        val selfPkg = context.packageName
        val needle = query.trim().lowercase()

        resolves
            .mapNotNull { ri ->
                val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == selfPkg) return@mapNotNull null
                if (excludedPrefixes.any { pkg.startsWith(it) }) return@mapNotNull null
                val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
                if (needle.isNotEmpty() && !label.lowercase().contains(needle) && !pkg.lowercase().contains(needle)) {
                    return@mapNotNull null
                }
                val icon = runCatching { ri.loadIcon(pm) }.getOrNull()
                LaunchableAppInfo(packageName = pkg, label = label, icon = icon)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    fun isInstalled(packageName: String): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(packageName, 0)
        }
        true
    }.getOrDefault(false)

    fun isEssentialOrExcluded(packageName: String): Boolean =
        packageName == context.packageName || excludedPrefixes.any { packageName.startsWith(it) }
}
