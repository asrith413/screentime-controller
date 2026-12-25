package com.screentime.controller.ui

import com.screentime.controller.rules.Limits
import com.screentime.controller.rules.MINUTE_MS
import com.screentime.controller.rules.Plan
import com.screentime.controller.rules.Streak
import com.screentime.controller.rules.Week
import com.screentime.controller.rules.WeekSummary
import com.screentime.controller.rules.duration
import com.screentime.controller.rules.isApp
import com.screentime.controller.rules.nextFreeDay
import com.screentime.controller.rules.site
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

fun count(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"

fun hourLabel(h: Int) = when (h) {
    0 -> "12 AM"
    12 -> "12 PM"
    else -> if (h < 12) "$h AM" else "${h - 12} PM"
}

fun dayText(day: Long, pattern: String): String =
    LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))

private val DAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

/** "Mon–Fri", "Sat, Sun" or "Mon, Wed–Fri". Day 1 is Monday. */
fun daysText(days: Set<Int>): String {
    val runs = ArrayList<IntRange>()
    for (day in days.sorted()) {
        val last = runs.lastOrNull()
        if (last?.last == day - 1) runs[runs.lastIndex] = last.first..day else runs += day..day
    }
    return runs.joinToString(", ") { run ->
        if (run.last - run.first > 1) "${DAYS[run.first - 1]}–${DAYS[run.last - 1]}" else run.joinToString(", ") { DAYS[it - 1] }
    }
}

/** "1h · 10 opens" */
fun limitsText(limits: Limits): String = when {
    limits.isEmpty -> "no limit"
    limits.minutes == 0 -> "blocked"
    else -> listOfNotNull(
        limits.minutes?.let { duration(it * MINUTE_MS) }, limits.opens?.let { count(it, "open") },
    ).joinToString(" · ")
}

/** "30m Mon–Fri, 2h Sat, Sun" */
fun weekText(week: Week): String =
    if (week.otherDays.isEmpty() || week.other == week.most) limitsText(week.most)
    else "${limitsText(week.most)} ${daysText((1..7).toSet() - week.otherDays)}, ${limitsText(week.other)} ${daysText(week.otherDays)}"

/** What changes tomorrow, or null if nothing does. */
fun pendingText(plan: Plan): String? {
    val next = plan.pending ?: return null
    return when {
        next.week.isEmpty -> "Ends tonight"
        next.targets != plan.active.targets && next.week.on(plan.pendingFromDay) == plan.active.week.on(plan.pendingFromDay) ->
            "Covers less from tomorrow"
        else -> "From tomorrow: ${weekText(next.week)}"
    }
}

/** When something that is blocked today can be used again. */
fun blockedText(plan: Plan, today: Long): String = when (val free = nextFreeDay(listOf(plan), today)) {
    null -> "Blocked every day"
    today + 1 -> "Blocked until midnight"
    else -> "Blocked until ${dayText(free, "EEEE")}"
}

/** "3 apps and 1 website", or nothing if there are none. */
fun coverText(targets: Set<String>): String = listOf(
    targets.count { it.isApp } to "app", targets.count { it.site != null } to "website",
).filter { it.first > 0 }.joinToString(" and ") { count(it.first, it.second) }

fun streakTitle(streak: Streak) = if (streak.now == 0) "Start a streak" else "${count(streak.now, "day")} in a row"

fun streakText(streak: Streak, goalMinutes: Int): String {
    val goal = duration(goalMinutes * MINUTE_MS)
    val next = streak.next
    return when {
        streak.now == 0 -> "Stay within $goal today for your first day."
        next == null -> "Every one within your goal."
        streak.isMilestone -> "That's a milestone. Next: $next days."
        else -> "within your goal. ${count(next - streak.now, "more day")} to reach $next."
    }
}

/** "42m less a day than the week before" */
fun compareText(week: WeekSummary): String {
    val before = week.averageBefore ?: return "The week before is still too short to compare."
    val change = week.average - before
    return when {
        abs(change) < MINUTE_MS -> "The same as the week before"
        change < 0 -> "${duration(-change)} less a day than the week before"
        else -> "${duration(change)} more a day than the week before"
    }
}

/** "3h 34m a day, 45m less than before" */
fun weekLine(week: WeekSummary): String {
    val change = week.averageBefore?.let { week.average - it } ?: 0
    val compared = if (abs(change) < MINUTE_MS) "" else ", ${duration(abs(change))} ${if (change < 0) "less" else "more"} than before"
    return "${duration(week.average)} a day$compared"
}

/** "a", "a and b", "a, b and c" or "a, b and 3 more" */
fun listText(items: List<String>): String = when {
    items.size < 2 -> items.joinToString()
    items.size <= 3 -> items.dropLast(1).joinToString(", ") + " and " + items.last()
    else -> items.take(2).joinToString(", ") + " and ${items.size - 2} more"
}

/** "18–24 December" */
fun weekRange(firstDay: Long): String {
    val last = firstDay + 6
    val sameMonth = dayText(firstDay, "MMMM") == dayText(last, "MMMM")
    return dayText(firstDay, if (sameMonth) "d" else "d MMMM") + "–" + dayText(last, "d MMMM")
}
