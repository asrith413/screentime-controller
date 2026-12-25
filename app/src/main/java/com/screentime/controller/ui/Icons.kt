package com.screentime.controller.ui

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.screentime.controller.data.Rule
import com.screentime.controller.rules.isApp
import com.screentime.controller.rules.part
import com.screentime.controller.rules.site
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

object Icons {
    val Today = icon("M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18M12 7.5v4.8l3 2")
    val Insights = icon("M5 20v-8M12 20V4M19 20v-5")
    val Focus = icon("M20 14.5A8.5 8.5 0 0 1 9.5 4a8.5 8.5 0 1 0 10.5 10.5")
    val Settings = icon("M4 8h9M18 8h2M4 16h2M11 16h9M15.5 5.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 0 0 0-5M8.5 13.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 0 0 0-5")
    val Back = icon("M15 5l-7 7l7 7")
    val Plus = icon("M12 5v14M5 12h14")
    val Check = icon("M5 12.5l4.5 4.5L19 7.5")
    val Next = icon("M9 5l7 7l-7 7")
    val App = icon("M8 4h8a4 4 0 0 1 4 4v8a4 4 0 0 1-4 4H8a4 4 0 0 1-4-4V8a4 4 0 0 1 4-4")
    val Group = icon("M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z")
    val Web = icon("M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18M3.5 12h17M12 3c-5 5-5 13 0 18M12 3c5 5 5 13 0 18")
    val Play = icon("M7 4h10a3 3 0 0 1 3 3v10a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3V7a3 3 0 0 1 3-3M10 9v6l5-3z")

    private fun icon(path: String): ImageVector = ImageVector.Builder(
        defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).addPath(
        addPathNodes(path), stroke = SolidColor(Color.Black), strokeLineWidth = 2.4f,
        strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    ).build()
}

private val iconCache = ConcurrentHashMap<String, ImageBitmap>()

@Composable
fun AppIcon(pkg: String, label: String, size: Dp = 44.dp) {
    val pm = LocalContext.current.packageManager
    var image by remember(pkg) { mutableStateOf(iconCache[pkg]) }
    LaunchedEffect(pkg) {
        if (image != null) return@LaunchedEffect
        image = withContext(Dispatchers.IO) {
            runCatching<Drawable> { pm.getApplicationIcon(pkg) }.getOrNull()
                ?.toBitmap(144, 144)?.asImageBitmap()?.also { iconCache[pkg] = it }
        }
    }
    val shape = RoundedCornerShape(size * 0.3f)
    val shown = image
    if (shown != null) {
        Image(shown, null, Modifier.size(size).clip(shape))
    } else {
        Box(Modifier.size(size).background(LocalPalette.current.tint, shape), Alignment.Center) {
            Text(
                label.take(1).uppercase(),
                style = if (size < 30.dp) MaterialTheme.typography.labelSmall else MaterialTheme.typography.titleLarge,
            )
        }
    }
}

@Composable
fun GlyphIcon(icon: ImageVector, size: Dp = 44.dp) {
    Box(Modifier.size(size).background(LocalPalette.current.tint, RoundedCornerShape(size * 0.3f)), Alignment.Center) {
        Icon(icon, null, Modifier.size(size * 0.55f))
    }
}

/** An icon for anything a limit can cover. */
@Composable
fun TargetIcon(target: String, label: String, size: Dp = 44.dp) {
    val part = target.part
    when {
        target.site != null -> GlyphIcon(Icons.Web, size)
        part != null -> AppIcon(part.apps.first(), part.appName, size)
        else -> AppIcon(target, label, size)
    }
}

/** A group shows up to four of its apps. */
@Composable
fun GroupIcon(apps: List<String>, label: (String) -> String, size: Dp = 44.dp) {
    Box(Modifier.size(size).background(LocalPalette.current.tint, RoundedCornerShape(size * 0.3f)), Alignment.Center) {
        Column(verticalArrangement = Arrangement.spacedBy(size * 0.06f)) {
            apps.take(4).chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(size * 0.06f)) {
                    row.forEach { AppIcon(it, label(it), size * 0.37f) }
                }
            }
        }
    }
}

/** An icon for a whole limit. [id] and [name] are those of its rule. */
@Composable
fun LimitIcon(id: String, name: String, targets: Set<String>, label: (String) -> String, size: Dp = 44.dp) =
    if (id.startsWith(Rule.GROUP)) GroupIcon(targets.filter { it.isApp }, label, size) else TargetIcon(id, name, size)
