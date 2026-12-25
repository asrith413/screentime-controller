package com.screentime.controller.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.screentime.controller.rules.MINUTE_MS
import com.screentime.controller.rules.duration

private const val HOUR = 60 * MINUTE_MS
private val STEPS = listOf(10, 20, 30, 40, 60, 120, 240, 360, 480, 720, 960, 1440).map { it * MINUTE_MS }

/**
 * Columns of time. Tap or drag across to choose one; the caller shows its value.
 * [marks] are drawn as short lines across the columns, to compare each with an earlier value.
 */
@Composable
fun ColumnChart(
    values: List<Long>,
    labels: List<String>,
    selected: Int?,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 170.dp,
    goalMs: Long? = null,
    marks: List<Long?> = emptyList(),
    onSelect: (Int) -> Unit,
) {
    val p = LocalPalette.current
    val grow by growTo(1f, 800, 150)
    val measurer = rememberTextMeasurer()
    val small = MaterialTheme.typography.labelSmall.copy(color = p.muted)
    val select by rememberUpdatedState(onSelect)
    val biggest = maxOf(values.maxOrNull() ?: 0, goalMs ?: 0, marks.maxOfOrNull { it ?: 0 } ?: 0)
    val top = STEPS.firstOrNull { it >= biggest } ?: (24 * HOUR)

    fun Modifier.pick() = pointerInput(values.size) {
        fun at(x: Float) = (x / size.width * values.size).toInt().coerceIn(values.indices)
        detectTapGestures { select(at(it.x)) }
    }.pointerInput(values.size) {
        detectHorizontalDragGestures { change, _ ->
            select((change.position.x / size.width * values.size).toInt().coerceIn(values.indices))
        }
    }

    Canvas(
        modifier.fillMaxWidth().height(height).pick().semantics { contentDescription = description },
    ) {
        val labelSpace = 24.dp.toPx()
        val headSpace = 18.dp.toPx()
        val base = size.height - labelSpace
        val plot = base - headSpace
        val slot = size.width / values.size
        val width = minOf(slot - 3.dp.toPx(), 24.dp.toPx())
        val radius = CornerRadius(minOf(4.dp.toPx(), width / 2))

        for (share in listOf(0f, 0.5f, 1f)) {
            val y = base - plot * share
            drawLine(p.tint, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        }
        val scale = measurer.measure(duration(top), small)
        drawText(scale, topLeft = Offset(size.width - scale.size.width, 0f))

        values.forEachIndexed { i, value ->
            val left = slot * i + (slot - width) / 2
            if (value > 0) {
                val tall = (plot * value / top * grow).coerceAtLeast(2.dp.toPx())
                val bar = Path().apply {
                    addRoundRect(RoundRect(Rect(Offset(left, base - tall), Size(width, tall)), radius, radius))
                }
                drawPath(bar, if (i == selected) p.barOn else p.bar)
            }
            if (labels[i].isNotEmpty()) {
                val text = measurer.measure(labels[i], small)
                val x = (slot * i + (slot - text.size.width) / 2).coerceIn(0f, size.width - text.size.width)
                drawText(text, topLeft = Offset(x, base + 6.dp.toPx()))
            }
        }
        marks.forEachIndexed { i, mark ->
            if (mark == null) return@forEachIndexed
            val y = base - plot * mark / top * grow
            val reach = (width / 2 + 5.dp.toPx()).coerceAtMost(slot / 2)
            val middle = slot * (i + 0.5f)
            drawLine(p.card, Offset(middle - reach, y), Offset(middle + reach, y), 7.dp.toPx(), StrokeCap.Round)
            drawLine(p.ink, Offset(middle - reach, y), Offset(middle + reach, y), 3.dp.toPx(), StrokeCap.Round)
        }
        if (goalMs != null) {
            val y = base - plot * goalMs / top
            drawLine(
                p.muted, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
            )
        }
    }
}

/** One row of a ranking: name and value above a bar. */
@Composable
fun RankRow(
    name: String, value: String, share: Float, order: Int, modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null,
) {
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        icon?.invoke()
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                Text(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelLarge)
                Text(value, style = MaterialTheme.typography.labelLarge)
            }
            Meter(share, order)
        }
    }
}

@Composable
fun Meter(share: Float, order: Int = 0, full: Boolean = false) {
    val p = LocalPalette.current
    val width by growTo(share.coerceIn(0f, 1f), 700, 60 * order.coerceAtMost(8))
    val shape = RoundedCornerShape(4.dp)
    Box(Modifier.fillMaxWidth().height(8.dp).background(p.tint, shape)) {
        if (width > 0f) {
            Box(Modifier.fillMaxWidth(width).height(8.dp).background(if (full) p.barOn else p.bar, shape))
        }
    }
}
