package com.screentime.controller.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.screentime.controller.data.LimitState
import com.screentime.controller.rules.DayUsage
import com.screentime.controller.rules.MINUTE_MS
import com.screentime.controller.rules.Streak
import com.screentime.controller.rules.WeekSummary
import com.screentime.controller.rules.duration
import com.screentime.controller.rules.isApp
import com.screentime.controller.rules.part
import com.screentime.controller.rules.site
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Space for the floating navigation bar. */
val NavSpace = 116.dp

@Composable
fun PageTitle(text: String) = Text(
    text, Modifier.statusBarsPadding().padding(top = 20.dp, bottom = 8.dp),
    style = MaterialTheme.typography.displaySmall,
)

private val PagePadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = NavSpace)

@Composable
fun TodayScreen(
    today: DayUsage?,
    goalMinutes: Int,
    limits: List<LimitState>?,
    day: Long,
    walkAways: Int,
    streak: Streak?,
    weekReady: Boolean,
    guardOn: Boolean,
    usageOn: Boolean,
    nowHour: Int,
    label: (String) -> String,
    go: (String) -> Unit,
    onApp: (String) -> Unit,
    onLimit: (LimitState) -> Unit,
) {
    // Blocked short videos share one card, because they only have an on and off switch.
    val (parts, others) = limits.orEmpty().partition { it.rule.id.part != null }
    Backdrop {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = NavSpace)) {
            item { Hero(today, goalMinutes, usageOn) }
            item {
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                    if (!guardOn || !usageOn) {
                        Panel {
                            Text("Finish setup", style = MaterialTheme.typography.titleLarge)
                            Muted(
                                if (!guardOn) "Limits can't work until Accessibility is on."
                                else "Turn on usage access to see your phone's screen time.",
                            )
                            PrimaryButton("Open setup") { go("setup") }
                        }
                    }
                    if (weekReady) WeekCard("Your week is ready", "See how it compares with the one before") { go("week") }
                    if (today != null) {
                        if (streak != null) StreakPanel(streak, goalMinutes, today.totalMs)
                        Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
                            Stat("${today.opens}", if (today.opens == 1) "app open" else "app opens", Modifier.weight(1f))
                            Stat("$walkAways", if (walkAways == 1) "time you walked away" else "times you walked away", Modifier.weight(1f))
                        }
                        HourPanel(today, nowHour)
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("Your limits", style = MaterialTheme.typography.headlineSmall)
                        Surface(Modifier.press { go("add") }, CircleShape, LocalPalette.current.ink, LocalPalette.current.paper) {
                            Icon(Icons.Plus, "Add a limit", Modifier.padding(12.dp))
                        }
                    }
                    if (limits?.isEmpty() == true) Suggestions(today, label, { go("add") }, onApp)
                }
            }
            items(others, key = { it.rule.id }) { limit ->
                LimitCard(limit, day, label, Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { onLimit(limit) }
            }
            if (parts.isNotEmpty()) item(key = "videos") {
                PartsCard(parts, Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { go("videos") }
            }
        }
    }
}

@Composable
private fun Hero(today: DayUsage?, goalMinutes: Int, usageOn: Boolean) {
    val p = LocalPalette.current
    val total = today?.totalMs ?: 0
    val goal = goalMinutes * MINUTE_MS
    val level by growTo(if (goal > 0) total.toFloat() / goal else 0f, 1_600)
    val counted by growTo(total.toFloat(), 1_200)
    val shape = RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp)
    Box(Modifier.fillMaxWidth().height(340.dp).clip(shape).background(p.tint)) {
        // The top of the panel is kept clear until the goal is actually reached.
        Tide({ if (level >= 1f) 1f else level * 0.92f }, p.tide)
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp)) {
            Text(
                LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
                style = MaterialTheme.typography.labelLarge,
            )
            Spacer(Modifier.weight(1f))
            Text("Screen time today", style = MaterialTheme.typography.titleMedium)
            Text(
                if (usageOn) duration(counted.toLong()) else "–", maxLines = 1,
                style = MaterialTheme.typography.displayLarge,
            )
            Text(
                when {
                    !usageOn -> "Needs usage access"
                    total <= goal -> "${duration(goal - total)} left of your ${duration(goal)} goal"
                    else -> "${duration(total - goal)} over your ${duration(goal)} goal"
                },
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
fun Stat(value: String, label: String, modifier: Modifier) = Panel(modifier.fillMaxHeight()) {
    Column {
        Text(value, maxLines = 1, style = MaterialTheme.typography.headlineLarge)
        Muted(label)
    }
}

@Composable
private fun HourPanel(today: DayUsage, nowHour: Int) {
    var hour by remember { mutableIntStateOf(nowHour) }
    Panel {
        Column {
            Text("${duration(today.hours[hour])} at ${hourLabel(hour)}", style = MaterialTheme.typography.titleLarge)
            Muted("Hour by hour. Tap a bar to see it.")
        }
        ColumnChart(
            today.hours, List(24) { if (it % 6 == 0) hourLabel(it) else "" }, hour,
            "Screen time by hour. " + today.hours.withIndex().filter { it.value > 0 }
                .joinToString { "${hourLabel(it.index)}: ${duration(it.value)}" },
        ) { hour = it }
    }
}

@Composable
private fun Suggestions(today: DayUsage?, label: (String) -> String, onAdd: () -> Unit, onEdit: (String) -> Unit) {
    val top = today?.apps.orEmpty().entries.filter { it.value.usedMs >= MINUTE_MS }
        .sortedByDescending { it.value.usedMs }.take(3)
    Panel {
        Text(
            if (top.isEmpty()) "Choose an app to limit" else "Start with one of today's top apps",
            style = MaterialTheme.typography.titleLarge,
        )
        top.forEachIndexed { i, (pkg, usage) ->
            RankRow(
                label(pkg), duration(usage.usedMs), usage.usedMs.toFloat() / top[0].value.usedMs, i,
                Modifier.press { onEdit(pkg) }.padding(vertical = 4.dp),
            ) { AppIcon(pkg, label(pkg)) }
        }
        PrimaryButton(if (top.isEmpty()) "Choose app" else "See all apps", onClick = onAdd)
    }
}

@Composable
private fun LimitCard(state: LimitState, day: Long, label: (String) -> String, modifier: Modifier, onClick: () -> Unit) {
    val limits = state.limits
    val usage = state.usage
    val targets = state.plan.active.targets
    Panel(modifier.press(onClick = onClick)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            LimitIcon(state.rule.id, state.rule.label, targets, label, 48.dp)
            Column(Modifier.weight(1f)) {
                Text(state.rule.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
                Muted(
                    when {
                        state.blocked -> blockedText(state.plan, day)
                        limits.isEmpty -> "No limit today"
                        state.rule.isGroup -> "Shared by ${count(targets.count { it.isApp }, "app")}"
                        targets.any { it.isApp } && targets.any { it.site != null } -> "App and website"
                        else -> "Tap to change"
                    },
                )
            }
        }
        limits.minutes?.takeIf { it > 0 }?.let {
            LimitLine("Time", "${duration(usage.usedMs)} of ${duration(it * MINUTE_MS)}", usage.usedMs.toFloat() / (it * MINUTE_MS))
        }
        limits.opens?.takeIf { limits.minutes != 0 }?.let { LimitLine("Opens", "${usage.opens} of $it", usage.opens.toFloat() / it) }
        pendingText(state.plan)?.let { Muted(it) }
    }
}

@Composable
private fun PartsCard(parts: List<LimitState>, modifier: Modifier, onClick: () -> Unit) = Panel(modifier.press(onClick = onClick)) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphIcon(Icons.Play, 48.dp)
        Column(Modifier.weight(1f)) {
            Text("Short videos", style = MaterialTheme.typography.titleLarge)
            Muted(listText(parts.map { it.rule.label }) + if (parts.size == 1) " is blocked" else " are blocked")
        }
    }
}

@Composable
private fun LimitLine(name: String, value: String, share: Float) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Muted(name)
            Text(value, style = MaterialTheme.typography.labelLarge)
        }
        Meter(share, full = share >= 1f)
    }
}

@Composable
fun InsightsScreen(
    days: List<DayUsage>?,
    goalMinutes: Int,
    reasons: List<Pair<String, Int>>,
    streak: Streak,
    week: WeekSummary?,
    usageOn: Boolean,
    label: (String) -> String,
    go: (String) -> Unit,
) {
    var picked by rememberSaveable { mutableStateOf<Int?>(null) }
    Backdrop {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PagePadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { PageTitle("Insights") }
            if (!usageOn) item {
                Panel {
                    Text("Usage access is off", style = MaterialTheme.typography.titleLarge)
                    Muted("Turn it on to see your screen time, including days before you installed this app.")
                    PrimaryButton("Open setup") { go("setup") }
                }
            }
            if (week != null) item {
                WeekCard("Your week", weekLine(week)) { go("week") }
            }
            if (usageOn && days != null) {
                val index = picked ?: days.lastIndex
                val day = days[index]
                // Today is not finished, so it does not count towards the average or the goal score.
                val past = days.dropLast(1).filter { it.hasData }
                val goal = goalMinutes * MINUTE_MS
                item {
                    Panel {
                        Column {
                            Text(duration(day.totalMs), style = MaterialTheme.typography.displayMedium)
                            Muted(dayName(day.day, days.last().day) + " · " + count(day.opens, "app open"))
                        }
                        ColumnChart(
                            days.map { it.totalMs },
                            days.map { LocalDate.ofEpochDay(it.day).format(DateTimeFormatter.ofPattern("EEE")) }, index,
                            "Screen time by day. " + days.joinToString { "${dayName(it.day, days.last().day)}: ${duration(it.totalMs)}" },
                            height = 210.dp, goalMs = goal,
                        ) { picked = it }
                        Muted("Dashed line: your ${duration(goal)} goal. Tap a day to see it.")
                    }
                }
                item {
                    Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
                        Stat(
                            if (past.isEmpty()) "–" else duration(past.sumOf { it.totalMs } / past.size),
                            "daily average", Modifier.weight(1f),
                        )
                        Stat("${past.count { it.totalMs <= goal }} of ${past.size}", "days within goal", Modifier.weight(1f))
                    }
                }
                item { MilestonePanel(streak) }
                item {
                    val apps = day.apps.entries.filter { it.value.usedMs > 0 }.sortedByDescending { it.value.usedMs }.take(8)
                    Panel {
                        Text("Top apps, ${dayName(day.day, days.last().day).lowercaseToday()}", style = MaterialTheme.typography.titleLarge)
                        if (apps.isEmpty()) Muted("Your phone has no record for this day.")
                        apps.forEachIndexed { i, (pkg, usage) ->
                            RankRow(label(pkg), duration(usage.usedMs), usage.usedMs.toFloat() / apps[0].value.usedMs, i) {
                                AppIcon(pkg, label(pkg), 40.dp)
                            }
                        }
                    }
                }
            }
            item {
                Panel {
                    Text("Why you open limited apps", style = MaterialTheme.typography.titleLarge)
                    if (reasons.isEmpty()) Muted("The reasons you choose will add up here over 7 days.")
                    reasons.take(6).forEachIndexed { i, (reason, n) ->
                        RankRow(reason, "$n×", n.toFloat() / reasons[0].second, i)
                    }
                }
            }
        }
    }
}

private fun dayName(day: Long, today: Long): String = when (day) {
    today -> "Today"
    today - 1 -> "Yesterday"
    else -> LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("EEEE, d MMM"))
}

private fun String.lowercaseToday() = if (this == "Today" || this == "Yesterday") lowercase() else this

class SleepState(val on: Boolean, val start: Int, val end: Int, val active: Boolean)

@Composable
fun FocusScreen(
    until: Long,
    minutes: Int,
    /** What focus closes, such as "3 apps". Empty if nothing has a limit yet. */
    covers: String,
    quiet: Boolean,
    sleep: SleepState,
    onStart: (Int) -> Unit,
    onEnd: () -> Unit,
    onQuiet: (Boolean) -> Unit,
    onSleep: (SleepState) -> Unit,
    onAdd: () -> Unit,
) {
    var chosen by rememberSaveable { mutableIntStateOf(minutes) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(until) {
        while (true) {
            now = System.currentTimeMillis()
            delay(500)
        }
    }
    val left = until - now
    Backdrop(if (left > 0) 0.7f else 0.32f) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PagePadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { PageTitle(if (left > 0) "Stay with it" else "Focus") }
            item {
                Panel {
                    if (left > 0) {
                        FocusRing(left, minutes)
                        HoldButton("Hold to end early", onEnd)
                        if (quiet) {
                            val end = Instant.ofEpochMilli(until).atZone(ZoneId.systemDefault())
                            Muted("Notifications from limited apps are held back until ${clock(end.hour * 60 + end.minute)}, even if you end early.")
                        }
                    } else {
                        Text("Pause everything you limit", style = MaterialTheme.typography.titleLarge)
                        if (covers.isEmpty()) {
                            Muted("Focus closes the apps and websites you've set limits on. Add one first.")
                            PrimaryButton("Add a limit", onClick = onAdd)
                        } else {
                            Muted("$covers will stay closed until the timer ends.")
                            CountWheel(chosen, 5..180 step 5, "Focus length", { duration(it * MINUTE_MS) }) { chosen = it }
                            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Quiet notifications", style = MaterialTheme.typography.titleMedium)
                                    Muted("Hold them back from limited apps")
                                }
                                GuardSwitch(quiet, onChange = onQuiet)
                            }
                            PrimaryButton("Start focus") { onStart(chosen) }
                        }
                    }
                }
            }
            item { SleepPanel(sleep, onSleep) }
        }
    }
}

@Composable
private fun FocusRing(left: Long, minutes: Int) {
    val p = LocalPalette.current
    val share = (left.toFloat() / (minutes * MINUTE_MS)).coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth(), Alignment.Center) {
        Box(Modifier.size(260.dp), Alignment.Center) {
            Canvas(Modifier.fillMaxWidth().aspectRatio(1f).padding(12.dp)) {
                val stroke = Stroke(18.dp.toPx(), cap = StrokeCap.Round)
                drawArc(p.tint, 0f, 360f, false, Offset.Zero, Size(size.width, size.height), style = stroke)
                drawArc(p.barOn, -90f, 360f * share, false, Offset.Zero, Size(size.width, size.height), style = stroke)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val s = left / 1_000
                val text = if (s >= 3_600) "%d:%02d:%02d".format(s / 3_600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
                Text(text, style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"))
                Muted("left")
            }
        }
    }
}

/** Needs a three-second press, so ending early is a decision and not a reflex. */
@Composable
private fun HoldButton(text: String, onDone: () -> Unit) {
    val p = LocalPalette.current
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Box(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(24.dp)).background(p.tint)
            .semantics {
                role = Role.Button
                onClick(text) { onDone(); true }
            }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    val fill = scope.launch {
                        progress.animateTo(1f, tween(3_000, easing = LinearEasing))
                        onDone()
                    }
                    tryAwaitRelease()
                    fill.cancel()
                    scope.launch { progress.animateTo(0f) }
                })
            },
        Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) { drawRect(p.tide, size = Size(size.width * progress.value, size.height)) }
        Text(text, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
fun GuardSwitch(on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Switch(
        on, onChange, enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedTrackColor = p.ink, checkedThumbColor = p.paper,
            uncheckedTrackColor = p.tint, uncheckedThumbColor = p.muted, uncheckedBorderColor = p.tint,
        ),
    )
}

@Composable
private fun SleepPanel(sleep: SleepState, onChange: (SleepState) -> Unit) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    Panel {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Sleep hours", style = MaterialTheme.typography.titleLarge)
                Muted(
                    if (sleep.active) "On now. You can change it after ${clock(sleep.end)}."
                    else "Close everything you limit, every night.",
                )
            }
            GuardSwitch(sleep.on, !sleep.active) { onChange(SleepState(it, sleep.start, sleep.end, false)) }
        }
        if (sleep.on) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TimeButton("From", sleep.start, editing == "start", !sleep.active, Modifier.weight(1f)) {
                    editing = if (editing == "start") null else "start"
                }
                TimeButton("To", sleep.end, editing == "end", !sleep.active, Modifier.weight(1f)) {
                    editing = if (editing == "end") null else "end"
                }
            }
            if (!sleep.active && editing == "start") {
                ClockWheel(sleep.start, "Sleep starts") { onChange(SleepState(true, it, sleep.end, false)) }
            }
            if (!sleep.active && editing == "end") {
                ClockWheel(sleep.end, "Sleep ends") { onChange(SleepState(true, sleep.start, it, false)) }
            }
        }
    }
}

@Composable
private fun TimeButton(name: String, minutes: Int, on: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    Surface(modifier.press(enabled, onClick), ChipShape, if (on) p.ink else p.tint, if (on) p.paper else p.ink) {
        Column(Modifier.padding(16.dp)) {
            Text(name, style = MaterialTheme.typography.bodySmall)
            Text(clock(minutes), style = MaterialTheme.typography.titleLarge)
        }
    }
}
