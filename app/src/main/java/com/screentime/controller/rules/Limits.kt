package com.screentime.controller.rules

import java.io.Serializable
import java.time.LocalDate

/** Daily limits. Null means that kind of limit is off, and 0 minutes means blocked all day. */
data class Limits(val minutes: Int? = null, val opens: Int? = null) : Serializable {
    val isEmpty get() = minutes == null && opens == null
}

data class Usage(val usedMs: Long = 0, val opens: Int = 0) {
    operator fun plus(other: Usage) = Usage(usedMs + other.usedMs, opens + other.opens)
}

enum class BlockReason { TIME, OPENS, FOCUS, SLEEP }

const val MINUTE_MS = 60_000L

/** Leaving and coming back within this time is still the same open. */
const val SAME_OPEN_GRACE_MS = 30_000L

fun timeLeftMs(limits: Limits, usage: Usage): Long? =
    limits.minutes?.let { (it * MINUTE_MS - usage.usedMs).coerceAtLeast(0) }

fun opensLeft(limits: Limits, usage: Usage): Int? =
    limits.opens?.let { (it - usage.opens).coerceAtLeast(0) }

/** Why a new open must be refused, or null if it is allowed. Either limit is enough to block. */
fun blockReasonForNewOpen(limits: Limits, usage: Usage): BlockReason? = when {
    timeLeftMs(limits, usage) == 0L -> BlockReason.TIME
    opensLeft(limits, usage) == 0 -> BlockReason.OPENS
    else -> null
}

/** How much of the day's allowance is gone, 0 to 1, by whichever limit is closer. */
fun shareUsed(limits: Limits, usage: Usage): Float = maxOf(
    limits.minutes?.let { if (it == 0) 1f else usage.usedMs.toFloat() / (it * MINUTE_MS) } ?: 0f,
    limits.opens?.let { if (it == 0) 1f else usage.opens.toFloat() / it } ?: 0f,
).coerceIn(0f, 1f)

/** Limits for most days and, if wanted, other ones for [otherDays]. Day 1 is Monday and 7 is Sunday. */
data class Week(
    val most: Limits = Limits(),
    val other: Limits = Limits(),
    val otherDays: Set<Int> = emptySet(),
) : Serializable {
    val isEmpty get() = (1..7).all { onWeekday(it).isEmpty }

    fun onWeekday(weekday: Int): Limits = if (weekday in otherDays) other else most
    fun on(day: Long): Limits = onWeekday(weekdayOf(day))
}

fun weekdayOf(day: Long): Int = LocalDate.ofEpochDay(day).dayOfWeek.value

/** What one limit covers (see Targets.kt) and how much it allows. */
data class Spec(val targets: Set<String> = emptySet(), val week: Week = Week()) : Serializable

/** What is in force today, plus a looser version waiting for a later day. */
data class Plan(val active: Spec, val pending: Spec? = null, val pendingFromDay: Long = 0) {
    fun on(day: Long): Plan = if (pending != null && day >= pendingFromDay) Plan(pending) else this
}

/** Anything stricter applies now. Anything looser, such as taking an app out of a group, waits until tomorrow. */
fun change(current: Spec, wanted: Spec, today: Long): Plan {
    if (current.week.isEmpty) return Plan(wanted)
    val limits = stricter(current.week.on(today), wanted.week.on(today))
    val targets = current.targets + wanted.targets
    return if (limits == wanted.week.on(today) && targets == wanted.targets) Plan(wanted)
    else Plan(Spec(targets, Week(limits)), wanted, today + 1)
}

private fun stricter(a: Limits, b: Limits) = Limits(least(a.minutes, b.minutes), least(a.opens, b.opens))

private fun least(a: Int?, b: Int?): Int? = if (a == null) b else if (b == null) a else minOf(a, b)

/** The first day after [today] on which every one of [plans] allows some use, or null if none does within a week. */
fun nextFreeDay(plans: List<Plan>, today: Long): Long? = (today + 1..today + 7).firstOrNull { day ->
    plans.all { plan -> plan.on(day).active.week.on(day).let { it.minutes != 0 && it.opens != 0 } }
}
