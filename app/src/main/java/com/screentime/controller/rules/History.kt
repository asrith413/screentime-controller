package com.screentime.controller.rules

val MILESTONES = listOf(3, 7, 14, 30, 60, 100, 200, 365)

/** Days in a row within the goal, up to yesterday. Today joins once it is over. [within] holds the recorded days. */
fun streak(within: Map<Long, Boolean>, today: Long): Int {
    var days = 0
    while (within[today - 1 - days] == true) days++
    return days
}

/** The longest run of days within the goal before today. */
fun bestStreak(within: Map<Long, Boolean>, today: Long): Int {
    var best = 0
    var run = 0
    var last = Long.MIN_VALUE
    for ((day, ok) in within.toSortedMap()) {
        if (day >= today) break
        run = if (!ok) 0 else if (day == last + 1) run + 1 else 1
        last = day
        best = maxOf(best, run)
    }
    return best
}

/** Days in a row within the goal, now and at best. */
class Streak(val within: Map<Long, Boolean>, val today: Long) {
    val now = streak(within, today)
    val best = bestStreak(within, today)
    val next: Int? = MILESTONES.firstOrNull { it > now }
    val isMilestone = now in MILESTONES
}

/** The seven days before today next to the seven before those. Null marks a day with no record. */
class WeekSummary(val firstDay: Long, val days: List<Long?>, val before: List<Long?>, val hours: List<Long>) {
    val average: Long = days.averageDay()
    /** Null when either week has too few days to compare fairly. */
    val averageBefore: Long? = before.averageDay().takeIf { before.count { it != null } >= 3 && days.count { it != null } >= 3 }
    val hardestHour: Int = hours.indices.maxBy { hours[it] }

    private fun List<Long?>.averageDay() = filterNotNull().let { if (it.isEmpty()) 0 else it.sum() / it.size }
}

/** [recorded] holds the time spent in each of the 24 hours of a day. Null if last week has no record at all. */
fun weekSummary(recorded: Map<Long, List<Long>>, today: Long): WeekSummary? {
    val week = (today - 7 until today).map { recorded[it] }
    val known = week.filterNotNull()
    if (known.isEmpty()) return null
    return WeekSummary(
        today - 7, week.map { it?.sum() }, (today - 14 until today - 7).map { recorded[it]?.sum() },
        List(24) { hour -> known.sumOf { it[hour] } / known.size },
    )
}
