package com.screentime.controller.ui

import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.screentime.controller.MainActivity
import com.screentime.controller.data.Prefs
import com.screentime.controller.rules.MINUTE_MS
import com.screentime.controller.service.GuardService
import com.screentime.controller.service.OverlayWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.time.Duration

/** Uses the real screens with animations running. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-xhdpi")
class FlowTest {
    @get:Rule val rule = createComposeRule()

    private fun pass(ms: Long) = rule.mainClock.advanceTimeBy(ms)

    @Test fun promptAsksTimeThenReasonThenOpens() {
        rule.mainClock.autoAdvance = false
        var opened: Pair<Int, String>? = null
        rule.setContent {
            GuardTheme(motion = true) {
                PromptScreen(
                    "ig", "Instagram", false, 18 * MINUTE_MS, 4, 0.7f, null, listOf(5, 10, 15, 30), Prefs.ALL_REASONS, onOpen = { m, r -> opened = m to r }, onLeave = {},
                )
            }
        }
        pass(1_500)
        rule.onNodeWithText("10").performClick()
        pass(1_500)
        rule.onNodeWithText("Get inspired").performClick()
        pass(1_500)
        assertNull(opened)
        rule.onNodeWithText("Open for 10 min").performClick()
        pass(100)
        assertEquals(10 to "Get inspired", opened)
    }

    @Test fun choosingSomethingElseShowsItBeforeLeaving() {
        rule.mainClock.autoAdvance = false
        var chosen: String? = null
        rule.setContent {
            GuardTheme(motion = true) {
                BlockScreen("ig", "Instagram", "Time limit reached", "Instagram: 1h a day", "Go outside", listOf("Take a walk", "Step outside"), null, "Go to home screen", { chosen = it }, {})
            }
        }
        pass(2_500)
        rule.onNodeWithText("Take a walk").performClick()
        pass(300)
        assertNull(chosen)
        pass(1_000)
        assertEquals("Take a walk", chosen)
    }

    @Test fun scrollingTheWheelChangesTheValue() {
        rule.mainClock.autoAdvance = false
        var value = 60
        rule.setContent { GuardTheme(motion = true) { DurationWheel(value, 12) { value = it } } }
        pass(500)
        rule.onNodeWithContentDescription("Minutes").performTouchInput { swipeUp() }
        pass(4_000)
        assertTrue("still $value", value in 61..119)
    }

    @Test fun focusEndsOnlyAfterAFullHold() {
        rule.mainClock.autoAdvance = false
        var ended = 0
        rule.setContent {
            GuardTheme(motion = true) {
                FocusScreen(
                    System.currentTimeMillis() + 20 * MINUTE_MS, 25, "2 apps", false, SleepState(false, 0, 0, false),
                    {}, { ended++ }, {}, {}, {},
                )
            }
        }
        pass(1_000)
        val button = rule.onNodeWithText("Hold to end early")
        button.performTouchInput { down(center) }
        pass(1_000)
        button.performTouchInput { up() }
        pass(500)
        assertEquals(0, ended)
        button.performTouchInput { down(center) }
        pass(3_500)
        assertEquals(1, ended)
    }

    @Test fun appOpensOnSetupWithoutPermissions() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup()
        ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS)
        assertTrue(!activity.get().isFinishing)
        activity.pause().stop().destroy()
    }

    @Test fun overlayWindowShowsAndHides() {
        val service = Robolectric.buildService(GuardService::class.java).get()
        val overlay = OverlayWindow(service) {}
        overlay.show("ig") { Text("Blocked") }
        ShadowLooper.shadowMainLooper().idleFor(Duration.ofMillis(200))
        assertEquals("ig", overlay.target)
        overlay.hide()
        assertNull(overlay.target)
    }
}
