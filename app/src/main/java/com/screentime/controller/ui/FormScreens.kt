package com.screentime.controller.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.screentime.controller.data.Prefs

@Composable
fun BackButton(onBack: () -> Unit) {
    Surface(Modifier.press(onClick = onBack), CircleShape, LocalPalette.current.card, LocalPalette.current.ink) {
        Icon(Icons.Back, "Back", Modifier.padding(12.dp))
    }
}

@Composable
fun Field(value: String, label: String, lines: Int = 1, fill: Color = LocalPalette.current.tint, onChange: (String) -> Unit) {
    val p = LocalPalette.current
    TextField(
        value, onChange, Modifier.fillMaxWidth(), label = { Text(label) },
        singleLine = lines == 1, minLines = lines, shape = ChipShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = fill, unfocusedContainerColor = fill,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            focusedLabelColor = p.muted, unfocusedLabelColor = p.muted, cursorColor = p.ink,
        ),
    )
}

@Composable
fun SettingsScreen(prefs: Prefs, canAddWidget: Boolean, onWidget: () -> Unit, onSetup: () -> Unit) {
    var goal by rememberSaveable { mutableIntStateOf(prefs.goalMinutes) }
    var message by rememberSaveable { mutableStateOf(prefs.message) }
    var times by rememberSaveable { mutableStateOf(prefs.times) }
    var reasons by rememberSaveable { mutableStateOf(prefs.reasons) }
    var ideas by rememberSaveable { mutableStateOf(prefs.ideas) }
    fun <T> List<T>.toggled(item: T) = if (item in this) minus(item) else plus(item)

    Backdrop {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = NavSpace),
            Arrangement.spacedBy(12.dp),
        ) {
            PageTitle("Settings")
            Panel {
                Text("Daily phone goal", style = MaterialTheme.typography.titleLarge)
                Muted("Fills the wave on the Today screen. It doesn't block anything.")
                DurationWheel(goal, 12, 5) {
                    goal = it
                    if (it > 0) prefs.goalMinutes = it
                }
            }
            Panel {
                Text("Home screen widget", style = MaterialTheme.typography.titleLarge)
                Muted("Shows today's screen time and what's left, with the same rising wave.")
                if (canAddWidget) PrimaryButton("Add widget", onClick = onWidget)
                Muted((if (canAddWidget) "If nothing happens, press" else "Press") + " and hold your home screen and choose Widgets.")
            }
            Panel {
                Text("Something else to do", style = MaterialTheme.typography.titleLarge)
                Muted("The block screen suggests three of these. Turn off any that aren't for you.")
                Choices(Prefs.ALL_IDEAS, { it in ideas }, { it }, many = true) { ideas = ideas.toggled(it); prefs.ideas = ideas }
            }
            Panel {
                Text("Block message", style = MaterialTheme.typography.titleLarge)
                Muted("Shown when a limit has no message of its own. Leave it empty for a new quote each time.")
                Field(message, "Message to yourself", 3) { message = it; prefs.message = it }
            }
            Panel {
                Text("Time choices", style = MaterialTheme.typography.titleLarge)
                Muted("What you can pick when opening an app.")
                Choices(Prefs.ALL_TIMES, { it in times }, { "$it min" }, many = true) {
                    val next = times.toggled(it)
                    if (next.isNotEmpty()) { times = next; prefs.times = next }
                }
            }
            Panel {
                Text("Reasons", style = MaterialTheme.typography.titleLarge)
                Muted("The same list for every app. Turn off any you don't need.")
                Choices(Prefs.ALL_REASONS, { it in reasons }, { it }, many = true) {
                    val next = reasons.toggled(it)
                    if (next.isNotEmpty()) { reasons = next; prefs.reasons = next }
                }
            }
            Panel {
                Text("Phone permissions", style = MaterialTheme.typography.titleLarge)
                PrimaryButton("Open setup", onClick = onSetup)
            }
        }
    }
}

class SetupState(val guard: Boolean, val usage: Boolean, val battery: Boolean, val quiet: Boolean)

@Composable
fun SetupScreen(
    state: SetupState,
    onGuard: () -> Unit,
    onAppInfo: () -> Unit,
    onUsage: () -> Unit,
    onBattery: () -> Unit,
    onAutostart: () -> Unit,
    onQuiet: () -> Unit,
    onDone: () -> Unit,
) {
    val done = listOf(state.guard, state.usage, state.battery).count { it }
    Backdrop(0.15f + 0.2f * done) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 20.dp),
                Arrangement.spacedBy(12.dp),
            ) {
                Text("Let's take\nyour time back", style = MaterialTheme.typography.displayMedium)
                Text("Four settings to turn on. Nothing leaves your phone.", style = MaterialTheme.typography.bodyLarge)
                Step("Accessibility", "Sees which app is open so it can ask first and block it. It looks inside an app only to find a website or short videos you limit. Turn on Screentime under Downloaded apps.", state.guard, onGuard)
                if (!state.guard) {
                    Panel {
                        Text("Is it greyed out?", style = MaterialTheme.typography.titleMedium)
                        Muted("Try to turn it on once. Then open App info, tap the menu at the top right and choose Allow restricted settings.")
                        QuietButton("Open app info", onClick = onAppInfo)
                    }
                }
                Step("Usage access", "Reads the screen time your phone has already recorded, including today before you installed this.", state.usage, onUsage)
                Step("Battery", "Stops the phone from closing Screentime in the background.", state.battery, onBattery)
                Step("Autostart", "For Xiaomi, Redmi and POCO: turn it on for Screentime so limits work after a restart. Screentime can't check this one.", null, onAutostart)
                Step("Notification access", "Optional. Lets focus hold back notifications from limited apps. Only the app's name is looked at, never the text.", state.quiet, onQuiet)
            }
            PrimaryButton("Continue", enabled = state.guard && state.usage, onClick = onDone)
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun Step(title: String, text: String, done: Boolean?, onClick: () -> Unit) {
    val p = LocalPalette.current
    Panel {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Muted(text)
            }
            if (done == true) {
                Surface(shape = CircleShape, color = p.ink, contentColor = p.paper) {
                    Icon(Icons.Check, "Done", Modifier.padding(10.dp))
                }
            } else {
                Surface(Modifier.press(onClick = onClick), ChipShape, p.tide, p.ink) {
                    Text("Open", Modifier.padding(horizontal = 18.dp, vertical = 14.dp), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
