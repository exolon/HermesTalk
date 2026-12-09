package org.hermestalk.aac.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LaunchableAppInfo(
    val packageName: String,
    val label: String,
    val iconBitmap: Bitmap? = null
)

/**
 * Queries launchable third-party apps using only the targeted `<queries>` LAUNCHER intent
 * declared in AndroidManifest.xml (F47 — never uses QUERY_ALL_PACKAGES).
 */
object DeviceAppCatalog {

    suspend fun loadLaunchableApps(context: Context): List<LaunchableAppInfo> =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val selfPackage = context.packageName
            val queryIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(queryIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(queryIntent, 0)
            }

            val seenPackages = mutableSetOf<String>()
            val apps = mutableListOf<LaunchableAppInfo>()
            for (info in resolved) {
                val pkg = info.activityInfo?.packageName ?: continue
                if (pkg == selfPackage || !seenPackages.add(pkg)) continue
                val label = runCatching { info.loadLabel(pm)?.toString()?.trim() }.getOrNull()
                    .orEmpty()
                    .ifBlank { pkg }
                val icon = runCatching { info.loadIcon(pm)?.toIconBitmap(96) }.getOrNull()
                apps.add(LaunchableAppInfo(packageName = pkg, label = label, iconBitmap = icon))
            }
            apps.sortedBy { it.label.lowercase() }
        }

    fun resolveAppLabel(context: Context, packageName: String): String {
        val pm = context.packageManager
        return runCatching {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            pm.getApplicationLabel(appInfo)?.toString()?.trim().takeUnless { it.isNullOrBlank() } ?: packageName
        }.getOrDefault(packageName)
    }

    private fun Drawable.toIconBitmap(sizePx: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        setBounds(0, 0, sizePx, sizePx)
        draw(canvas)
        return bitmap
    }
}
