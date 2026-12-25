package com.screentime.controller.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process
import com.screentime.controller.rules.AppEvent
import com.screentime.controller.rules.DayUsage
import com.screentime.controller.rules.EventKind
import com.screentime.controller.rules.Foreground
import com.screentime.controller.rules.MINUTE_MS
import com.screentime.controller.rules.Usage
import com.screentime.controller.rules.byDay
import com.screentime.controller.rules.foreground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

fun startOfDay(day: Long): Long =
    LocalDate.ofEpochDay(day).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** Reads the usage log Android already keeps, including days before this app was installed. */
class PhoneUsage(private val context: Context) {
    private val stats = context.getSystemService(UsageStatsManager::class.java)

    fun isGranted(): Boolean = context.getSystemService(AppOpsManager::class.java).unsafeCheckOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName,
    ) == AppOpsManager.MODE_ALLOWED

    suspend fun between(from: Long, to: Long): Map<String, Usage> =
        withContext(Dispatchers.IO) { read(from, to, LOOK_BACK_MS).foreground.totals() }

    /** The last [count] days, oldest first, ending today. */
    suspend fun days(count: Int): List<DayUsage> = withContext(Dispatchers.IO) {
        val last = today()
        val first = last - count + 1
        // Looking back a whole day shows whether the log really reaches the start of the first one.
        val log = read(startOfDay(first), System.currentTimeMillis(), 24 * 60 * MINUTE_MS)
        byDay(log.foreground, first..last, ZoneId.systemDefault(), homeApps(), log.since)
    }

    fun homeApps(): Set<String> = setOfNotNull(
        context.packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
        )?.activityInfo?.packageName,
    )

    /** [since] is the time of the oldest event found. */
    private class Log(val foreground: Foreground, val since: Long)

    private fun read(from: Long, to: Long, lookBack: Long): Log {
        val log = stats.queryEvents(from - lookBack, to) ?: return Log(Foreground(emptyList(), emptyList()), to)
        var since = to
        val events = ArrayList<AppEvent>()
        val event = UsageEvents.Event()
        while (log.getNextEvent(event)) {
            since = minOf(since, event.timeStamp)
            val kind = when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> EventKind.RESUMED
                UsageEvents.Event.ACTIVITY_PAUSED -> EventKind.PAUSED
                UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.DEVICE_SHUTDOWN -> EventKind.SCREEN_OFF
                else -> continue
            }
            events += AppEvent(event.timeStamp, kind, event.packageName.orEmpty(), event.className)
        }
        return Log(foreground(events, from, to), since)
    }

    private companion object {
        const val LOOK_BACK_MS = 2 * 60 * MINUTE_MS
    }
}
