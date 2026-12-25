package com.screentime.controller.ui

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.provider.Settings
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.screentime.controller.App
import com.screentime.controller.MainActivity
import com.screentime.controller.data.Rule
import com.screentime.controller.data.today
import com.screentime.controller.rules.Limits
import com.screentime.controller.service.GuardService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.time.Duration
import org.junit.Rule as TestRule

/** Taps through the whole app as a person would. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-xhdpi")
class AppTest {
    @get:TestRule val screen = createEmptyComposeRule()
    private val app = ApplicationProvider.getApplicationContext<App>()

    @Before fun phone() {
        screen.mainClock.autoAdvance = false
        Settings.Secure.putString(
            app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ComponentName(app, GuardService::class.java).flattenToString(),
        )
        install("com.instagram.android", "Instagram")
        install("com.reddit.frontpage", "Reddit")
        install("com.example.notes", "Notes")
    }

    private fun install(pkg: String, name: String) {
        val main = ComponentName(pkg, "$pkg.Main")
        shadowOf(app.packageManager).addOrUpdateActivity(
            ActivityInfo().apply {
                packageName = pkg
                this.name = main.className
                applicationInfo = ApplicationInfo().apply { packageName = pkg; nonLocalizedLabel = name; enabled = true }
            },
        )
        shadowOf(app.packageManager).addIntentFilterForActivity(
            main, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) },
        )
    }

    /** Lets screens move and the database answer. */
    private fun settle() = repeat(12) {
        ShadowLooper.shadowMainLooper().idleFor(Duration.ofMillis(100))
        screen.mainClock.advanceTimeBy(150)
        Thread.sleep(8)
    }

    private fun tap(node: SemanticsNodeInteraction) {
        node.performClick()
        settle()
    }

    private fun tap(text: String) = tap(screen.onNodeWithText(text))
    /** Swipes up until [text] can be seen. Scrolling by command would wait for a clock that only [settle] moves. */
    private fun find(text: String): SemanticsNodeInteraction {
        repeat(12) {
            val found = screen.onAllNodesWithText(text)
            if (found.fetchSemanticsNodes().isNotEmpty() && found.onFirst().isDisplayed()) return found.onFirst()
            screen.onAllNodes(isRoot()).onFirst().performTouchInput { swipeUp(startY = height * 0.65f, endY = height * 0.35f) }
            settle()
        }
        throw AssertionError("Never found $text")
    }

    private fun rules() = runBlocking { app.dao.rules().first() }

    private fun openAdd() {
        ActivityScenario.launch(MainActivity::class.java)
        settle()
        find("Your limits")
        tap(screen.onNodeWithContentDescription("Add a limit"))
    }

    @Test fun setsUpAGroupWithItsOwnWeekend() {
        openAdd()
        tap("A group")
        tap("Social")
        tap("Continue with 2 apps")
        tap(screen.onAllNodes(isToggleable()).onFirst()) // different on some days
        screen.onNodeWithText("Mon–Fri").assertExists()
        // The weekend is chosen now, so this blocks nothing on the other days.
        tap(screen.onNodeWithContentDescription("Friday"))
        tap("Save limit")
        val rule = rules().single()
        assertEquals("Social", rule.label)
        assertEquals("${Rule.GROUP}1", rule.id)
        assertEquals(setOf("com.instagram.android", "com.reddit.frontpage", "web:instagram.com", "web:reddit.com"), rule.spec.targets)
        assertEquals(setOf(5, 6, 7), rule.spec.week.otherDays)
        assertEquals(Limits(60), rule.spec.week.other)
        // And it shows up on Today.
        find("Shared by 2 apps")
    }

    @Test fun backReturnsToTheGroupWithItsAppsStillChosen() {
        openAdd()
        tap("A group")
        tap("Social")
        tap("Notes")
        tap("Continue with 3 apps")
        tap(screen.onNodeWithContentDescription("Back"))
        screen.onNodeWithText("Continue with 3 apps").assertIsEnabled()
    }

    @Test fun blocksShortVideosWithOneSwitchAndAllowsThemAgainTomorrow() {
        openAdd()
        tap("Short videos")
        tap(screen.onAllNodes(isToggleable()).onFirst())
        val rule = rules().single()
        assertEquals("part:reels", rule.id)
        assertEquals(Limits(0), rule.plan(today()).active.week.on(today()))
        tap(screen.onAllNodes(isToggleable()).onFirst())
        screen.onNodeWithText("Allowed again from tomorrow").assertExists()
        assertEquals(Limits(0), rules().single().plan(today()).active.week.on(today()))
        assertTrue(rules().single().plan(today() + 1).active.week.isEmpty)
    }

    @Test fun limitsAWebsiteAndFindsItAgain() {
        openAdd()
        tap("A website")
        tap("YouTube")
        screen.onNodeWithText("Website too").assertDoesNotExist()
        tap("Save limit")
        assertEquals(setOf("web:youtube.com"), rules().single().spec.targets)
        tap(find("youtube.com"))
        tap(find("Remove limit from tomorrow"))
        assertTrue(rules().single().plan(today() + 1).active.week.isEmpty)
        // Changing your mind the same day keeps the limit.
        tap(find("youtube.com"))
        tap("Save limit")
        assertEquals(Limits(60), rules().single().plan(today() + 1).active.week.on(today() + 1))
    }
}
