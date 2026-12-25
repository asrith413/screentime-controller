package com.screentime.controller.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

private const val TURN = (2 * PI).toFloat()

/** A slow wave filling the area from the bottom up to [level] (0 to 1). */
@Composable
fun Tide(level: () -> Float, color: Color, modifier: Modifier = Modifier) {
    val phase = if (LocalMotion.current) {
        rememberInfiniteTransition(label = "tide")
            .animateFloat(0f, TURN, infiniteRepeatable(tween(9_000, easing = LinearEasing)), label = "phase")
    } else {
        remember { mutableFloatStateOf(1f) }
    }
    val path = remember { Path() }
    Canvas(modifier.fillMaxSize()) {
        val full = level().coerceIn(0f, 1f)
        if (full <= 0f) return@Canvas
        wave(path, full, phase.value, 10.dp.toPx(), 1f, color.copy(alpha = 0.45f))
        wave(path, full, -phase.value + 2f, 7.dp.toPx(), 1.5f, color)
    }
}

private fun DrawScope.wave(path: Path, level: Float, phase: Float, height: Float, waves: Float, color: Color) {
    val top = size.height * (1 - level) - if (level >= 1f) height * 2 else 0f
    path.rewind()
    path.moveTo(0f, size.height)
    var x = 0f
    val step = 6.dp.toPx()
    while (x < size.width + step) {
        path.lineTo(x, top + sin(x / size.width * TURN * waves + phase) * height)
        x += step
    }
    path.lineTo(size.width + step, size.height)
    path.close()
    drawPath(path, color)
}

/** Page background: a quiet tide in the lower part of the screen. */
@Composable
fun Backdrop(level: Float = 0.32f, content: @Composable BoxScope.() -> Unit) {
    val rise by growTo(level, 1_400)
    Box(Modifier.fillMaxSize()) {
        Tide({ rise }, LocalPalette.current.tint)
        content()
    }
}
