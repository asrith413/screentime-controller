package com.screentime.controller.service

import android.accessibilityservice.AccessibilityService
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.view.accessibility.AccessibilityEvent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.screentime.controller.App
import com.screentime.controller.data.Rule
import com.screentime.controller.data.startOfDay
import com.screentime.controller.data.today
import com.screentime.controller.rules.AppWindow
import com.screentime.controller.rules.FakeNode
import com.screentime.controller.rules.Limits
import com.screentime.controller.rules.MINUTE_MS
import com.screentime.controller.rules.Spec
import com.screentime.controller.rules.Week
import com.screentime.controller.rules.chrome
import com.screentime.controller.rules.page
import com.screentime.controller.rules.window
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.time.Duration
import org.junit.Rule as TestRule

/** Runs the real service, overlay and screens. Only the other apps are made up. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-xhdpi")
class GuardServiceTest {
    @get:TestRule val screen = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<App>()
    private val controller = Robolectric.buildService(GuardService::class.java)
    private val service get() = controller.get()
    private val target get() = service.overlay.target
    private var windows = listOf<AppWindow>()

    private val instagram = "com.instagram.android"
    private val youtube = "com.google.android.youtube"
    private val home = "com.example.home"

    @Before fun installApps() {
        screen.mainClock.autoAdvance = false
        val pm = shadowOf(app.packageManager)
        for (pkg in listOf(instagram, youtube, home, "com.android.chrome")) pm.addActivityIfNotPresent(ComponentName(pkg, "$pkg.Main"))
        pm.addIntentFilterForActivity(
            ComponentName("com.android.chrome", "com.android.chrome.Main"),
            IntentFilter(Intent.ACTION_VIEW).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addCategory(Intent.CATEGORY_DEFAULT)
                addDataScheme("https")
            },
        )
    }

    @After fun stop() {
        controller.destroy()
    }

    private fun limit(id: String, limits: Limits, vararg targets: String = arrayOf(id), message: String = "") = runBlocking {
        app.dao.saveRule(Rule(id, "Limit", message, Spec(targets.toSet(), Week(limits)), null, 0))
    }

    /** Lets the phone's clock and the screens run for [ms], in steps so the database can keep up on its own thread. */
    private fun pass(ms: Long) {
        for (step in 0 until ms step 1_000) {
            ShadowLooper.shadowMainLooper().idleFor(Duration.ofMillis(minOf(1_000, ms - step)))
            Thread.sleep(6)
            ShadowLooper.idleMainLooper()
        }
        screen.mainClock.advanceTimeBy(minOf(ms, 2_000))
    }

    /** The database answers from another thread, so this waits for it. */
    private fun waitFor(what: String, check: () -> Boolean) {
        repeat(400) {
            if (check()) return
            pass(20)
            Thread.sleep(5)
        }
        throw AssertionError("Still waiting for $what. Covered: $target")
    }

    private fun startService() {
        windows = listOf(window(home))
        controller.create()
        service.openWindows = { windows }
        service.onServiceConnected()
        // Once it is ready, opening something limited covers it. Each test starts from there.
        repeat(20) { pass(50); Thread.sleep(10) }
    }

    private fun show(vararg shown: AppWindow) {
        windows = shown.toList()
        val pkg = shown.first().pkg
        service.onAccessibilityEvent(
            AccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED).apply {
                packageName = pkg
                className = "$pkg.Main"
            },
        )
        pass(1_000)
    }

    /** Something changed inside the app that is open. */
    private fun change(shown: AppWindow) {
        windows = listOf(shown)
        service.onAccessibilityEvent(AccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED))
        pass(1_200)
    }

    private fun tap(text: String) {
        screen.onNodeWithText(text).performClick()
        pass(1_200)
    }

    private fun answerPrompt(minutes: Int) {
        pass(1_000)
        tap("$minutes")
        screen.onNodeWithText("Just a habit").performScrollTo()
        pass(1_000)
        tap("Just a habit")
        tap("Open for $minutes min")
    }

    private fun actions() = shadowOf(service).globalActionsPerformed

    @Test fun asksThenOpensThenBlocksWhenTheTimeIsUsed() {
        limit(instagram, Limits(10), message = "Go outside")
        startService()
        show(window(instagram))
        assertEquals(instagram, target)
        answerPrompt(5)
        assertNull(target)

        pass(3 * MINUTE_MS)
        screen.onNodeWithText("1 minute left").assertDoesNotExist()
        pass(MINUTE_MS + 1_000)
        assertNull(target)
        screen.onNodeWithText("1 minute left").assertExists()
        pass(5_000)
        screen.onNodeWithText("1 minute left").assertDoesNotExist()
        pass(MINUTE_MS - 4_000)
        assertEquals(instagram, target)
        screen.onNodeWithText("Time's up.\nNeed more?").assertExists()
        answerPrompt(5)
        assertNull(target)

        pass(5 * MINUTE_MS + 2_000)
        assertEquals(instagram, target)
        screen.onNodeWithText("Time limit reached").assertExists()
        screen.onNodeWithText("Go outside").assertExists()
        tap("Go to home screen")
        assertTrue(AccessibilityService.GLOBAL_ACTION_HOME in actions())

        waitFor("two opens to be saved") { runBlocking { app.dao.opensSince(today()).first() }.size == 2 }
        val used = runBlocking { app.dao.usageOn(today()) }.single { it.pkg == instagram }
        assertEquals(2, used.opens)
        assertTrue("used ${used.usedMs}", used.usedMs in 10 * MINUTE_MS..10 * MINUTE_MS + 3_000)
    }

    @Test fun oneGroupLimitCoversEveryAppInIt() {
        limit("group:1", Limits(5), instagram, youtube)
        startService()
        show(window(instagram))
        answerPrompt(5)
        pass(5 * MINUTE_MS + 2_000)
        assertEquals(instagram, target)
        show(window(home))
        assertNull(target)
        show(window(youtube))
        assertEquals(youtube, target)
        screen.onNodeWithText("Limit: 5m a day").assertExists()
    }

    @Test fun coversALimitedWebsiteAndGoesBackFromIt() {
        limit(instagram, Limits(0), instagram, "web:instagram.com")
        startService()
        show(chrome("example.com"))
        assertNull(target)
        change(chrome("instagram.com/explore"))
        assertEquals("web:instagram.com", target)
        // Typing another address must stay possible.
        change(chrome("instagram.com", typing = true))
        assertNull(target)
        change(chrome("instagram.com"))
        assertEquals("web:instagram.com", target)
        tap("Go back")
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_BACK), actions())
        // The page is still there, so a second try leaves the browser.
        pass(1_000)
        assertEquals("web:instagram.com", target)
        tap("Go back")
        assertEquals(AccessibilityService.GLOBAL_ACTION_HOME, actions().last())
    }

    @Test fun websiteTimeCountsWhileTheAddressBarIsScrolledAway() {
        limit("web:reddit.com", Limits(5))
        startService()
        show(chrome("reddit.com/r/all"))
        answerPrompt(5)
        assertNull(target)
        change(window("com.android.chrome", page()))
        pass(5 * MINUTE_MS)
        assertEquals("web:reddit.com", target)
    }

    @Test fun blocksReelsButNotTheRestOfInstagram() {
        limit("part:reels", Limits(0))
        startService()
        show(window(instagram, FakeNode("$instagram:id/feed")))
        assertNull(target)
        val reels = window(instagram, FakeNode("$instagram:id/clips_viewer_view_pager"))
        change(reels)
        assertEquals("part:reels", target)
        screen.onNodeWithText("The rest of Instagram still works").assertExists()
        tap("Back to Instagram")
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_BACK), actions())
        change(window(instagram, FakeNode("$instagram:id/feed")))
        assertNull(target)
    }

    @Test fun focusClosesLimitedAppsAndWebsitesOnly() {
        limit(instagram, Limits(60), instagram, "web:instagram.com")
        app.prefs.focusUntil = System.currentTimeMillis() + 30 * MINUTE_MS
        startService()
        show(window(instagram))
        assertEquals(instagram, target)
        screen.onNodeWithText("You're focusing").assertExists()
        show(chrome("instagram.com"))
        assertEquals("web:instagram.com", target)
        show(window(youtube))
        assertNull(target)
        show(window(instagram))
        app.prefs.focusUntil = 0
        pass(2_000)
        assertEquals("the prompt replaces the focus screen", instagram, target)
        screen.onNodeWithText("How long\ndo you need?").assertExists()
    }

    @Test fun timeFromBeforeInstallingCounts() {
        val usage = shadowOf(app.getSystemService(UsageStatsManager::class.java))
        val start = maxOf(startOfDay(today()), System.currentTimeMillis() - 40 * MINUTE_MS)
        val used = System.currentTimeMillis() - start
        usage.addEvent(instagram, start, UsageEvents.Event.ACTIVITY_RESUMED)
        usage.addEvent(instagram, start + used, UsageEvents.Event.ACTIVITY_PAUSED)
        limit(instagram, Limits((used / MINUTE_MS / 2).toInt()))
        startService()
        show(window(instagram))
        assertEquals(instagram, target)
        screen.onNodeWithText("Time limit reached").assertExists()
    }

    @Test fun aBlockedPageInSplitScreenDoesNotStopTheClockNextToIt() {
        limit("web:reddit.com", Limits(0))
        limit(youtube, Limits(5))
        startService()
        show(window(youtube))
        answerPrompt(5)
        windows = listOf(window(youtube), chrome("reddit.com"))
        pass(2_000)
        assertEquals("web:reddit.com", target)
        pass(5 * MINUTE_MS)
        val used = runBlocking { app.dao.usageOn(today()) }.single { it.pkg == youtube }
        assertTrue("counted ${used.usedMs}", used.usedMs >= 5 * MINUTE_MS - 6_000)
    }
}
