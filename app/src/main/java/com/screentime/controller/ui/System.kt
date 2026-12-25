package com.screentime.controller.ui

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.telecom.TelecomManager
import android.widget.Toast
import com.screentime.controller.rules.part
import com.screentime.controller.rules.site
import com.screentime.controller.service.GuardService
import com.screentime.controller.service.QuietService

/** [category] is what kind of app it says it is, such as [ApplicationInfo.CATEGORY_SOCIAL]. [system] apps came with the phone. */
data class InstalledApp(val pkg: String, val label: String, val category: Int, val system: Boolean = false)

fun isGuardEnabled(context: Context): Boolean {
    val me = ComponentName(context, GuardService::class.java)
    return Settings.Secure.getString(
        context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    ).orEmpty().split(':').any { ComponentName.unflattenFromString(it) == me }
}

fun isBatteryUnrestricted(context: Context): Boolean =
    context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

fun openAccessibility(context: Context) =
    context.open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

fun openUsageAccess(context: Context) = context.open(
    Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${context.packageName}")),
    Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
)

fun isQuietAllowed(context: Context): Boolean = context.getSystemService(NotificationManager::class.java)
    .isNotificationListenerAccessGranted(ComponentName(context, QuietService::class.java))

fun openNotificationAccess(context: Context) = context.open(
    Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
        Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(context, QuietService::class.java).flattenToString(),
    ),
    Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
)

fun openAppInfo(context: Context) = context.open(appInfo(context))

@SuppressLint("BatteryLife")
fun openBattery(context: Context) = context.open(
    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")),
    appInfo(context),
)

fun openAutostart(context: Context) = context.open(
    Intent().setClassName(
        "com.miui.securitycenter",
        "com.miui.permcenter.autostart.AutoStartManagementActivity",
    ),
    appInfo(context),
)

private fun appInfo(context: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

private fun Context.open(vararg choices: Intent) {
    for (intent in choices) {
        try {
            startActivity(intent)
            return
        } catch (_: ActivityNotFoundException) {
        } catch (_: SecurityException) {
        }
    }
    Toast.makeText(this, "Couldn't open that page. Look for it in Settings.", Toast.LENGTH_LONG).show()
}

/** Apps with a launcher icon, except ones that would be unsafe to block. */
fun installedApps(context: Context): List<InstalledApp> {
    val pm = context.packageManager
    fun find(category: String) = pm.queryIntentActivities(
        Intent(Intent.ACTION_MAIN).addCategory(category),
        PackageManager.ResolveInfoFlags.of(0),
    )
    val never = find(Intent.CATEGORY_HOME).map { it.activityInfo.packageName }.toSet() + setOfNotNull(
        context.packageName,
        "com.android.settings",
        context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage,
    )
    return find(Intent.CATEGORY_LAUNCHER)
        .filter { it.activityInfo.packageName !in never }
        .distinctBy { it.activityInfo.packageName }
        .map {
            val info = it.activityInfo.applicationInfo
            InstalledApp(
                info.packageName, info.loadLabel(pm).toString(), info.category, info.flags and ApplicationInfo.FLAG_SYSTEM != 0,
            )
        }
        .sortedBy { it.label.lowercase() }
}

/** Whether [pkg] can open any web page, and so has an address bar. */
fun isBrowser(context: Context, pkg: String): Boolean = context.packageManager.resolveActivity(
    Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(pkg),
    PackageManager.ResolveInfoFlags.of(0),
) != null

/** The name of anything a limit can cover. */
fun targetLabel(context: Context, target: String): String =
    target.site ?: target.part?.name ?: appLabel(context, target)

fun appLabel(context: Context, pkg: String): String = try {
    val pm = context.packageManager
    pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0)).loadLabel(pm).toString()
} catch (_: PackageManager.NameNotFoundException) {
    pkg
}

fun isInstalled(context: Context, pkg: String): Boolean = try {
    context.packageManager.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0)).enabled
} catch (_: PackageManager.NameNotFoundException) {
    false
}
