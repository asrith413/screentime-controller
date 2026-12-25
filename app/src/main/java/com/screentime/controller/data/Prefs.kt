package com.screentime.controller.data

import android.content.Context
import android.content.SharedPreferences
import com.screentime.controller.rules.inWindow
import java.time.LocalTime

class Prefs(context: Context) {
    private val store = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private fun put(key: String, value: Int) = store.edit().putInt(key, value).apply()
    private fun put(key: String, value: Long) = store.edit().putLong(key, value).apply()
    private fun put(key: String, value: String) = store.edit().putString(key, value).apply()

    var message: String
        get() = store.getString("message", "").orEmpty()
        set(v) = put("message", v.trim())

    /** Reasons shown in the prompt, always in the order of [ALL_REASONS]. */
    var reasons: List<String>
        get() = store.getString("shownReasons", null)?.lines()?.let { on -> ALL_REASONS.filter { it in on } }
            ?.ifEmpty { null } ?: ALL_REASONS
        set(v) = put("shownReasons", v.joinToString("\n"))

    var times: List<Int>
        get() = store.getString("times", null)?.split(",")?.mapNotNull { it.trim().toIntOrNull() }
            ?.filter { it in ALL_TIMES }?.sorted()?.ifEmpty { null } ?: listOf(5, 10, 15, 30)
        set(v) = put("times", v.sorted().joinToString(","))

    /** Things to do instead, offered by the block screen, always in the order of [ALL_IDEAS]. */
    var ideas: List<String>
        get() = store.getString("ideas", null)?.lines()?.let { on -> ALL_IDEAS.filter { it in on } } ?: ALL_IDEAS
        set(v) = put("ideas", v.joinToString("\n"))

    /** Target for total phone time per day. It never blocks anything. */
    var goalMinutes: Int
        get() = store.getInt("goal", 240)
        set(v) = put("goal", v)

    var focusUntil: Long
        get() = store.getLong("focusUntil", 0)
        set(v) = put("focusUntil", v)
    var focusMinutes: Int
        get() = store.getInt("focusMinutes", 25)
        set(v) = put("focusMinutes", v)

    /** Whether focus also holds back notifications from limited apps. */
    var quietFocus: Boolean
        get() = store.getBoolean("quietFocus", false)
        set(v) = store.edit().putBoolean("quietFocus", v).apply()

    /** Calls [onChange] after every changed setting until the returned function is called. */
    fun watch(onChange: () -> Unit): () -> Unit {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> onChange() }
        store.registerOnSharedPreferenceChangeListener(listener)
        return { store.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    var sleepOn: Boolean
        get() = store.getBoolean("sleepOn", false)
        set(v) = store.edit().putBoolean("sleepOn", v).apply()
    var sleepStart: Int
        get() = store.getInt("sleepStart", 23 * 60)
        set(v) = put("sleepStart", v)
    var sleepEnd: Int
        get() = store.getInt("sleepEnd", 7 * 60)
        set(v) = put("sleepEnd", v)

    fun isSleepTime(): Boolean =
        sleepOn && LocalTime.now().let { inWindow(sleepStart, sleepEnd, it.hour * 60 + it.minute) }

    /** Last moment the guard was watching, so usage while it was off can be added later. */
    var lastSeen: Long
        get() = store.getLong("lastSeen", 0)
        set(v) = put("lastSeen", v)

    /** Apps whose usage from earlier in [day] has already been read from the phone. */
    fun seeded(day: Long): Set<String> =
        if (store.getLong("seededDay", -1) == day) store.getStringSet("seeded", null).orEmpty().toSet() else emptySet()

    fun setSeeded(day: Long, pkgs: Set<String>) =
        store.edit().putLong("seededDay", day).putStringSet("seeded", pkgs.toSet()).apply()

    /** The last day the weekly summary was opened. */
    var weekSeen: Long
        get() = store.getLong("weekSeen", 0)
        set(v) = put("weekSeen", v)

    fun walkAways(day: Long): Int = if (store.getLong("walkDay", -1) == day) store.getInt("walks", 0) else 0

    fun addWalkAway(day: Long) =
        store.edit().putInt("walks", walkAways(day) + 1).putLong("walkDay", day).apply()

    companion object {
        val ALL_TIMES = listOf(1, 2, 5, 10, 15, 20, 30, 45, 60)
        val ALL_REASONS = listOf(
            "Work or study", "Look something up", "Learn something new", "Finish a specific task",
            "Check a notification", "Find something I saved", "Plan or organise", "Get inspired",
            "Help someone", "Take a planned break", "Relax and unwind", "Pass time while waiting",
            "Just a habit", "I'm bored",
        )
        const val CALL = "Call someone"
        val ALL_IDEAS = listOf(
            "Take a walk", "Read a few pages", CALL, "Drink some water", "Stretch for a minute", "Step outside",
            "Tidy one small thing", "Make something to eat", "Listen to music", "Write down a thought",
            "Do a quick workout", "Practise a skill", "Plan tomorrow", "Rest your eyes",
        )
    }
}

val QUOTES = listOf(
    "You set this limit on a clear day. Trust that version of you.",
    "Small choices build the life you want. This is one of them.",
    "The feed will still be there tomorrow. This hour will not.",
    "You are not missing out. You are making room for what matters more.",
    "Remember what you want most, not what you want right now.",
    "Your attention is yours. Spend it on something you'll be glad about tonight.",
    "Close this. Take one breath. Start the thing you've been putting off.",
    "Progress is quiet. It begins the moment you put the phone down.",
)
