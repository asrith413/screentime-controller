package com.screentime.controller.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.screentime.controller.rules.MILESTONES
import com.screentime.controller.rules.MINUTE_MS
import com.screentime.controller.rules.Streak
import com.screentime.controller.rules.WeekSummary
import com.screentime.controller.rules.duration
import kotlin.math.abs

/** The last seven full days next to the seven before. [reason] is the most common one, with how often it was given. */
@Composable
fun WeekScreen(week: WeekSummary?, goalMinutes: Int, reason: Pair<String, Int>?, onBack: () -> Unit) {
    val p = LocalPalette.current
    Backdrop {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.padding(top = 12.dp, bottom = 4.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                BackButton(onBack)
                Text("Your week", style = MaterialTheme.typography.headlineMedium)
            }
            if (week == null) {
                Panel { Muted("Your first summary appears after one full day.") }
                return@Column
            }
            val share by growTo(week.average.toFloat() / (goalMinutes * MINUTE_MS), 1_500)
            Box(Modifier.fillMaxWidth().heightIn(min = 250.dp).clip(RoundedCornerShape(40.dp)).background(p.tint)) {
                Box(Modifier.matchParentSize()) { Tide({ if (share >= 1f) 1f else share * 0.92f }, p.tide) }
                Column(Modifier.padding(24.dp)) {
                    Text(weekRange(week.firstDay), style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(44.dp))
                    Text("Daily average", style = MaterialTheme.typography.titleMedium)
                    Text(duration(week.average), maxLines = 1, style = MaterialTheme.typography.displayLarge)
                    Text(compareText(week), style = MaterialTheme.typography.titleMedium)
                }
            }
            DaysPanel(week)
            HoursPanel(week)
            Panel {
                if (reason == null) {
                    Text("Why you open limited apps", style = MaterialTheme.typography.titleLarge)
                    Muted("The reason you choose most often will show up here.")
                } else {
                    Muted("Your most common reason")
                    Text(reason.first, style = MaterialTheme.typography.headlineLarge)
                    Muted("Chosen ${count(reason.second, "time")} in these 7 days")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DaysPanel(week: WeekSummary) = Panel {
    var picked by rememberSaveable { mutableIntStateOf(week.days.indexOfLast { it != null }) }
    val name = dayText(week.firstDay + picked, "EEEE")
    val now = week.days[picked]
    val before = week.before[picked]
    Column {
        Text(if (now == null) "No record for $name" else "${duration(now)} on $name", style = MaterialTheme.typography.titleLarge)
        val change = (now ?: 0) - (before ?: 0)
        Muted(
            when {
                now == null || before == null -> "Tap a day to see it."
                abs(change) < MINUTE_MS -> "The same as the $name before"
                else -> "${duration(abs(change))} ${if (change < 0) "less" else "more"} than the $name before"
            },
        )
    }
    ColumnChart(
        week.days.map { it ?: 0 }, List(7) { dayText(week.firstDay + it, "EEE") }, picked,
        "Screen time by day. " + week.days.indices.joinToString { i ->
            dayText(week.firstDay + i, "EEEE") + ": " + (week.days[i]?.let(::duration) ?: "no record") +
                (week.before[i]?.let { ", ${duration(it)} a week earlier" } ?: "")
        },
        height = 200.dp, marks = week.before,
    ) { picked = it }
    if (week.before.any { it != null }) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(22.dp, 3.dp).background(LocalPalette.current.ink, CircleShape))
            Muted("The same day a week earlier")
        }
    }
}

@Composable
private fun HoursPanel(week: WeekSummary) = Panel {
    var picked by rememberSaveable { mutableIntStateOf(week.hardestHour) }
    Column {
        Muted(if (picked == week.hardestHour) "Your hardest hour" else "On an average day")
        Text(
            if (picked == week.hardestHour) "${hourLabel(picked)} to ${hourLabel((picked + 1) % 24)}"
            else "${duration(week.hours[picked])} at ${hourLabel(picked)}",
            style = MaterialTheme.typography.headlineLarge,
        )
        if (picked == week.hardestHour) Muted("${duration(week.hours[picked])} of that hour goes to your phone on an average day.")
    }
    ColumnChart(
        week.hours, List(24) { if (it % 6 == 0) hourLabel(it) else "" }, picked,
        "Average screen time by hour. Highest at ${hourLabel(week.hardestHour)}: ${duration(week.hours[week.hardestHour])}",
    ) { picked = it }
}

/** Opens the weekly summary. Dark, so it stands out from the panels around it. */
@Composable
fun WeekCard(title: String, text: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Surface(Modifier.fillMaxWidth().press(onClick = onClick), CardShape, p.ink, p.paper) {
        Row(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(text, style = MaterialTheme.typography.bodyMedium)
            }
            Icon(Icons.Next, null)
        }
    }
}

/** The last seven days as circles. Today's fills up like the wave while the goal is being used. */
@Composable
fun StreakPanel(streak: Streak, goalMinutes: Int, usedToday: Long) {
    val p = LocalPalette.current
    val back = if (streak.isMilestone) p.tide else p.card
    Surface(Modifier.fillMaxWidth(), CardShape, back, p.ink) {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(16.dp)) {
            Column {
                Text(streakTitle(streak), style = MaterialTheme.typography.headlineMedium)
                Text(
                    streakText(streak, goalMinutes), color = if (streak.isMilestone) p.ink else p.muted,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                for (day in streak.today - 6..streak.today) {
                    val within = streak.within[day]
                    val today = day == streak.today
                    val state = if (today) "today" else if (within == null) "no record" else if (within) "within your goal" else "over your goal"
                    Column(
                        Modifier.clearAndSetSemantics { contentDescription = "${dayText(day, "EEEE")}: $state" },
                        Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
                    ) {
                        when {
                            today -> TodayCircle(usedToday.toFloat() / (goalMinutes * MINUTE_MS), if (streak.isMilestone) p.card else p.tint)
                            within == true -> Box(Modifier.size(36.dp).background(p.ink, CircleShape), Alignment.Center) {
                                Icon(Icons.Check, null, Modifier.size(20.dp), p.paper)
                            }
                            within == false -> Box(Modifier.size(36.dp).background(if (streak.isMilestone) p.card else p.tint, CircleShape))
                            else -> Box(Modifier.size(36.dp).border(2.dp, if (streak.isMilestone) p.ink else p.tint, CircleShape))
                        }
                        Text(if (today) "Now" else dayText(day, "EEE"), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun TodayCircle(share: Float, back: Color) {
    val p = LocalPalette.current
    val level by growTo(share.coerceIn(0f, 1f), 1_200)
    Canvas(Modifier.size(36.dp).clip(CircleShape).background(back).border(2.dp, p.ink, CircleShape)) {
        drawRect(p.barOn, Offset(0f, size.height * (1 - level)))
    }
}

/** Reached milestones stay reached. The next one fills up with the current run. */
@Composable
fun MilestonePanel(streak: Streak) = Panel {
    Text("Days in a row", style = MaterialTheme.typography.titleLarge)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        for ((value, name) in listOf(streak.now to "now", streak.best to "longest")) {
            Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                Text("$value", Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineLarge)
                Muted(name, Modifier.alignByBaseline())
            }
        }
    }
    val next = MILESTONES.firstOrNull { it > streak.best }
    MILESTONES.chunked(4).forEach { row ->
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            row.forEach { Badge(it, if (it <= streak.best) 1f else if (it == next) streak.now.toFloat() / it else 0f) }
        }
    }
}

@Composable
private fun Badge(days: Int, share: Float) {
    val p = LocalPalette.current
    val level by growTo(share, 1_200, 200)
    Box(
        Modifier.size(68.dp).clip(CircleShape).background(p.tint)
            .clearAndSetSemantics { contentDescription = "$days days" + if (share >= 1f) ", reached" else "" },
        Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) { drawRect(p.tide, Offset(0f, size.height * (1 - level))) }
        Text("$days", color = if (share > 0f) p.ink else p.muted, style = MaterialTheme.typography.titleLarge)
    }
}
