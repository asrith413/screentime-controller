package com.screentime.controller

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.screentime.controller.data.LimitState
import com.screentime.controller.data.Rule
import com.screentime.controller.data.limitStates
import com.screentime.controller.data.limitedTargets
import com.screentime.controller.data.saveLimit
import com.screentime.controller.data.saveTotals
import com.screentime.controller.data.today
import com.screentime.controller.data.usedToday
import com.screentime.controller.rules.DayUsage
import com.screentime.controller.rules.Limits
import com.screentime.controller.rules.MINUTE_MS
import com.screentime.controller.rules.PARTS
import com.screentime.controller.rules.Spec
import com.screentime.controller.rules.Streak
import com.screentime.controller.rules.Usage
import com.screentime.controller.rules.WEBS
import com.screentime.controller.rules.Week
import com.screentime.controller.rules.partTarget
import com.screentime.controller.rules.sitesOf
import com.screentime.controller.rules.webTarget
import com.screentime.controller.rules.weekSummary
import com.screentime.controller.rules.weekdayOf
import com.screentime.controller.ui.AddScreen
import com.screentime.controller.ui.Draft
import com.screentime.controller.ui.EditScreen
import com.screentime.controller.ui.FocusScreen
import com.screentime.controller.ui.GroupScreen
import com.screentime.controller.ui.GuardTheme
import com.screentime.controller.ui.InsightsScreen
import com.screentime.controller.ui.NavBar
import com.screentime.controller.ui.PartItem
import com.screentime.controller.ui.PickItem
import com.screentime.controller.ui.PickScreen
import com.screentime.controller.ui.SettingsScreen
import com.screentime.controller.ui.SetupScreen
import com.screentime.controller.ui.SetupState
import com.screentime.controller.ui.SitesScreen
import com.screentime.controller.ui.SleepState
import com.screentime.controller.ui.Tabs
import com.screentime.controller.ui.TodayScreen
import com.screentime.controller.ui.VideosScreen
import com.screentime.controller.ui.WeekScreen
import com.screentime.controller.ui.appLabel
import com.screentime.controller.ui.coverText
import com.screentime.controller.ui.installedApps
import com.screentime.controller.ui.isBatteryUnrestricted
import com.screentime.controller.ui.isBrowser
import com.screentime.controller.ui.isGuardEnabled
import com.screentime.controller.ui.isInstalled
import com.screentime.controller.ui.isQuietAllowed
import com.screentime.controller.ui.openAccessibility
import com.screentime.controller.ui.openAppInfo
import com.screentime.controller.ui.openAutostart
import com.screentime.controller.ui.openBattery
import com.screentime.controller.ui.openNotificationAccess
import com.screentime.controller.ui.openUsageAccess
import com.screentime.controller.widget.TideWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { GuardTheme { Root() } }
    }
}

@Composable
private fun Root() {
    val context = LocalContext.current
    val app = context.app
    val prefs = app.prefs
    val scope = rememberCoroutineScope()

    /** The open screens, with the visible one last. Back closes the last one. */
    var stack by rememberSaveable {
        mutableStateOf(listOf(if (isGuardEnabled(context) && app.phone.isGranted()) "today" else "setup"))
    }
    /** The limit being set up or changed on the "group" and "edit" screens. */
    var draft by rememberSaveable { mutableStateOf<Draft?>(null) }
    var setup by remember { mutableStateOf(SetupState(false, false, false, false)) }
    var refresh by remember { mutableIntStateOf(0) }
    var day by remember { mutableStateOf(today()) }
    var days by remember { mutableStateOf<List<DayUsage>?>(null) }
    var weekSeen by remember { mutableStateOf(prefs.weekSeen) }

    val go = { screen: String -> stack = stack + screen }
    val home = { stack = listOf("today") }
    val back = { if (stack.size > 1) stack = stack.dropLast(1) else home() }

    LifecycleResumeEffect(Unit) {
        val job = scope.launch {
            while (true) {
                setup = SetupState(
                    isGuardEnabled(context), app.phone.isGranted(), isBatteryUnrestricted(context), isQuietAllowed(context),
                )
                day = today()
                refresh++
                delay(20_000)
            }
        }
        onPauseOrDispose { job.cancel() }
    }
    LaunchedEffect(refresh) {
        if (!app.phone.isGranted()) return@LaunchedEffect
        val recorded = app.phone.days(8)
        days = recorded.takeLast(7)
        app.saveTotals(recorded)
    }

    val rules by remember { app.dao.rules() }.collectAsStateWithLifecycle(null)
    val usage by remember(day) { app.dao.usageSince(day) }.collectAsStateWithLifecycle(emptyList())
    val opens by remember(day) { app.dao.opensSince(day - 7) }.collectAsStateWithLifecycle(emptyList())
    val totals by remember { app.dao.totals() }.collectAsStateWithLifecycle(emptyList())
    val phone = days?.lastOrNull()?.takeIf { it.day == day }
    val limits = remember(rules, usage, phone, day) { rules?.let { limitStates(it, usage, phone, day) } }
    val streak = remember(totals, day) {
        Streak(totals.associate { it.day to (it.totalMs <= it.goalMinutes * MINUTE_MS) }, day)
    }
    val week = remember(totals, day) { weekSummary(totals.associate { it.day to it.hours }, day) }
    val labels = remember { HashMap<String, String>() }
    val label = { pkg: String -> labels.getOrPut(pkg) { appLabel(context, pkg) } }

    fun reasonsSince(first: Long, last: Long) = opens.filter { it.day in first..last }
        .groupingBy { it.reason }.eachCount().toList().sortedByDescending { it.second }

    fun edit(limit: LimitState) {
        val rule = limit.rule
        // A limit that ends tonight opens as it is now, so saving it keeps it.
        val spec = limit.plan.pending?.takeUnless { it.week.isEmpty } ?: limit.plan.active
        draft = Draft(rule.id, rule.label, spec, rule.message, isNew = false)
        go("edit")
    }

    /** Opens the limit with this [id] if there is one, or else starts a new one. */
    fun editOrStart(id: String, name: String, targets: List<String>) {
        limits?.firstOrNull { it.rule.id == id }?.let { return edit(it) }
        val old = rules?.firstOrNull { it.id == id }
        draft = Draft(id, name, message = old?.message.orEmpty()).covering(targets)
        go("edit")
    }

    fun editApp(pkg: String) = editOrStart(pkg, label(pkg), listOf(pkg) + sitesOf(listOf(pkg)).map(::webTarget))

    fun save(wanted: Draft, spec: Spec = wanted.spec) {
        scope.launch {
            app.saveLimit(wanted.id, wanted.label, wanted.message, spec)
            home()
        }
    }

    BackHandler(stack != listOf("today")) { back() }
    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            stack.last() to stack.size, Modifier.fillMaxSize(),
            transitionSpec = {
                val from = Tabs.indexOfFirst { it.id == initialState.first }
                val to = Tabs.indexOfFirst { it.id == targetState.first }
                val deeper = targetState.second - initialState.second
                val way = if (deeper < 0 || (deeper == 0 && to in 0 until from)) -1 else 1
                (slideInHorizontally { it / 5 * way } + fadeIn()) togetherWith
                    (slideOutHorizontally { -it / 5 * way } + fadeOut())
            },
            label = "screen",
        ) { (shown, _) ->
            when (shown) {
                "setup" -> SetupScreen(
                    setup, { openAccessibility(context) }, { openAppInfo(context) }, { openUsageAccess(context) },
                    { openBattery(context) }, { openAutostart(context) }, { openNotificationAccess(context) }, home,
                )
                "add" -> AddScreen(back) { next ->
                    if (next == "group") {
                        val last = rules.orEmpty().mapNotNull { it.id.removePrefix(Rule.GROUP).toIntOrNull() }.maxOrNull() ?: 0
                        draft = Draft(Rule.GROUP + (last + 1), "")
                    }
                    go(next)
                }
                "apps" -> PickScreen(rememberApps(phone), back) { editApp(it.pkg) }
                "group" -> draft?.let { current ->
                    GroupScreen(current, rememberApps(phone), back) { name, apps ->
                        val had = sitesOf(current.apps).isEmpty() || current.spec.targets.any { it == webTarget(sitesOf(current.apps).first()) }
                        val sites = websitesFor(apps) { isBrowser(context, it) }
                        draft = current.copy(label = name).covering(apps + if (had) sites.map(::webTarget) else emptyList())
                        if ("edit" in stack) back() else go("edit")
                    }
                }
                "sites" -> {
                    fun covering(host: String) = limits?.firstOrNull { webTarget(host) in it.plan.active.targets }
                    SitesScreen({ covering(it)?.rule?.label }, back) { host ->
                        val limit = covering(host)
                        if (limit != null) edit(limit)
                        else editOrStart(webTarget(host), host, (WEBS.firstOrNull { host in it.hosts }?.hosts ?: listOf(host)).map(::webTarget))
                    }
                }
                "videos" -> {
                    val here = remember { PARTS.filter { part -> part.apps.any { isInstalled(context, it) } }.ifEmpty { PARTS } }
                    val items = here.map { part ->
                        val limit = limits?.firstOrNull { it.rule.id == partTarget(part) }
                        PartItem(part, limit != null, limit?.plan?.pending != null)
                    }
                    VideosScreen(items, back) { part, on ->
                        val target = partTarget(part)
                        scope.launch { app.saveLimit(target, part.name, "", Spec(setOf(target), if (on) Week(Limits(minutes = 0)) else Week())) }
                    }
                }
                "edit" -> draft?.let { current ->
                    EditScreen(
                        current,
                        current.spec.targets.fold(Usage()) { sum, it -> sum + usedToday(it, usage, phone) }.takeIf { phone != null },
                        remember(current.apps) { websitesFor(current.apps) { isBrowser(context, it) } },
                        weekdayOf(day), label,
                        onChange = { draft = it }, onApps = { go("group") }, onBack = back,
                        onRemove = { save(current, current.spec.copy(week = Week())) }, onSave = { save(current) },
                    )
                }
                "week" -> {
                    LaunchedEffect(Unit) { prefs.weekSeen = day; weekSeen = day }
                    WeekScreen(week, prefs.goalMinutes, reasonsSince(day - 7, day - 1).firstOrNull(), back)
                }
                "insights" -> InsightsScreen(
                    days, prefs.goalMinutes, reasonsSince(day - 6, day), streak, week, setup.usage, label, go,
                )
                "focus" -> Focus(coverText(limitedTargets(rules.orEmpty(), day)), setup.quiet) { go("add") }
                "settings" -> SettingsScreen(
                    prefs, remember { TideWidget.canPin(context) }, { TideWidget.pin(context) }, { go("setup") },
                )
                else -> TodayScreen(
                    phone, prefs.goalMinutes, limits, day, prefs.walkAways(day), streak,
                    // Offered once a week, from Monday on.
                    week != null && weekSeen <= day - weekdayOf(day),
                    setup.guard, setup.usage, LocalTime.now().hour, label, go, ::editApp, ::edit,
                )
            }
        }
        AnimatedVisibility(
            Tabs.any { it.id == stack.last() }, Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
        ) { NavBar(stack.last()) { stack = listOf(it) } }
    }
}

/**
 * Websites that a limit on [apps] can cover too. None if one of the apps is a browser:
 * its time already counts, so a website inside it would count twice.
 */
internal fun websitesFor(apps: List<String>, isBrowser: (String) -> Boolean): List<String> =
    if (apps.any(isBrowser)) emptyList() else sitesOf(apps)

/** Null while loading. Apps used most today come first. */
@Composable
private fun rememberApps(phone: DayUsage?): List<PickItem>? {
    val context = LocalContext.current
    val apps by produceState<List<PickItem>?>(null) {
        val list = withContext(Dispatchers.IO) { installedApps(context) }
        value = list.map { PickItem(it, phone?.apps?.get(it.pkg) ?: Usage()) }.sortedByDescending { it.usage.usedMs }
    }
    return apps
}

@Composable
private fun Focus(covers: String, quietAllowed: Boolean, onAdd: () -> Unit) {
    val context = LocalContext.current
    val prefs = context.app.prefs
    var until by remember { mutableStateOf(prefs.focusUntil) }
    var quiet by remember { mutableStateOf(prefs.quietFocus) }
    var sleep by remember {
        mutableStateOf(SleepState(prefs.sleepOn, prefs.sleepStart, prefs.sleepEnd, prefs.isSleepTime()))
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(5_000)
            // Editing the hours never locks the controls mid-change; an active night does on the next visit.
            if (sleep.active && !prefs.isSleepTime()) sleep = SleepState(sleep.on, sleep.start, sleep.end, false)
        }
    }
    FocusScreen(
        until, prefs.focusMinutes, covers, quiet && quietAllowed, sleep,
        onStart = {
            prefs.focusMinutes = it
            until = System.currentTimeMillis() + it * MINUTE_MS
            prefs.focusUntil = until
        },
        onEnd = {
            until = 0
            prefs.focusUntil = 0
        },
        onQuiet = {
            quiet = it
            prefs.quietFocus = it
            if (it && !quietAllowed) openNotificationAccess(context)
        },
        onSleep = {
            sleep = it
            prefs.sleepOn = it.on
            prefs.sleepStart = it.start
            prefs.sleepEnd = it.end
        },
        onAdd = onAdd,
    )
}
