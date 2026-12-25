package com.screentime.controller.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.screentime.controller.R
import com.screentime.controller.rules.duration
import com.screentime.controller.ui.Palette
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

private const val MOST_PIXELS = 600_000f

/** [usedMs] is null until usage access is on. */
class WidgetData(val usedMs: Long?, val goalMs: Long, val rows: List<Row>) {
    class Row(val name: String, val left: String, val share: Float)

    val total = usedMs?.let(::duration) ?: "–"
    val status = when {
        usedMs == null -> "Tap to finish setup"
        usedMs <= goalMs -> "${duration(goalMs - usedMs)} left of ${duration(goalMs)}"
        else -> "${duration(usedMs - goalMs)} over ${duration(goalMs)}"
    }
    val spoken get() = "Screen time today: $total. $status. " + rows.take(3).joinToString(". ") { "${it.name}: ${it.left}" }
}

/**
 * Draws the widget as a picture, because home screens cannot show custom fonts or a wave themselves.
 * [width] and [height] are in dp. Wide widgets also list the limits closest to running out.
 */
fun drawWidget(context: Context, width: Float, height: Float, data: WidgetData, p: Palette): Bitmap {
    // Android refuses widgets whose pictures take too much memory, so very large ones are drawn a little coarser.
    val density = context.resources.displayMetrics.density
    val dp = minOf(density, sqrt(MOST_PIXELS / (width * height)))
    val w = width * dp
    val h = height * dp
    val bitmap = Bitmap.createBitmap(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    val layer = canvas.saveLayer(null, null)
    canvas.drawColor(p.tint.toArgb())
    val share = (data.usedMs ?: 0).toFloat() / data.goalMs.coerceAtLeast(1)
    // The top is kept clear until the goal is actually reached, as on the Today screen.
    val level = if (share >= 1f) 1f else share * 0.92f
    if (level > 0f) {
        paint.color = p.tide.copy(alpha = 0.45f).toArgb()
        canvas.drawPath(wave(w, h, level, 1f, 6 * dp, 1f), paint)
        paint.color = p.tide.toArgb()
        canvas.drawPath(wave(w, h, level, 3.4f, 4 * dp, 1.5f), paint)
    }

    val pad = 16 * dp
    val wide = width >= 250 && height >= 100 && data.rows.isNotEmpty()
    val textWidth = (if (wide) w * 0.46f else w) - pad * 1.6f
    val label = text(context, 13 * dp, false, p.ink)
    val big = text(context, minOf(height * 0.34f, 64f) * dp, true, p.ink)
    while (big.measureText(data.total) > textWidth && big.textSize > 14 * dp) big.textSize *= 0.94f
    val status = fit(label, data.status, textWidth)
    var y = h - pad
    canvas.drawText(status, pad, y, label)
    y -= label.textSize * 1.35f
    canvas.drawText(data.total, pad, y, big)
    if (height >= 110) canvas.drawText(fit(label, "Screen time", textWidth), pad, pad + label.textSize, label)

    if (wide) drawRows(context, canvas, RectF(w * 0.48f, 10 * dp, w - 10 * dp, h - 10 * dp), data.rows, dp, p)

    // Rounds the corners smoothly by keeping only what is inside this shape.
    paint.color = Color.Black.toArgb()
    paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    val mask = canvas.saveLayer(null, paint)
    paint.xfermode = null
    canvas.drawRoundRect(0f, 0f, w, h, 28 * dp, 28 * dp, paint)
    canvas.restoreToCount(mask)
    canvas.restoreToCount(layer)
    return bitmap
}

private fun drawRows(context: Context, canvas: Canvas, box: RectF, rows: List<WidgetData.Row>, dp: Float, p: Palette) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.card.toArgb() }
    canvas.drawRoundRect(box, 20 * dp, 20 * dp, paint)
    val name = text(context, 13 * dp, false, p.ink)
    val left = text(context, 12 * dp, false, p.muted)
    val rowHeight = 46 * dp
    val shown = rows.take((box.height() / rowHeight).toInt().coerceIn(1, 4))
    val start = box.left + 14 * dp
    val end = box.right - 14 * dp
    var top = box.top + (box.height() - shown.size * rowHeight) / 2 + 1.5f * dp
    for (row in shown) {
        canvas.drawText(fit(name, row.name, end - start), start, top + 14 * dp, name)
        canvas.drawText(fit(left, row.left, end - start), start, top + 29 * dp, left)
        val bar = RectF(start, top + 34 * dp, end, top + 39 * dp)
        paint.color = p.tint.toArgb()
        canvas.drawRoundRect(bar, 3 * dp, 3 * dp, paint)
        paint.color = (if (row.share >= 1f) p.barOn else p.bar).toArgb()
        bar.right = start + (end - start) * row.share
        if (row.share > 0f) canvas.drawRoundRect(bar, 3 * dp, 3 * dp, paint)
        top += rowHeight
    }
}

private fun fit(paint: TextPaint, text: String, width: Float) =
    TextUtils.ellipsize(text, paint, width, TextUtils.TruncateAt.END).toString()

private fun text(context: Context, size: Float, display: Boolean, color: Color) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = if (display) context.resources.getFont(R.font.bricolage) else context.resources.getFont(R.font.figtree)
    if (typeface == null) typeface = Typeface.DEFAULT_BOLD
    textSize = size
    fontVariationSettings = if (display) "'wght' 800, 'opsz' 48" else "'wght' 600"
    letterSpacing = if (display) -0.03f else 0f
    this.color = color.toArgb()
}

private fun wave(w: Float, h: Float, level: Float, phase: Float, height: Float, waves: Float) = Path().apply {
    val top = h * (1 - level) - if (level >= 1f) height * 2 else 0f
    moveTo(0f, h)
    var x = 0f
    while (x <= w + 4) {
        lineTo(x, top + sin(x / w * 2 * PI.toFloat() * waves + phase) * height)
        x += 4
    }
    lineTo(w + 4, h)
    close()
}
