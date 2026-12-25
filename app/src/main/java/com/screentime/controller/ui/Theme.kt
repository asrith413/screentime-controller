package com.screentime.controller.ui

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.screentime.controller.R

class Palette(
    val paper: Color, val card: Color, val tint: Color, val ink: Color, val muted: Color,
    /** The rising wave. Ink text stays readable on it. */
    val tide: Color,
    val bar: Color, val barOn: Color,
)

internal val Light = Palette(
    paper = Color(0xFFECE9F5), card = Color(0xFFFBFAFE), tint = Color(0xFFDAD3ED),
    ink = Color(0xFF221B3A), muted = Color(0xFF5F5877), tide = Color(0xFFFF6B4A),
    bar = Color(0xFF6A57B8), barOn = Color(0xFFF05A38),
)
internal val Dark = Palette(
    paper = Color(0xFF171226), card = Color(0xFF241D3A), tint = Color(0xFF30284C),
    ink = Color(0xFFECE9F5), muted = Color(0xFFADA5C8), tide = Color(0xFF9C3A25),
    bar = Color(0xFF9D8FD6), barOn = Color(0xFFE8603F),
)

val LocalPalette = staticCompositionLocalOf { Light }
/** False when the phone has animations turned off. */
val LocalMotion = staticCompositionLocalOf { true }

@OptIn(ExperimentalTextApi::class)
private fun bold(weight: Int) = Font(
    R.font.bricolage, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.Setting("opsz", 48f)),
)

@OptIn(ExperimentalTextApi::class)
private fun plain(weight: Int) = Font(
    R.font.figtree, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Display = FontFamily(bold(700), bold(800))
private val Body = FontFamily(plain(400), plain(600))

private fun display(size: Int, line: Int, spacing: Double = -0.02) = TextStyle(
    fontFamily = Display, fontWeight = FontWeight.ExtraBold,
    fontSize = size.sp, lineHeight = line.sp, letterSpacing = (size * spacing).sp,
)

private fun body(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Body, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

private val Type = Typography(
    displayLarge = display(76, 76, -0.035), displayMedium = display(52, 54), displaySmall = display(40, 44),
    headlineLarge = display(36, 41), headlineMedium = display(30, 35), headlineSmall = display(24, 29),
    titleLarge = display(21, 26, -0.01), titleMedium = body(17, 23, FontWeight.SemiBold),
    bodyLarge = body(16, 23), bodyMedium = body(15, 21), bodySmall = body(13, 18),
    labelLarge = body(16, 21, FontWeight.SemiBold), labelMedium = body(13, 17, FontWeight.SemiBold),
    labelSmall = body(12, 16),
)

@Composable
fun GuardTheme(
    dark: Boolean = isSystemInDarkTheme(),
    motion: Boolean? = null,
    /** Leaves out the background, for something small shown over another app. */
    seeThrough: Boolean = false,
    content: @Composable () -> Unit,
) {
    val p = if (dark) Dark else Light
    val context = LocalContext.current
    val moves = motion ?: remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = p.ink, onPrimary = p.paper, secondary = p.barOn, background = p.paper, onBackground = p.ink,
        surface = p.card, onSurface = p.ink, onSurfaceVariant = p.muted, outline = p.muted, outlineVariant = p.tint,
        surfaceContainerHighest = p.tint,
    )
    CompositionLocalProvider(LocalPalette provides p, LocalMotion provides moves) {
        MaterialTheme(colorScheme = scheme, typography = Type) {
            Surface(color = if (seeThrough) Color.Transparent else p.paper, contentColor = p.ink, content = content)
        }
    }
}

/** Moves from zero to [target] when first shown, then follows it. */
@Composable
fun growTo(target: Float, millis: Int = 900, delay: Int = 0): State<Float> {
    val motion = LocalMotion.current
    val value = remember { Animatable(if (motion) 0f else target) }
    LaunchedEffect(target) {
        if (motion) value.animateTo(target, tween(millis, delay, FastOutSlowInEasing)) else value.snapTo(target)
    }
    return value.asState()
}

val CardShape = RoundedCornerShape(28.dp)
val ChipShape = RoundedCornerShape(18.dp)

/** Clickable that shrinks slightly while pressed. */
@Composable
fun Modifier.press(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(source, null, enabled, role = Role.Button, onClick = onClick)
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPalette.current
    val fill by animateColorAsState(if (enabled) p.ink else p.card, label = "button")
    Surface(
        modifier.fillMaxWidth().press(enabled, onClick), RoundedCornerShape(24.dp), fill,
        if (enabled) p.paper else p.muted,
    ) {
        Box(Modifier.heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 12.dp), Alignment.Center) {
            Text(text, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.press(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 4.dp), Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), CardShape, LocalPalette.current.card, LocalPalette.current.ink) {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier, LocalPalette.current.muted, style = MaterialTheme.typography.bodyMedium,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choices(options: List<T>, isOn: (T) -> Boolean, label: (T) -> String, many: Boolean = false, off: Color = LocalPalette.current.tint, onTap: (T) -> Unit) {
    val p = LocalPalette.current
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            val on = isOn(option)
            val fill by animateColorAsState(if (on) p.ink else off, label = "chip")
            val text by animateColorAsState(if (on) p.paper else p.ink, label = "chipText")
            Surface(
                Modifier.clip(ChipShape)
                    .selectable(on, role = if (many) Role.Checkbox else Role.RadioButton) { onTap(option) },
                ChipShape, fill, LocalContentColor.current,
            ) {
                Text(
                    label(option), Modifier.padding(horizontal = 16.dp, vertical = 14.dp), text,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

/** Views of the same thing, side by side. */
@Composable
fun Segments(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(18.dp)
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(22.dp), p.card) {
        Row(Modifier.padding(5.dp), Arrangement.spacedBy(4.dp)) {
            options.forEachIndexed { i, option ->
                val on = i == selected
                val fill by animateColorAsState(if (on) p.ink else p.card, label = "segment")
                Box(
                    Modifier.weight(1f).clip(shape).background(fill).selectable(on, role = Role.Tab) { onSelect(i) }
                        .heightIn(min = 48.dp),
                    Alignment.Center,
                ) {
                    Text(option, color = if (on) p.paper else p.ink, maxLines = 1, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
