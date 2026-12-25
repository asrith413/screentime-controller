package com.screentime.controller.rules

/** One limit in force today. Use of any of its [targets] counts towards it. */
data class Budget(val ruleId: String, val name: String, val limits: Limits, val targets: Set<String>)

sealed interface Decision {
    data object Allow : Decision
    /** [timeUp] is true when the previously chosen time has just ended. */
    data class Prompt(val timeUp: Boolean) : Decision
    /** [budget] is the limit that ran out, or null when focus or sleep hours are the reason. */
    data class Block(val reason: BlockReason, val budget: Budget? = null) : Decision
}

/**
 * Tracks sessions and today's usage for everything a limit can cover.
 * Something covered by several limits is blocked as soon as one of them runs out.
 * Times are from a clock that never jumps.
 */
class Engine {
    private class Session(var remainingMs: Long, var leftAt: Long? = null) {
        var warned = remainingMs <= MINUTE_MS
    }

    private val sessions = HashMap<String, Session>()
    private val usage = HashMap<String, Usage>()

    fun usageOf(target: String) = usage[target] ?: Usage()
    fun usageOf(budget: Budget) = budget.targets.fold(Usage()) { sum, target -> sum + usageOf(target) }
    fun hasSession(target: String) = target in sessions

    fun loadUsage(today: Map<String, Usage>) {
        usage.clear()
        usage.putAll(today)
    }

    /** Brings usage up to what the phone recorded, such as time from before this app was installed. */
    fun raise(target: String, recorded: Usage) {
        val old = usageOf(target)
        usage[target] = Usage(maxOf(old.usedMs, recorded.usedMs), maxOf(old.opens, recorded.opens))
    }

    /** Adds usage from a period when this app was not watching. */
    fun add(target: String, missed: Usage) {
        usage[target] = usageOf(target) + missed
    }

    fun timeLeft(budgets: List<Budget>): Long? = budgets.mapNotNull { timeLeftMs(it.limits, usageOf(it)) }.minOrNull()
    fun opensLeft(budgets: List<Budget>): Int? = budgets.mapNotNull { opensLeft(it.limits, usageOf(it)) }.minOrNull()

    /** True once per session, when a minute or less is left. */
    fun takeWarning(target: String, budgets: List<Budget>): Boolean {
        val session = sessions[target] ?: return false
        val left = minOf(session.remainingMs, timeLeft(budgets) ?: Long.MAX_VALUE)
        if (session.warned || left > MINUTE_MS) return false
        session.warned = true
        return true
    }

    /** What to do with [target], which is on screen right now. */
    fun check(target: String, budgets: List<Budget>, now: Long): Decision {
        val session = sessions[target] ?: return decideNewOpen(budgets, false)
        budgets.firstOrNull { timeLeftMs(it.limits, usageOf(it)) == 0L }?.let {
            sessions.remove(target)
            return Decision.Block(BlockReason.TIME, it)
        }
        val leftAt = session.leftAt
        if (leftAt != null && now - leftAt > SAME_OPEN_GRACE_MS) {
            sessions.remove(target)
            return decideNewOpen(budgets, false)
        }
        session.leftAt = null
        if (session.remainingMs <= 0) {
            sessions.remove(target)
            return decideNewOpen(budgets, true)
        }
        return Decision.Allow
    }

    private fun decideNewOpen(budgets: List<Budget>, timeUp: Boolean): Decision =
        budgets.firstNotNullOfOrNull { budget ->
            blockReasonForNewOpen(budget.limits, usageOf(budget))?.let { Decision.Block(it, budget) }
        } ?: Decision.Prompt(timeUp)

    /** The prompt was completed. This is the only thing that counts as an open. */
    fun start(target: String, budgets: List<Budget>, chosenMinutes: Int): Boolean {
        if (decideNewOpen(budgets, false) is Decision.Block) return false
        sessions[target] = Session(minOf(chosenMinutes * MINUTE_MS, timeLeft(budgets) ?: Long.MAX_VALUE))
        usage[target] = usageOf(target) + Usage(opens = 1)
        return true
    }

    fun use(target: String, ms: Long) {
        val session = sessions[target] ?: return
        session.remainingMs -= ms
        usage[target] = usageOf(target) + Usage(ms)
    }

    /** Marks every session whose target is not in [visible] as left. */
    fun leaveAllExcept(visible: Set<String>, now: Long) {
        sessions.forEach { (target, s) -> if (target !in visible && s.leftAt == null) s.leftAt = now }
    }
}
