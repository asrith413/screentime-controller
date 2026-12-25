package com.screentime.controller.data

import com.screentime.controller.App
import com.screentime.controller.rules.DayUsage
import com.screentime.controller.rules.Plan
import com.screentime.controller.rules.Spec
import com.screentime.controller.rules.Usage
import com.screentime.controller.rules.blockReasonForNewOpen
import com.screentime.controller.rules.change
import com.screentime.controller.rules.isApp
import com.screentime.controller.rules.site
import kotlinx.coroutines.flow.first

/** A limit with everything used towards it today. */
class LimitState(val rule: Rule, val plan: Plan, val usage: Usage, day: Long) {
    val limits = plan.active.week.on(day)
    val blocked = blockReasonForNewOpen(limits, usage) != null
}

/** Today's use of [target]: what Screentime counted, or what the phone recorded if it has not started counting. */
fun usedToday(target: String, counted: List<DailyUsage>, phone: DayUsage?): Usage =
    counted.firstOrNull { it.pkg == target }?.let { Usage(it.usedMs, it.opens) } ?: phone?.apps?.get(target) ?: Usage()

/** Everything with a limit on any day of the week, except short-video sections. Focus and sleep hours block all of it. */
fun limitedTargets(rules: List<Rule>, day: Long): Set<String> = rules.map { it.plan(day).active }
    .filter { !it.week.isEmpty }.flatMap { it.targets }.filterTo(LinkedHashSet()) { it.isApp || it.site != null }

/** Every limit still in force, with today's use. */
fun limitStates(rules: List<Rule>, counted: List<DailyUsage>, phone: DayUsage?, day: Long): List<LimitState> =
    rules.map { rule ->
        val plan = rule.plan(day)
        val used = plan.active.targets.fold(Usage()) { sum, target -> sum + usedToday(target, counted, phone) }
        LimitState(rule, plan, used, day)
    }.filter { !it.plan.active.week.isEmpty || it.plan.pending?.week?.isEmpty == false }

/**
 * Keeps the total of every day the phone still remembers. A finished day is only ever raised,
 * because the phone's log slowly loses its oldest part.
 */
suspend fun App.saveTotals(days: List<DayUsage>) {
    val saved = dao.totals().first().associateBy { it.day }
    val today = today()
    val changed = days.filter { it.whole && it.hasData }.mapNotNull { day ->
        val old = saved[day.day]
        val goal = old?.goalMinutes.takeIf { day.day < today } ?: prefs.goalMinutes
        DayTotal(day.day, day.hours, day.opens, goal).takeIf { it != old && it.totalMs >= (old?.totalMs ?: 0) }
    }
    if (changed.isNotEmpty()) dao.saveTotals(changed)
}

/** Saves a limit. Whatever is looser than what is in force now starts tomorrow. */
suspend fun App.saveLimit(id: String, label: String, message: String, wanted: Spec) {
    val now = today()
    val current = dao.rules().first().firstOrNull { it.id == id }?.plan(now)?.active ?: Spec()
    dao.saveRule(Rule.of(id, label, message.trim(), change(current, wanted, now)))
}
