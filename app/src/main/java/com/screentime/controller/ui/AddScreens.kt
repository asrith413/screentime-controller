package com.screentime.controller.ui

import android.content.pm.ApplicationInfo
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.screentime.controller.data.Rule
import com.screentime.controller.rules.Limits
import com.screentime.controller.rules.Part
import com.screentime.controller.rules.Spec
import com.screentime.controller.rules.Usage
import com.screentime.controller.rules.WEBS
import com.screentime.controller.rules.Week
import com.screentime.controller.rules.addressOf
import com.screentime.controller.rules.blockReasonForNewOpen
import com.screentime.controller.rules.duration
import com.screentime.controller.rules.isApp
import com.screentime.controller.rules.webTarget
import java.io.Serializable
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/** A limit while it is being set up or changed. */
data class Draft(
    val id: String,
    val label: String,
    val spec: Spec = Spec(week = Week(Limits(minutes = 60))),
    val message: String = "",
    val isNew: Boolean = true,
) : Serializable {
    val isGroup get() = id.startsWith(Rule.GROUP)
    val apps get() = spec.targets.filter { it.isApp }
    fun covering(targets: Collection<String>) = copy(spec = spec.copy(targets = targets.toCollection(LinkedHashSet())))
}

class PickItem(val app: InstalledApp, val usage: Usage)

@Composable
private fun Head(title: String, onBack: () -> Unit) {
    Column(Modifier.padding(top = 12.dp, bottom = 8.dp), Arrangement.spacedBy(16.dp)) {
        BackButton(onBack)
        Text(title, style = MaterialTheme.typography.displaySmall)
    }
}

@Composable
fun AddScreen(onBack: () -> Unit, go: (String) -> Unit) {
    Backdrop(0.55f) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            Arrangement.spacedBy(12.dp),
        ) {
            Head("What do you\nwant to limit?", onBack)
            Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
                Tile(0, Icons.App, "An app", "Limit time, opens or both") { go("apps") }
                Tile(1, Icons.Group, "A group", "Several apps share one limit") { go("group") }
            }
            Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
                Tile(2, Icons.Web, "A website", "Works in your browser") { go("sites") }
                Tile(3, Icons.Play, "Short videos", "Block Reels or Shorts and keep the app") { go("videos") }
            }
        }
    }
}

@Composable
private fun RowScope.Tile(
    order: Int, icon: ImageVector, title: String, text: String, onClick: () -> Unit,
) {
    val p = LocalPalette.current
    Surface(Modifier.weight(1f).fillMaxHeight().appear(order).press(onClick = onClick), CardShape, p.card, p.ink) {
        Column(Modifier.heightIn(min = 196.dp).padding(20.dp)) {
            GlyphIcon(icon, 56.dp)
            Spacer(Modifier.weight(1f).heightIn(min = 20.dp))
            Text(title, style = MaterialTheme.typography.titleLarge)
            Muted(text)
        }
    }
}

@Composable
private fun ItemRow(onClick: () -> Unit, content: @Composable () -> Unit) = Surface(
    Modifier.fillMaxWidth().press(onClick = onClick), CardShape, LocalPalette.current.card, LocalPalette.current.ink,
) { Box(Modifier.padding(14.dp)) { content() } }

@Composable
fun PickScreen(apps: List<PickItem>?, onBack: () -> Unit, onPick: (InstalledApp) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    val shown = apps.orEmpty().filter { it.app.label.contains(search.trim(), true) }
    val most = shown.maxOfOrNull { it.usage.usedMs }?.coerceAtLeast(1) ?: 1
    Backdrop {
        LazyColumn(
            Modifier.fillMaxSize().safeDrawingPadding(), contentPadding = PaddingValues(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { Head("Choose an app", onBack) }
            item { Field(search, "Search apps", fill = LocalPalette.current.card) { search = it } }
            if (apps == null) item { Muted("Loading apps") }
            itemsIndexed(shown, key = { _, it -> it.app.pkg }) { i, (app, usage) ->
                ItemRow({ onPick(app) }) {
                    if (usage.usedMs > 0) {
                        RankRow(app.label, duration(usage.usedMs) + " today", usage.usedMs.toFloat() / most, i) { AppIcon(app.pkg, app.label) }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(app.pkg, app.label)
                            Text(app.label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

private operator fun PickItem.component1() = app
private operator fun PickItem.component2() = usage

/** A ready-made group. It suggests apps that say they are of its kind, and well-known ones that often say nothing. */
class GroupKind(val name: String, private val category: Int?, known: String = "") {
    private val known = known.split(" ").toSet()

    fun suggest(apps: List<InstalledApp>): List<String> = apps.filter { app ->
        app.pkg in known || (app.category == category && !app.system && KINDS.none { app.pkg in it.known })
    }.map { it.pkg }
}

val KINDS: List<GroupKind> = listOf(
    GroupKind(
        "Social", ApplicationInfo.CATEGORY_SOCIAL,
        "com.instagram.android com.instagram.lite com.facebook.katana com.facebook.lite com.twitter.android " +
            "com.reddit.frontpage com.snapchat.android com.instagram.barcelona com.zhiliaoapp.musically " +
            "com.ss.android.ugc.trill com.pinterest com.linkedin.android com.tumblr com.quora.android " +
            "com.ninegag.android.app in.mohalla.sharechat in.mohalla.video",
    ),
    GroupKind(
        "Video", ApplicationInfo.CATEGORY_VIDEO,
        "com.google.android.youtube com.netflix.mediaclient com.amazon.avod.thirdpartyclient in.startv.hotstar " +
            "tv.twitch.android.app com.sonyliv com.graymatrix.did",
    ),
    GroupKind("Games", ApplicationInfo.CATEGORY_GAME),
    GroupKind(
        "Messaging", null,
        "com.whatsapp com.whatsapp.w4b org.telegram.messenger com.discord com.facebook.orca org.thoughtcrime.securesms",
    ),
    GroupKind(
        "Shopping", null,
        "com.amazon.mShop.android.shopping in.amazon.mShop.android.shopping com.flipkart.android com.myntra.android " +
            "com.meesho.supply com.ril.ajio",
    ),
    GroupKind("News", ApplicationInfo.CATEGORY_NEWS, "com.google.android.apps.magazines com.nis.app"),
    GroupKind("Music", ApplicationInfo.CATEGORY_AUDIO, "com.spotify.music com.google.android.apps.youtube.music"),
    GroupKind("Time wasters", null),
)
private const val OWN_NAME = "Own name"

@Composable
fun GroupScreen(draft: Draft, apps: List<PickItem>?, onBack: () -> Unit, onDone: (name: String, apps: List<String>) -> Unit) {
    var name by rememberSaveable { mutableStateOf(draft.label) }
    var ownName by rememberSaveable { mutableStateOf(draft.label.isNotEmpty() && KINDS.none { it.name == draft.label }) }
    var chosen by rememberSaveable { mutableStateOf(draft.apps) }
    // Suggestions stop once apps have been picked by hand.
    var byHand by rememberSaveable { mutableStateOf(draft.apps.isNotEmpty()) }
    var first by rememberSaveable { mutableStateOf(draft.apps) }
    val shown = remember(apps, first) { apps.orEmpty().sortedByDescending { it.app.pkg in first } }
    // Without this an app that was uninstalled would stay in the group unseen.
    val valid = if (apps == null) chosen else chosen.filter { pkg -> apps.any { it.app.pkg == pkg } }

    Backdrop {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Head("Several apps,\none limit", onBack) }
                item {
                    Panel {
                        Text("What kind of group?", style = MaterialTheme.typography.titleLarge)
                        Choices(KINDS.map { it.name } + OWN_NAME, { if (ownName) it == OWN_NAME else it == name }, { it }) { tapped ->
                            ownName = tapped == OWN_NAME
                            name = if (ownName) "" else tapped
                            val kind = KINDS.firstOrNull { it.name == tapped }
                            if (kind != null && !byHand && apps != null) {
                                chosen = kind.suggest(apps.map { it.app })
                                first = chosen
                            }
                        }
                        if (ownName) Field(name, "Group name") { name = it.take(20) }
                    }
                }
                item { Text("Apps in this group", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleLarge) }
                if (apps == null) item { Muted("Loading apps") }
                items(shown, key = { it.app.pkg }) { (app, usage) ->
                    val on = app.pkg in chosen
                    ItemRow({ byHand = true; chosen = if (on) chosen - app.pkg else chosen + app.pkg }) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(app.pkg, app.label)
                            Column(Modifier.weight(1f)) {
                                Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                                if (usage.usedMs > 0) Muted(duration(usage.usedMs) + " today")
                            }
                            CheckMark(on)
                        }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
            PrimaryButton(
                when {
                    valid.size < 2 -> "Pick at least 2 apps"
                    name.isBlank() -> "Pick a name"
                    else -> "Continue with ${valid.size} apps"
                },
                enabled = valid.size >= 2 && name.isNotBlank(),
            ) { onDone(name.trim(), valid) }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun CheckMark(on: Boolean) {
    val p = LocalPalette.current
    val fill by animateColorAsState(if (on) p.ink else p.tint, label = "check")
    Box(
        Modifier.size(32.dp).background(fill, CircleShape).semantics { contentDescription = if (on) "Selected" else "Not selected" },
        Alignment.Center,
    ) { if (on) Icon(Icons.Check, null, Modifier.size(20.dp), p.paper) }
}

/** [coveredBy] names the limit that already covers a website, if there is one. */
@Composable
fun SitesScreen(coveredBy: (String) -> String?, onBack: () -> Unit, onPick: (String) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    val text = search.trim()
    val shown = WEBS.filter { web -> web.name.contains(text, true) || web.hosts.any { it.contains(text, true) } }
    val typed = addressOf(text)?.takeWhile { it !in "/?#:" }?.removePrefix("m.")
        ?.takeIf { host -> WEBS.none { host in it.hosts } }
    Backdrop {
        LazyColumn(
            Modifier.fillMaxSize().safeDrawingPadding(), contentPadding = PaddingValues(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { Head("Choose a website", onBack) }
            item { Field(search, "Search, or type any address", fill = LocalPalette.current.card) { search = it } }
            if (typed != null) item { SiteRow(typed, typed, null, coveredBy(typed)) { onPick(typed) } }
            else if (shown.isEmpty()) item { Muted("Type the full address, such as example.com.", Modifier.padding(8.dp)) }
            items(shown, key = { it.name }) { web ->
                SiteRow(web.name, web.hosts.first(), web.apps.first(), coveredBy(web.hosts.first())) { onPick(web.hosts.first()) }
            }
        }
    }
}

@Composable
private fun SiteRow(name: String, host: String, app: String?, coveredBy: String?, onClick: () -> Unit) = ItemRow(onClick) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        if (app != null) AppIcon(app, name) else GlyphIcon(Icons.Web)
        Column(Modifier.weight(1f)) {
            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
            Muted(if (coveredBy != null) "Limited with $coveredBy" else host)
        }
        Icon(Icons.Next, null, tint = LocalPalette.current.muted)
    }
}

/** [endsTonight] is true when it was turned off today, which only takes effect tomorrow. */
class PartItem(val part: Part, val blocked: Boolean, val endsTonight: Boolean)

@Composable
fun VideosScreen(items: List<PartItem>, onBack: () -> Unit, onChange: (Part, Boolean) -> Unit) {
    Backdrop(0.45f) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            Arrangement.spacedBy(12.dp),
        ) {
            Head("Block short\nvideos", onBack)
            Text("Everything else in the app keeps working.", style = MaterialTheme.typography.titleMedium)
            items.forEachIndexed { i, item ->
                Panel(Modifier.appear(i)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(item.part.apps.first(), item.part.appName, 52.dp)
                        Column(Modifier.weight(1f)) {
                            Text(item.part.name, style = MaterialTheme.typography.titleLarge)
                            Muted(
                                when {
                                    item.endsTonight -> "Allowed again from tomorrow"
                                    item.blocked -> "Blocked in the app and browser"
                                    else -> "in ${item.part.appName}"
                                },
                            )
                        }
                        GuardSwitch(item.blocked && !item.endsTonight) { onChange(item.part, it) }
                    }
                }
            }
            Muted("Screentime recognises these by how the app is built. After an app update they may get through until Screentime is updated too.")
            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * [websites] are the ones that offer the same as the chosen apps. [weekday] is today, from 1 for Monday.
 * Every change goes to [onChange], so nothing is lost when the apps of a group are changed halfway.
 */
@Composable
fun EditScreen(
    draft: Draft,
    usedToday: Usage?,
    websites: List<String>,
    weekday: Int,
    label: (String) -> String,
    onChange: (Draft) -> Unit,
    onApps: () -> Unit,
    onBack: () -> Unit,
    onRemove: () -> Unit,
    onSave: () -> Unit,
) {
    val week = draft.spec.week
    val split = week.otherDays.isNotEmpty()
    var onOther by rememberSaveable { mutableStateOf(weekday in week.otherDays) }
    val other = split && onOther
    val limits = if (other) week.other else week.most
    var writing by rememberSaveable { mutableStateOf(draft.message.isNotBlank()) }
    fun setWeek(next: Week) = onChange(draft.copy(spec = draft.spec.copy(week = next)))
    fun setLimits(next: Limits) = setWeek(if (other) week.copy(other = next) else week.copy(most = next))

    Backdrop {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                Arrangement.spacedBy(12.dp),
            ) {
                BackButton(onBack)
                Row(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    LimitIcon(draft.id, draft.label, draft.spec.targets, label, 64.dp)
                    Column {
                        Text(draft.label, style = MaterialTheme.typography.headlineLarge)
                        if (usedToday != null) {
                            Text(
                                "${duration(usedToday.usedMs)} · ${count(usedToday.opens, "open")} today",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                }
                if (draft.isGroup) GroupApps(draft.apps, label, onApps)
                TogglePanel("Different on some days", split, { on ->
                    onOther = on
                    setWeek(if (on) week.copy(other = week.most, otherDays = setOf(6, 7)) else Week(week.most))
                }) {
                    Muted("Pick the days that get their own limit.")
                    DayCircles(week.otherDays) { next -> setWeek(week.copy(otherDays = next)) }
                }
                if (split) {
                    Segments(
                        listOf(daysText((1..7).toSet() - week.otherDays), daysText(week.otherDays)), if (other) 1 else 0,
                    ) { onOther = it == 1 }
                }
                key(other) {
                    TogglePanel("Daily time", limits.minutes != null, { setLimits(limits.copy(minutes = if (it) 60 else null)) }) {
                        DurationWheel(limits.minutes ?: 60, 12) { setLimits(limits.copy(minutes = it)) }
                        if (limits.minutes == 0) Text("Blocked all day", style = MaterialTheme.typography.titleMedium)
                    }
                    TogglePanel("Daily opens", limits.opens != null, { setLimits(limits.copy(opens = if (it) 10 else null)) }) {
                        CountWheel(limits.opens ?: 10, 1..100, "Opens per day", { count(it, "open") }) {
                            setLimits(limits.copy(opens = it))
                        }
                    }
                }
                if (split && limits.isEmpty && !week.isEmpty) Muted("No limit on these days.")
                if (websites.isNotEmpty()) {
                    val targets = websites.map(::webTarget)
                    TogglePanel(if (websites.size == 1) "Website too" else "Websites too", draft.spec.targets.containsAll(targets), { on ->
                        onChange(draft.covering(if (on) draft.spec.targets + targets else draft.spec.targets - targets.toSet()))
                    }) {
                        Muted("Counts " + listText(websites) + " in your browser towards the same limit.")
                    }
                }
                TogglePanel("Your own block message", writing, { writing = it; if (!it) onChange(draft.copy(message = "")) }) {
                    Field(draft.message, "Message to yourself", 3) { onChange(draft.copy(message = it)) }
                }
                if (limits.minutes != null && limits.opens != null && limits.minutes != 0) {
                    Muted("Whichever runs out first blocks ${draft.label} until midnight.")
                }
                if (!draft.isNew) {
                    Muted("Stricter limits start now. Looser ones start tomorrow.")
                    QuietButton("Remove limit from tomorrow", onClick = onRemove)
                }
            }
            val today = week.onWeekday(weekday)
            if (usedToday != null && today.minutes != 0 && blockReasonForNewOpen(today, usedToday) != null) {
                Text(
                    "You've already passed this today, so ${draft.label} will be blocked until midnight.",
                    Modifier.padding(vertical = 10.dp), style = MaterialTheme.typography.titleMedium,
                )
            }
            PrimaryButton("Save limit", enabled = !week.isEmpty, onClick = onSave)
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupApps(apps: List<String>, label: (String) -> String, onChange: () -> Unit) = Panel {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text("${count(apps.size, "app")}, one limit", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        QuietButton("Change", onClick = onChange)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        apps.take(12).forEach { AppIcon(it, label(it), 40.dp) }
    }
}

@Composable
private fun DayCircles(chosen: Set<Int>, onChange: (Set<Int>) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        for (day in DayOfWeek.entries) {
            val on = day.value in chosen
            val fill by animateColorAsState(if (on) p.ink else p.tint, label = "day")
            Box(
                Modifier.size(42.dp).clip(CircleShape).background(fill).toggleable(on, role = Role.Checkbox) {
                    // At least one day on each side, or there would be nothing left to tell apart.
                    val next = if (on) chosen - day.value else chosen + day.value
                    if (next.size in 1..6) onChange(next)
                }.semantics { contentDescription = day.getDisplayName(TextStyle.FULL, Locale.ENGLISH) },
                Alignment.Center,
            ) {
                Text(
                    day.getDisplayName(TextStyle.NARROW, Locale.ENGLISH), color = if (on) p.paper else p.ink,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun TogglePanel(title: String, on: Boolean, onToggle: (Boolean) -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Panel {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            GuardSwitch(on, onChange = onToggle)
        }
        AnimatedVisibility(on) { Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content) }
    }
}
