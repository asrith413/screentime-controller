package com.screentime.controller.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val RowHeight = 56.dp

/** Stops a wheel from also scrolling the page behind it. */
private val KeepScroll = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = available
    override suspend fun onPostFling(consumed: Velocity, available: Velocity) = available
}

/** A scrolling picker. The value in the middle is the chosen one. */
@Composable
fun Wheel(
    values: List<Int>,
    initial: Int,
    name: String,
    modifier: Modifier = Modifier,
    label: (Int) -> String = { it.toString() },
    onChange: (Int) -> Unit,
) {
    val start = remember { values.indices.minBy { abs(values[it] - initial) } }
    val list = rememberLazyListState(start)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val rowPx = with(LocalDensity.current) { RowHeight.toPx() }
    val change by rememberUpdatedState(onChange)
    val position by remember { derivedStateOf { list.firstVisibleItemIndex + list.firstVisibleItemScrollOffset / rowPx } }
    val centre by remember { derivedStateOf { position.roundToInt().coerceIn(values.indices) } }

    LaunchedEffect(Unit) {
        snapshotFlow { centre }.drop(1).collect {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            change(values[it])
        }
    }
    LazyColumn(
        modifier.height(RowHeight * 3).nestedScroll(KeepScroll).clearAndSetSemantics {
            contentDescription = name
            stateDescription = label(values[centre])
            progressBarRangeInfo = ProgressBarRangeInfo(centre.toFloat(), 0f..values.lastIndex.toFloat(), values.size)
            setProgress { to -> scope.launch { list.scrollToItem(to.roundToInt().coerceIn(values.indices)) }; true }
        },
        list, PaddingValues(vertical = RowHeight),
        horizontalAlignment = Alignment.CenterHorizontally,
        flingBehavior = rememberSnapFlingBehavior(list),
    ) {
        itemsIndexed(values) { index, value ->
            Box(
                Modifier.fillMaxWidth().height(RowHeight)
                    .graphicsLayer {
                        val away = abs(index - position).coerceAtMost(1.5f)
                        alpha = 1f - 0.6f * away.coerceAtMost(1f)
                        scaleX = 1f - 0.32f * away
                        scaleY = scaleX
                        rotationX = (index - position).coerceIn(-1.5f, 1.5f) * -28f
                    }
                    .clickable(remember { MutableInteractionSource() }, null) {
                        scope.launch { list.animateScrollToItem(index) }
                    },
                Alignment.Center,
            ) { Text(label(value), style = MaterialTheme.typography.displaySmall, maxLines = 1) }
        }
    }
}

/** Band behind the chosen row, shared by the wheels inside it. */
@Composable
private fun WheelRow(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth(), Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(RowHeight).background(LocalPalette.current.tint, ChipShape))
        Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) { content() }
    }
}

@Composable
fun DurationWheel(minutes: Int, maxHours: Int, step: Int = 1, onChange: (Int) -> Unit) {
    WheelRow {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Wheel((0..maxHours).toList(), minutes / 60, "Hours", Modifier.weight(1f), { "$it h" }) {
                onChange(it * 60 + minutes % 60)
            }
            Wheel((0..59 step step).toList(), minutes % 60, "Minutes", Modifier.weight(1f), { "$it min" }) {
                onChange(minutes / 60 * 60 + it)
            }
        }
    }
}

@Composable
fun CountWheel(value: Int, values: IntProgression, name: String, label: (Int) -> String, onChange: (Int) -> Unit) {
    WheelRow { Wheel(values.toList(), value, name, Modifier.fillMaxWidth(), label, onChange) }
}

fun clock(minutes: Int): String {
    val h = minutes / 60 % 24
    return "%d:%02d %s".format(if (h % 12 == 0) 12 else h % 12, minutes % 60, if (h < 12) "AM" else "PM")
}

@Composable
fun ClockWheel(minutes: Int, name: String, onChange: (Int) -> Unit) {
    WheelRow { Wheel((0 until 1440 step 15).toList(), minutes, name, Modifier.fillMaxWidth(), ::clock, onChange) }
}
