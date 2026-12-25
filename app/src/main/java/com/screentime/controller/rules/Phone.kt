package com.screentime.controller.rules

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class EventKind { RESUMED, PAUSED, SCREEN_OFF }

data class AppEvent(val time: Long, val kind: EventKind, val pkg: String = "", val cls: String? = null)

data class Stretch(val pkg: String, val start: Long, val end: Long)

data class Foreground(val stretches: List<Stretch>, val opens: List<Pair<String, Long>>) {
    fun totals(): Map<String, Usage> {
        val counts = opens.groupingBy { it.first }.eachCount()
        val times = stretches.groupBy { it.pkg }.mapValues { (_, s) -> s.sumOf { it.end - it.start } }
        return (counts.keys + times.keys).associateWith { Usage(times[it] ?: 0, counts[it] ?: 0) }
    }
}

/**
 * Rebuilds which app was in front between [from] and [to] from the phone's own event log.
 * [events] may begin before [from], so an app already open at that moment is still counted.
 */
fun foreground(events: List<AppEvent>, from: Long, to: Long): Foreground {
    val stretches = ArrayList<Stretch>()
    val opens = ArrayList<Pair<String, Long>>()
    val lastEnd = HashMap<String, Long>()
    var pkg: String? = null
    var cls: String? = null
    var since = 0L

    fun close(at: Long) {
        val open = pkg ?: return
        lastEnd[open] = at
        val start = maxOf(since, from)
        val end = minOf(at, to)
        if (end > start) stretches += Stretch(open, start, end)
        pkg = null
    }

    for (e in events) {
        if (e.time > to) break
        when (e.kind) {
            EventKind.RESUMED -> {
                if (pkg != e.pkg) {
                    close(e.time)
                    val left = lastEnd[e.pkg]
                    val isNewOpen = left == null || e.time - left > SAME_OPEN_GRACE_MS
                    if (isNewOpen && e.time >= from) opens += e.pkg to e.time
                    pkg = e.pkg
                    since = e.time
                }
                cls = e.cls
            }
            EventKind.PAUSED -> if (pkg == e.pkg && cls == e.cls) close(e.time)
            EventKind.SCREEN_OFF -> close(e.time)
        }
    }
    close(to)
    return Foreground(stretches, opens)
}

/** [whole] is false when the phone's log starts partway through the day, so the real total was higher. */
class DayUsage(val day: Long, val hours: List<Long>, val apps: Map<String, Usage>, val whole: Boolean = true) {
    val totalMs = hours.sum()
    val opens = apps.values.sumOf { it.opens }
    val hasData get() = totalMs > 0
}

/** Splits usage into calendar days and hours, leaving out [ignore] (the home screen). [since] is when the log starts. */
fun byDay(
    foreground: Foreground, days: LongRange, zone: ZoneId, ignore: Set<String>, since: Long = Long.MIN_VALUE,
): List<DayUsage> {
    val hours = days.associateWith { LongArray(24) }
    val apps = days.associateWith { HashMap<String, Usage>() }
    fun add(day: Long, pkg: String, ms: Long, opens: Int) {
        val map = apps[day] ?: return
        val old = map[pkg] ?: Usage()
        map[pkg] = Usage(old.usedMs + ms, old.opens + opens)
    }
    for (s in foreground.stretches) {
        if (s.pkg in ignore) continue
        var at = s.start
        while (at < s.end) {
            val local = Instant.ofEpochMilli(at).atZone(zone)
            val next = local.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli()
            val end = minOf(next, s.end)
            val day = local.toLocalDate().toEpochDay()
            hours[day]?.let { it[local.hour] += end - at }
            add(day, s.pkg, end - at, 0)
            at = end
        }
    }
    for ((pkg, time) in foreground.opens) {
        if (pkg !in ignore) add(Instant.ofEpochMilli(time).atZone(zone).toLocalDate().toEpochDay(), pkg, 0, 1)
    }
    return days.map {
        val start = LocalDate.ofEpochDay(it).atStartOfDay(zone).toInstant().toEpochMilli()
        DayUsage(it, hours.getValue(it).toList(), apps.getValue(it), since <= start)
    }
}

/** Whether [now] is inside a daily window. Times are minutes after midnight; the window may cross midnight. */
fun inWindow(start: Int, end: Int, now: Int): Boolean = when {
    start == end -> false
    start < end -> now in start until end
    else -> now >= start || now < end
}

/** "3h 42m", "42m", "<1m". */
fun duration(ms: Long): String {
    val minutes = ms / MINUTE_MS
    val h = minutes / 60
    val m = minutes % 60
    return when {
        ms in 1 until MINUTE_MS -> "<1m"
        h == 0L -> "${m}m"
        m == 0L -> "${h}h"
        else -> "${h}h ${m}m"
    }
}
