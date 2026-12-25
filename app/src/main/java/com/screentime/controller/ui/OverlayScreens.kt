package com.screentime.controller.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.screentime.controller.rules.BlockReason
import com.screentime.controller.rules.Decision
import com.screentime.controller.rules.MINUTE_MS
import com.screentime.controller.rules.duration
import com.screentime.controller.rules.part
import kotlinx.coroutines.delay

/** "18m left · 4 opens left" */
fun leftText(timeLeftMs: Long?, opensLeft: Int?): String = listOfNotNull(
    timeLeftMs?.let { "${duration(it)} left" },
    opensLeft?.let { if (it == 1) "last open" else "$it opens left" },
).joinToString(" · ")

@Composable
fun PromptScreen(
    target: String,
    label: String,
    timeUp: Boolean,
    timeLeftMs: Long?,
    opensLeft: Int?,
    share: Float,
    /** The group whose shared limit is the one running out first. */
    group: String?,
    times: List<Int>,
    reasons: List<String>,
    initialMinutes: Int? = null,
    onOpen: (minutes: Int, reason: String) -> Unit,
    onLeave: () -> Unit,
) {
    // Rounded up, so the last partial minute can still be used.
    val minutesLeft = timeLeftMs?.let { ((it + MINUTE_MS - 1) / MINUTE_MS).toInt() }
    val options = remember {
        if (minutesLeft == null) times
        else times.filter { it < minutesLeft } + listOfNotNull(minutesLeft.takeIf { it <= times.max() })
    }
    var minutes by remember { mutableStateOf(initialMinutes) }
    var reason by remember { mutableStateOf<String?>(null) }

    Backdrop(0.12f + 0.6f * share) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp)) {
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                TargetIcon(target, label, 52.dp)
                Column {
                    Text(label, style = MaterialTheme.typography.titleLarge)
                    Text(
                        (if (group != null) "$group: " else "") + leftText(timeLeftMs, opensLeft) + " today",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            AnimatedContent(
                minutes, Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    val way = if (targetState != null) 1 else -1
                    (slideInHorizontally { it / 3 * way } + fadeIn()) togetherWith
                        (slideOutHorizontally { -it / 3 * way } + fadeOut())
                },
                label = "step",
            ) { chosen ->
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 28.dp),
                    Arrangement.spacedBy(20.dp),
                ) {
                    if (chosen == null) {
                        Text(
                            if (timeUp) "Time's up.\nNeed more?" else "How long\ndo you need?",
                            style = MaterialTheme.typography.displayMedium,
                        )
                        TimeTiles(options) { minutes = it }
                    } else {
                        Text("What's the\nreason?", style = MaterialTheme.typography.displayMedium)
                        Choices(reasons, { it == reason }, { it }, off = LocalPalette.current.card) { reason = it }
                    }
                }
            }
            val m = minutes
            AnimatedVisibility(m != null && reason != null, enter = fadeIn() + expandVertically()) {
                PrimaryButton("Open for ${m ?: 0} min") {
                    val r = reason
                    if (m != null && r != null) onOpen(m, r)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.SpaceBetween) {
                if (m != null) QuietButton("Change time") { minutes = null }
                QuietButton(if (timeUp) "I'm done" else "Not now", if (m == null) Modifier.weight(1f) else Modifier, onLeave)
            }
        }
    }
}

@Composable
private fun TimeTiles(options: List<Int>, onPick: (Int) -> Unit) {
    val columns = if (options.size > 4) 3 else 2
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        options.chunked(columns).forEachIndexed { row, group ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                group.forEachIndexed { i, value ->
                    Surface(
                        Modifier.weight(1f).appear(row * columns + i).press { onPick(value) },
                        CardShape, LocalPalette.current.card, LocalPalette.current.ink,
                    ) {
                        Column(Modifier.heightIn(min = 112.dp).padding(18.dp), Arrangement.Center) {
                            Text("$value", style = MaterialTheme.typography.displayMedium)
                            Muted(if (value == 1) "minute" else "minutes")
                        }
                    }
                }
                repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** How long the one-minute warning stays, sliding in and out included. */
const val NOTE_MS = 4_000L

/** Slides in at the top while [target] is in use, and out again before its window closes. */
@Composable
fun NoteScreen(target: String, label: String) {
    val p = LocalPalette.current
    val motion = LocalMotion.current
    val shown = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (!motion) return@LaunchedEffect
        shown.animateTo(1f, tween(380))
        delay(NOTE_MS - 1_000)
        shown.animateTo(0f, tween(300))
    }
    Surface(
        Modifier.padding(16.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            .graphicsLayer { alpha = shown.value; translationY = (shown.value - 1) * 24.dp.toPx() },
        CardShape, p.tide, p.ink,
    ) {
        Row(Modifier.padding(12.dp).padding(end = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            TargetIcon(target, label)
            Column {
                Text("1 minute left", style = MaterialTheme.typography.titleLarge)
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Rises into place, each one a little after the one before. */
@Composable
fun Modifier.appear(order: Int, delay: Int = 0): Modifier {
    val show by growTo(1f, 380, delay + 60 * order)
    return graphicsLayer { alpha = show; translationY = (1 - show) * 24.dp.toPx() }
}

fun blockTitle(reason: BlockReason, target: String): String = when {
    reason == BlockReason.FOCUS -> "You're focusing"
    reason == BlockReason.SLEEP -> "Sleep hours"
    target.part != null -> "${target.part?.name} blocked"
    reason == BlockReason.TIME -> "Time limit reached"
    else -> "Open limit reached"
}

fun blockDetail(block: Decision.Block, target: String, label: String): String {
    val budget = block.budget ?: return "$label is paused"
    target.part?.let { return "The rest of ${it.appName} still works" }
    val minutes = budget.limits.minutes
    return "${budget.name}: " + when {
        block.reason == BlockReason.OPENS -> "${budget.limits.opens} opens a day"
        minutes == 0 -> "blocked all day"
        else -> "${duration((minutes ?: 0) * MINUTE_MS)} a day"
    }
}

@Composable
fun BlockScreen(
    target: String,
    label: String,
    title: String,
    detail: String,
    message: String,
    ideas: List<String>,
    /** When it can be used again, or null if that is not known. */
    untilMs: Long?,
    leaveText: String,
    onIdea: (String) -> Unit,
    onLeave: () -> Unit,
) {
    val p = LocalPalette.current
    val flood by growTo(1f, 1_300)
    val show by growTo(1f, 700, 700)
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var chosen by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            now = System.currentTimeMillis()
        }
    }
    LaunchedEffect(chosen) {
        // A moment to see the choice before the screen goes away.
        chosen?.let { delay(800); onIdea(it) }
    }
    Box(Modifier.fillMaxSize()) {
        Tide({ flood }, p.tide)
        Breath(Modifier.align(Alignment.Center))
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp)
                .graphicsLayer { alpha = show; translationY = (1 - show) * 30.dp.toPx() },
        ) {
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                TargetIcon(target, label, 52.dp)
                Column {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    Text(detail, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
                Arrangement.Center,
            ) {
                Text(
                    message,
                    style = (if (message.length > 90) MaterialTheme.typography.headlineMedium
                    else MaterialTheme.typography.headlineLarge).copy(lineBreak = LineBreak.Heading),
                )
                if (ideas.isNotEmpty()) {
                    Text("Instead, you could", Modifier.padding(top = 32.dp, bottom = 10.dp), style = MaterialTheme.typography.titleMedium)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ideas.forEachIndexed { i, idea ->
                            Idea(idea, idea == chosen, Modifier.appear(i, 900)) { if (chosen == null) chosen = idea }
                        }
                    }
                }
            }
            if (untilMs != null) {
                Text(
                    "Back in ${duration((untilMs - now).coerceAtLeast(1))}",
                    Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                )
            }
            PrimaryButton(leaveText, onClick = onLeave)
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun Idea(text: String, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    val fill by animateColorAsState(if (chosen) p.ink else p.card, label = "idea")
    Surface(modifier.fillMaxWidth().press(onClick = onClick), ChipShape, fill, if (chosen) p.paper else p.ink) {
        Row(
            Modifier.heightIn(min = 56.dp).padding(horizontal = 18.dp, vertical = 10.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Icon(if (chosen) Icons.Check else Icons.Next, null)
        }
    }
}

/** Rings that swell and settle at the pace of a slow breath. */
@Composable
private fun Breath(modifier: Modifier) {
    val ink = LocalPalette.current.ink
    val size = if (LocalMotion.current) {
        rememberInfiniteTransition(label = "breath").animateFloat(
            0.72f, 1f, infiniteRepeatable(tween(4_200), RepeatMode.Reverse), label = "size",
        )
    } else {
        remember { mutableStateOf(0.9f) }
    }
    Canvas(modifier.fillMaxWidth().height(420.dp)) {
        for (ring in 1..3) drawCircle(ink.copy(alpha = 0.045f), this.size.minDimension / 2 * size.value * ring / 2.6f)
    }
}
