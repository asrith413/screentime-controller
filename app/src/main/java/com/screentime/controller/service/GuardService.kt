package com.screentime.controller.service

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.PowerManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import com.screentime.controller.app
import com.screentime.controller.data.DailyUsage
import com.screentime.controller.data.OpenRecord
import com.screentime.controller.data.Prefs
import com.screentime.controller.data.QUOTES
import com.screentime.controller.data.Rule
import com.screentime.controller.data.limitedTargets
import com.screentime.controller.data.saveTotals
import com.screentime.controller.data.startOfDay
import com.screentime.controller.data.today
import com.screentime.controller.rules.Address
import com.screentime.controller.rules.AppWindow
import com.screentime.controller.rules.BlockReason
import com.screentime.controller.rules.Box
import com.screentime.controller.rules.Budget
import com.screentime.controller.rules.Decision
import com.screentime.controller.rules.Engine
import com.screentime.controller.rules.Part
import com.screentime.controller.rules.Usage
import com.screentime.controller.rules.isApp
import com.screentime.controller.rules.isAt
import com.screentime.controller.rules.isOpen
import com.screentime.controller.rules.nextFreeDay
import com.screentime.controller.rules.part
import com.screentime.controller.rules.partTarget
import com.screentime.controller.rules.readAddress
import com.screentime.controller.rules.shareUsed
import com.screentime.controller.rules.site
import com.screentime.controller.rules.webTarget
import com.screentime.controller.ui.BlockScreen
import com.screentime.controller.ui.NoteScreen
import com.screentime.controller.ui.PromptScreen
import com.screentime.controller.ui.blockDetail
import com.screentime.controller.ui.blockTitle
import com.screentime.controller.ui.isBrowser
import com.screentime.controller.ui.targetLabel
import com.screentime.controller.widget.TideWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlin.math.abs

/**
 * Watches which app is on screen and covers limited ones when needed.
 *
 * It looks inside an app only where a limit needs it: at the address bar of a browser when a website is limited, and
 * at whether Reels, Shorts or similar fills the screen when that is blocked. What it sees is compared with the limits
 * and forgotten. Only the use of limited things is stored, never addresses or content.
 */
class GuardService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val engine = Engine()
    internal lateinit var overlay: OverlayWindow
        private set
    private lateinit var power: PowerManager
    private lateinit var keyguard: KeyguardManager

    private var rules = emptyList<Rule>()
    /** Limits in force today, and what they mean for where to look. */
    private var budgets = emptyList<Budget>()
    private var limited = emptySet<String>()
    private var sites = emptyList<String>()
    private var parts = emptyList<Part>()

    private var day = 0L
    private var ready = false
    private var connected = false

    /** Last app whose activity came to the front, used if window details are missing. */
    private var lastActivityPkg: String? = null
    /** While an app is closing its window is still listed, so window checks wait until then. */
    private var settleUntil = 0L
    private var nextSync: Job? = null
    private val dirty = HashSet<String>()
    private var seeded = emptySet<String>()
    /** What the overlay covers while it is shown. */
    private var covered: Seen? = null
    private var promptShown = false
    /** Set while the block on screen comes from focus or sleep hours. */
    private var shownHardBlock: BlockReason? = null

    private val browsers = HashMap<String, Boolean>()
    /** The page last seen in each open browser, for when its address bar scrolls away. */
    private val pages = HashMap<String, Page>()
    private val barIds = HashMap<String, String>()
    private var lookingInside = false
    private var lastBack = -STUCK_MS

    /** Replaced in tests, which have no real screen. */
    internal var openWindows: () -> List<AppWindow> = ::readWindows

    /** [area] is where the page is, so covering it leaves the browser's own bar free. */
    private class Page(val address: String, val area: Rect)

    /** Something a limit can cover, on screen now in a window of [pkg]. Without an [area] it takes the whole screen. */
    private class Seen(val pkg: String, val target: String = pkg, val area: Rect? = null, val pip: Boolean = false)

    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = pause()
    }

    public override fun onServiceConnected() {
        if (connected) return
        connected = true
        overlay = OverlayWindow(this) { leave() }
        power = getSystemService(PowerManager::class.java)
        keyguard = getSystemService(KeyguardManager::class.java)
        registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
        scope.launch {
            rules = app.dao.rules().first()
            loadDay(today())
            addMissedUsage()
            seedFromPhone()
            ready = true
            launch {
                app.dao.rules().collect {
                    rules = it
                    applyRules()
                }
            }
            saveDays()
            runClock()
        }
    }

    private suspend fun loadDay(newDay: Long) {
        val usage = app.dao.usageOn(newDay)
        engine.loadUsage(usage.associate { it.pkg to Usage(it.usedMs, it.opens) })
        day = newDay
        seeded = app.prefs.seeded(newDay)
        applyRules()
    }

    private fun applyRules() {
        budgets = rules.mapNotNull { rule ->
            val spec = rule.plan(day).active
            Budget(rule.id, rule.label, spec.week.on(day), spec.targets).takeUnless { it.limits.isEmpty }
        }
        limited = limitedTargets(rules, day)
        sites = limited.mapNotNull { it.site }
        parts = budgets.flatMap { it.targets }.mapNotNull { it.part }
    }

    private fun budgetsFor(target: String) = budgets.filter { target in it.targets }

    /** Counts what was used while this service was off. */
    private suspend fun addMissedUsage() {
        val from = app.prefs.lastSeen
        val now = System.currentTimeMillis()
        if (from < startOfDay(day) || now - from < 10_000 || !app.phone.isGranted()) return
        val missed = app.phone.between(from, now)
        seeded.filter { it in limited }.forEach { pkg ->
            missed[pkg]?.let {
                engine.add(pkg, it)
                dirty += pkg
            }
        }
        persistNow()
    }

    /** The first time an app has a limit today, takes over what the phone already recorded for it. */
    private suspend fun seedFromPhone() {
        val missing = limited.filter { it.isApp && it !in seeded }
        if (missing.isEmpty() || !app.phone.isGranted()) return
        val recorded = app.phone.between(startOfDay(day), System.currentTimeMillis())
        missing.forEach { engine.raise(it, recorded[it] ?: Usage()) }
        dirty += missing
        seeded = seeded + missing
        app.prefs.setSeeded(day, seeded)
        persistNow()
    }

    /** Streaks and the weekly summary need totals for longer than the phone keeps them. */
    private fun saveDays() {
        if (app.phone.isGranted()) scope.launch { app.saveTotals(app.phone.days(8)) }
    }

    private fun hardBlock(): BlockReason? = when {
        System.currentTimeMillis() < app.prefs.focusUntil -> BlockReason.FOCUS
        app.prefs.isSleepTime() -> BlockReason.SLEEP
        else -> null
    }

    private suspend fun runClock() {
        val home = app.phone.homeApps()
        var last = SystemClock.elapsedRealtime()
        var ticks = 0
        while (true) {
            delay(1_000)
            val now = SystemClock.elapsedRealtime()
            val elapsed = (now - last).coerceAtMost(5_000)
            last = now
            if (today() != day) {
                persistNow()
                loadDay(today())
                overlay.hide()
                saveDays()
            }
            seedFromPhone()
            if (!isUsable()) {
                pause()
                continue
            }
            val seen = look()
            count(seen.filter(::isInUse), elapsed)
            sync(seen)
            if (++ticks % 5 == 0) persistNow()
            // The widget can only be seen on the home screen.
            if (ticks % 30 == 0 && seen.any { it.target in home }) updateWidget()
        }
    }

    private fun updateWidget() {
        scope.launch(Dispatchers.Default) { TideWidget.update(app) }
    }

    /** Whether [seen] is really being used, and not waiting behind the prompt or block screen. */
    private fun isInUse(seen: Seen): Boolean {
        if (overlay.target == null) return true
        val behind = covered ?: return false
        return behind.area != null && seen.pkg != behind.pkg
    }

    private fun count(seen: List<Seen>, elapsed: Long) {
        for (target in seen.mapTo(LinkedHashSet()) { it.target }) {
            if (!engine.hasSession(target)) continue
            engine.use(target, elapsed)
            dirty += target
            if (engine.takeWarning(target, budgetsFor(target))) {
                val label = targetLabel(this, target)
                overlay.note { NoteScreen(target, label) }
            }
        }
    }

    private fun isUsable() = power.isInteractive && !keyguard.isKeyguardLocked

    private fun pause() {
        if (!ready) return
        overlay.hide()
        overlay.hideNote()
        engine.leaveAllExcept(emptySet(), SystemClock.elapsedRealtime())
        scope.launch { persistNow() }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!ready || !isUsable()) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val pkg = event.packageName?.toString() ?: return
                if (isActivity(pkg, event.className?.toString())) onAppOpened(pkg) else if (lookingInside) syncSoon()
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> syncSoon()
            else -> sync()
        }
    }

    private fun onAppOpened(pkg: String) {
        val isNew = pkg != lastActivityPkg
        lastActivityPkg = pkg
        if (overlay.target == null || covered?.pkg != pkg) {
            if (pkg !in limited || !cover(Seen(pkg), hardBlock())) overlay.hide()
        }
        if (isNew && pkg in app.phone.homeApps()) updateWidget()
        // The window list may still show the app that was open before, so it is only checked a little later.
        settleUntil = SystemClock.elapsedRealtime() + SETTLE_MS
        syncSoon(SETTLE_MS)
    }

    private fun isActivity(pkg: String, className: String?): Boolean {
        if (className == null) return false
        return try {
            @Suppress("DEPRECATION") // the newer form does the same but does not exist in tests
            packageManager.getActivityInfo(ComponentName(pkg, className), 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    private fun readWindows(): List<AppWindow> = windows.mapNotNull { window ->
        if (window.type != AccessibilityWindowInfo.TYPE_APPLICATION) return@mapNotNull null
        val root = window.root ?: return@mapNotNull null
        val pkg = root.packageName?.toString() ?: return@mapNotNull null
        AppWindow(pkg, Rect().also(window::getBoundsInScreen).toBox(), window.isInPictureInPictureMode, RealNode(root))
    }

    /** Everything on screen that a limit could cover, looking inside apps only where a limit asks for it. */
    private fun look(): List<Seen> {
        val seen = ArrayList<Seen>()
        val open = openWindows()
        var inside = false
        for (window in open) {
            seen += Seen(window.pkg, pip = window.pip)
            if (window.pip) continue
            if ((sites.isNotEmpty() || parts.isNotEmpty()) && browsers.getOrPut(window.pkg) { isBrowser(this, window.pkg) }) {
                inside = true
                val page = pageIn(window) ?: continue
                sites.filter { isAt(page.address, it) }.mapTo(seen) { Seen(window.pkg, webTarget(it), page.area) }
                parts.filter { part -> part.urls.any { isAt(page.address, it) } }.mapTo(seen) { Seen(window.pkg, partTarget(it), page.area) }
            } else {
                val here = parts.filter { window.pkg in it.apps }
                if (here.isNotEmpty()) inside = true
                here.filter { isOpen(it, window) }.mapTo(seen) { Seen(window.pkg, partTarget(it)) }
            }
        }
        if (seen.all { it.pip }) lastActivityPkg?.let { seen += Seen(it) }
        pages.keys.retainAll(open.mapTo(HashSet()) { it.pkg })
        listenInside(inside)
        return seen
    }

    private fun pageIn(window: AppWindow): Page? {
        when (val address = readAddress(window, barIds[window.pkg])) {
            is Address.Page -> {
                address.barId?.let { barIds[window.pkg] = it }
                pages[window.pkg] = Page(address.address, pageArea(window.box, address.bar))
            }
            Address.None -> pages.remove(window.pkg)
            Address.Hidden -> Unit
        }
        return pages[window.pkg]
    }

    /** The window without the strip that holds its address bar, which can be at the top or the bottom. */
    private fun pageArea(window: Box, bar: Box): Rect {
        val gap = (8 * resources.displayMetrics.density).toInt()
        val page = if (bar.top + bar.bottom < window.top + window.bottom) Rect(window.left, bar.bottom + gap, window.right, window.bottom)
        else Rect(window.left, window.top, window.right, bar.top - gap)
        // In a tiny split-screen window there would be no room left for the buttons.
        return if (page.height() * 2 >= window.height) page else Rect(window.left, window.top, window.right, window.bottom)
    }

    /** Asks for news about changes inside apps only while an app that needs it is open, to save battery. */
    private fun listenInside(on: Boolean) {
        if (on == lookingInside) return
        lookingInside = on
        serviceInfo = serviceInfo?.apply {
            val inside = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            eventTypes = if (on) eventTypes or inside else eventTypes and inside.inv()
        } ?: return
    }

    /** Many small changes in a row lead to one check. */
    private fun syncSoon(ms: Long = 250) {
        if (nextSync?.isActive == true) return
        nextSync = scope.launch {
            delay(ms)
            nextSync = null
            sync()
        }
    }

    private fun sync(looked: List<Seen>? = null) {
        val now = SystemClock.elapsedRealtime()
        if (now < settleUntil) return syncSoon(settleUntil - now)
        val seen = looked ?: look()
        engine.leaveAllExcept(seen.mapTo(HashSet()) { it.target }, now)
        val full = seen.filter { !it.pip }
        val hard = hardBlock()
        val shown = overlay.target
        val stillNeeded = shown != null && hard == shownHardBlock &&
            full.any { it.target == shown && isSameArea(it.area, covered?.area) } &&
            (shown in limited || budgetsFor(shown).isNotEmpty())
        if (!stillNeeded && full.none { cover(it, hard) }) overlay.hide()
    }

    /** False after the phone is turned or the split screen is resized. */
    private fun isSameArea(a: Rect?, b: Rect?): Boolean {
        if (a == null || b == null) return a == b
        val slack = 32 * resources.displayMetrics.density
        return listOf(a.left - b.left, a.top - b.top, a.right - b.right, a.bottom - b.bottom).all { abs(it) <= slack }
    }

    /** Covers [seen] if it may not be used right now. */
    private fun cover(seen: Seen, hard: BlockReason?): Boolean {
        val target = seen.target
        val mine = budgetsFor(target)
        val decision = when {
            hard != null && target in limited -> Decision.Block(hard)
            mine.isEmpty() -> Decision.Allow
            else -> engine.check(target, mine, SystemClock.elapsedRealtime())
        }
        if (decision == Decision.Allow) return false
        covered = seen
        shownHardBlock = hard
        promptShown = decision is Decision.Prompt
        if (decision is Decision.Block) showBlock(seen, decision) else showPrompt(seen, mine, (decision as Decision.Prompt).timeUp)
        return true
    }

    private fun showBlock(seen: Seen, block: Decision.Block) {
        val target = seen.target
        val label = targetLabel(this, target)
        val covering = rules.filter { rule -> rule.plan(day).active.let { target in it.targets && !it.week.isEmpty } }
        val message = (covering.firstOrNull { it.id == block.budget?.ruleId } ?: covering.firstOrNull())?.message.orEmpty()
            .ifBlank { app.prefs.message }.ifBlank { QUOTES.random() }
        val ideas = app.prefs.ideas.shuffled().take(3)
        val until = blockedUntil(block.reason, covering)
        overlay.show(target, seen.area) {
            BlockScreen(
                target, label, blockTitle(block.reason, target), blockDetail(block, target, label), message, ideas, until,
                leaveText = when {
                    seen.area != null -> "Go back"
                    target.part != null -> "Back to ${target.part?.appName}"
                    else -> "Go to home screen"
                },
                onIdea = ::follow, onLeave = ::leave,
            )
        }
    }

    private fun showPrompt(seen: Seen, mine: List<Budget>, timeUp: Boolean) {
        val target = seen.target
        val label = targetLabel(this, target)
        val tightest = mine.minWith(
            compareBy({ engine.timeLeft(listOf(it)) ?: Long.MAX_VALUE }, { engine.opensLeft(listOf(it)) ?: Int.MAX_VALUE }),
        )
        val group = tightest.name.takeIf { tightest.ruleId.startsWith(Rule.GROUP) }
        val timeLeft = engine.timeLeft(mine)
        val opensLeft = engine.opensLeft(mine)
        val share = mine.maxOf { shareUsed(it.limits, engine.usageOf(it)) }
        val times = app.prefs.times
        val reasons = app.prefs.reasons
        overlay.show(target, seen.area) {
            PromptScreen(
                target, label, timeUp, timeLeft, opensLeft, share, group, times, reasons,
                onOpen = { minutes, reason -> open(target, minutes, reason) }, onLeave = ::leave,
            )
        }
    }

    private fun blockedUntil(reason: BlockReason, covering: List<Rule>): Long? = when (reason) {
        BlockReason.FOCUS -> app.prefs.focusUntil
        BlockReason.SLEEP -> {
            val end = LocalTime.MIDNIGHT.plusMinutes(app.prefs.sleepEnd.toLong())
            val now = ZonedDateTime.now()
            now.with(end).let { if (it.isAfter(now)) it else it.plusDays(1) }.toInstant().toEpochMilli()
        }
        else -> nextFreeDay(covering.map { it.plan(day) }, day)?.let(::startOfDay)
    }

    private fun open(target: String, minutes: Int, reason: String) {
        if (engine.start(target, budgetsFor(target), minutes)) {
            dirty += target
            val record = OpenRecord(day = day, pkg = target, minutes = minutes, reason = reason)
            scope.launch {
                persistNow()
                app.dao.addOpen(record)
            }
        }
        overlay.hide()
        sync()
    }

    /** Leaves what is covered: an app for the home screen, a website or section for the page before it. */
    private fun leave() {
        val target = overlay.target ?: return
        if (promptShown) app.prefs.addWalkAway(day)
        promptShown = false
        if (target.isApp) return goHome()
        overlay.hide()
        val now = SystemClock.elapsedRealtime()
        // If going back did not get away from it a moment ago, going back again would not either.
        val stuck = now - lastBack < STUCK_MS
        lastBack = now
        settleUntil = now + 1_000
        scope.launch {
            delay(150) // the app needs a moment to be in front again, or Back would not reach it
            performGlobalAction(if (stuck) GLOBAL_ACTION_HOME else GLOBAL_ACTION_BACK)
        }
    }

    private fun goHome() {
        performGlobalAction(GLOBAL_ACTION_HOME)
        // Never leave the phone covered if the launcher sends no event.
        scope.launch {
            delay(600)
            settleUntil = SystemClock.elapsedRealtime() + SETTLE_MS
            overlay.hide()
        }
    }

    private fun follow(idea: String) {
        if (idea != Prefs.CALL) return goHome()
        try {
            startActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: RuntimeException) {
            return goHome()
        }
        // Some phones quietly refuse to open another app from here.
        scope.launch {
            delay(1_000)
            if (overlay.target != null) goHome()
        }
    }

    private suspend fun persistNow() {
        val now = System.currentTimeMillis()
        if (now - app.prefs.lastSeen !in 0..4_000) app.prefs.lastSeen = now
        if (dirty.isEmpty()) return
        val rows = dirty.map { target -> engine.usageOf(target).let { DailyUsage(day, target, it.usedMs, it.opens) } }
        dirty.clear()
        app.dao.saveUsage(rows)
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (connected) {
            overlay.hide()
            overlay.hideNote()
            unregisterReceiver(screenOff)
        }
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val SETTLE_MS = 700L
        const val STUCK_MS = 6_000L
    }
}
