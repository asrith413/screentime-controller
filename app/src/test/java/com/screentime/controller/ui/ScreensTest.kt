package com.screentime.controller.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.screentime.controller.data.LimitState
import com.screentime.controller.data.Prefs
import com.screentime.controller.data.QUOTES
import com.screentime.controller.data.Rule
import com.screentime.controller.rules.DayUsage
import com.screentime.controller.rules.Limits
import com.screentime.controller.rules.MINUTE_MS
import com.screentime.controller.rules.PARTS
import com.screentime.controller.rules.Plan
import com.screentime.controller.rules.Spec
import com.screentime.controller.rules.Streak
import com.screentime.controller.rules.Usage
import com.screentime.controller.rules.Week
import com.screentime.controller.rules.weekSummary
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

private const val LONG = "w393dp-h1500dp-xhdpi"

/** Draws every screen with sample data into app/build/shots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-xhdpi")
class ScreensTest {
    private val names = mapOf("ig" to "Instagram", "yt" to "YouTube", "ch" to "Chrome", "wa" to "WhatsApp", "gm" to "Clash Royale", "rd" to "Reddit")
    private val label = { pkg: String -> names[pkg] ?: pkg }
    private val now = LocalDate.of(2026, 12, 24).toEpochDay() // a Thursday

    private fun hours(scale: Float, until: Int = 24) =
        listOf(4, 0, 0, 0, 0, 0, 0, 6, 14, 9, 3, 12, 18, 26, 8, 5, 11, 22, 31, 17, 28, 44, 36, 12)
            .mapIndexed { i, m -> if (i < until) (m * scale * MINUTE_MS).toLong() else 0L }

    private fun day(day: Long, scale: Float, until: Int = 24): DayUsage {
        val list = hours(scale, until)
        val apps = listOf("ig" to .38, "yt" to .27, "ch" to .16, "wa" to .12, "gm" to .07)
            .associate { (p, s) -> p to Usage((list.sum() * s).toLong(), (40 * s).toInt() + 1) }
        return DayUsage(day, list, apps)
    }
    private val scales = listOf(.9f, .7f, .6f, .75f, .8f, .5f, .65f)
    private val days = scales.drop(1).mapIndexed { i, s -> day(now - 6 + i, s) } + day(now, .55f, 20)
    private val week = weekSummary(
        scales.withIndex().associate { (i, s) -> now - 7 + i to hours(s) } +
            listOf(.8f, .95f, .7f, 1f, .75f, .9f, .85f).withIndex().associate { (i, s) -> now - 14 + i to hours(s) },
        now,
    )

    /** One letter per day up to yesterday: y within the goal, n over it. */
    private fun streak(text: String) = Streak(text.withIndex().associate { now - text.length + it.index to (it.value == 'y') }, now)

    private fun state(id: String, name: String, targets: Set<String>, week: Week, usage: Usage, pending: Spec? = null) =
        Plan(Spec(targets, week), pending, now + 1).let { LimitState(Rule.of(id, name, "", it), it, usage, now) }
    private val group = state("group:1", "Social", setOf("ig", "rd", "wa", "web:reddit.com"), Week(Limits(60, 10)), Usage(42 * MINUTE_MS, 6))
    private val limits = listOf(
        group,
        state(
            "yt", "YouTube", setOf("yt", "web:youtube.com"), Week(Limits(45), Limits(120), setOf(6, 7)), Usage(45 * MINUTE_MS, 9),
            Spec(setOf("yt", "web:youtube.com"), Week(Limits(60), Limits(120), setOf(6, 7))),
        ),
        state("web:x.com", "x.com", setOf("web:x.com"), Week(Limits(0)), Usage()),
        state("part:reels", "Reels", setOf("part:reels"), Week(Limits(0)), Usage()),
        state("part:shorts", "Shorts", setOf("part:shorts"), Week(Limits(0)), Usage()),
    )
    private val apps = names.map { (p, l) -> PickItem(InstalledApp(p, l, -1), days.last().apps[p] ?: Usage()) } +
        PickItem(InstalledApp("z", "Calendar", -1), Usage())

    private fun shot(name: String, dark: Boolean = false, tab: String? = null, content: @Composable () -> Unit) =
        captureRoboImage("build/shots/$name.png") {
            GuardTheme(dark, motion = false) {
                Box(Modifier.fillMaxSize()) {
                    content()
                    if (tab != null) Box(Modifier.align(Alignment.BottomCenter)) { NavBar(tab) {} }
                }
            }
        }

    @Composable
    private fun Today(goal: Int = 300, list: List<LimitState> = limits, run: String = "ynyyyyy", weekReady: Boolean = false) =
        TodayScreen(days.last(), goal, list, now, 6, streak(run), weekReady, true, true, 19, label, {}, {}, {})

    @Composable
    private fun Prompt(minutes: Int?, target: String = "ig", name: String = "Instagram", group: String? = null) = PromptScreen(
        target, name, false, 18 * MINUTE_MS, 4, 0.7f, group, listOf(5, 10, 15, 30), Prefs.ALL_REASONS, minutes, { _, _ -> }, {},
    )

    @Composable
    private fun Block(target: String, name: String, title: String, detail: String, leave: String, until: Long? = 192, ideas: Int = 3) = BlockScreen(
        target, name, title, detail, QUOTES[3], Prefs.ALL_IDEAS.take(ideas), until?.let { System.currentTimeMillis() + it * MINUTE_MS }, leave, {}, {},
    )

    @Composable
    private fun Focus(until: Long, covers: String = "3 apps and 2 websites") =
        FocusScreen(until, 25, covers, true, SleepState(true, 1380, 420, false), {}, {}, {}, {}, {})

    @Composable
    private fun Edit(draft: Draft, used: Usage, websites: List<String>) = EditScreen(draft, used, websites, 4, label, {}, {}, {}, {}, {})

    @Test fun today() = shot("today", tab = "today") { Today() }
    @Test @Config(qualifiers = LONG) fun todayLong() = shot("today_long", tab = "today") { Today(weekReady = true) }
    @Test @Config(qualifiers = LONG) fun todayDark() = shot("today_dark", true, "today") { Today(run = "yyyyyyy") }
    @Test @Config(qualifiers = LONG) fun todayNew() = shot("today_new", tab = "today") { Today(200, emptyList(), "") }
    @Test @Config(qualifiers = "w393dp-h1900dp-xhdpi") fun insights() = shot("insights", tab = "insights") {
        InsightsScreen(days, 240, listOf("Look something up" to 9, "I'm bored" to 6), streak("yyyyyyyyynyyyyy"), week, true, label) {}
    }
    @Test @Config(qualifiers = LONG) fun week() = shot("week") { WeekScreen(week, 300, "Look something up" to 14) {} }
    @Test @Config(qualifiers = LONG) fun weekDark() = shot("week_dark", true) { WeekScreen(week, 300, null) {} }
    @Test fun focus() = shot("focus", tab = "focus") { Focus(0) }
    @Test fun focusRunning() = shot("focus_running", tab = "focus") { Focus(System.currentTimeMillis() + 17 * MINUTE_MS) }
    @Test @Config(qualifiers = "w393dp-h2400dp-xhdpi") fun settings() = shot("settings", tab = "settings") {
        SettingsScreen(Prefs(ApplicationProvider.getApplicationContext()), true, {}) {}
    }
    @Test fun add() = shot("add") { AddScreen({}) {} }
    @Test fun pick() = shot("pick") { PickScreen(apps, {}, {}) }
    @Test @Config(qualifiers = "w393dp-h1100dp-xhdpi") fun group() = shot("group") {
        GroupScreen(Draft("group:1", "Social").covering(listOf("ig", "rd")), apps, {}, { _, _ -> })
    }
    @Test fun sites() = shot("sites") { SitesScreen({ if (it == "youtube.com") "YouTube" else null }, {}, {}) }
    @Test fun videos() = shot("videos") {
        VideosScreen(PARTS.mapIndexed { i, part -> PartItem(part, i < 2, i == 1) }, {}, { _, _ -> })
    }
    @Test fun edit() = shot("edit") {
        Edit(Draft("ig", "Instagram", Spec(setOf("ig", "web:instagram.com"), Week(Limits(60, 10)))), Usage(72 * MINUTE_MS, 14), listOf("instagram.com"))
    }
    @Test @Config(qualifiers = "w393dp-h1700dp-xhdpi") fun editGroup() = shot("edit_group") {
        Edit(
            Draft("group:1", "Social", Spec(group.plan.active.targets, Week(Limits(30, 10), Limits(120), setOf(6, 7))), "Go outside", false),
            Usage(12 * MINUTE_MS, 3), listOf("reddit.com", "instagram.com", "web.whatsapp.com"),
        )
    }
    @Test fun promptTime() = shot("prompt_time") { Prompt(null, group = "Social") }
    @Test fun promptReason() = shot("prompt_reason") { Prompt(10) }
    @Test fun promptSite() = shot("prompt_site", true) { Prompt(null, "web:reddit.com", "reddit.com") }
    @Test fun note() = shot("note") { Box(Modifier.fillMaxSize(), Alignment.TopCenter) { NoteScreen("ig", "Instagram") } }
    @Test fun noteDark() = shot("note_dark", true) { Box(Modifier.fillMaxSize(), Alignment.TopCenter) { NoteScreen("web:reddit.com", "reddit.com") } }
    @Test fun block() = shot("block") { Block("ig", "Instagram", "Time limit reached", "Social: 1h a day", "Go to home screen") }
    @Test fun blockReels() = shot("block_reels") {
        Block("part:reels", "Reels", "Reels blocked", "The rest of Instagram still works", "Back to Instagram", null, 0)
    }
    @Test fun blockDark() = shot("block_dark", true) { Block("yt", "YouTube", "Sleep hours", "YouTube is paused", "Go to home screen") }
    @Test @Config(qualifiers = "w393dp-h1200dp-xhdpi") fun setup() = shot("setup") {
        SetupScreen(SetupState(true, true, false, false), {}, {}, {}, {}, {}, {}, {})
    }
}
