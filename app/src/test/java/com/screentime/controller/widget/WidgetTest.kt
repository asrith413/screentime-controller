package com.screentime.controller.widget

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.screentime.controller.App
import com.screentime.controller.data.saveLimit
import com.screentime.controller.rules.Limits
import com.screentime.controller.rules.MINUTE_MS
import com.screentime.controller.rules.Spec
import com.screentime.controller.rules.Week
import com.screentime.controller.ui.Dark
import com.screentime.controller.ui.Light
import com.screentime.controller.ui.Palette
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-xhdpi")
class WidgetTest {
    private val app = ApplicationProvider.getApplicationContext<App>()
    private val rows = listOf(
        WidgetData.Row("Social", "18m left", 0.7f), WidgetData.Row("YouTube", "Done for today", 1f),
        WidgetData.Row("reddit.com", "25m left · 3 opens left", 0.2f), WidgetData.Row("Games", "1h left", 0f),
    )
    private fun minutes(n: Long) = n * MINUTE_MS

    private fun draw(name: String, width: Float, height: Float, data: WidgetData, p: Palette = Light) {
        val file = File("build/shots/widget_$name.png").apply { parentFile?.mkdirs() }
        file.outputStream().use { drawWidget(app, width, height, data, p).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun drawsEverySize() {
        draw("wide", 344f, 164f, WidgetData(minutes(162), minutes(240), rows))
        draw("wide_dark", 344f, 164f, WidgetData(minutes(162), minutes(240), rows), Dark)
        draw("square", 164f, 164f, WidgetData(minutes(75), minutes(240), rows))
        draw("over", 164f, 164f, WidgetData(minutes(291), minutes(240), rows))
        draw("flat", 344f, 80f, WidgetData(minutes(162), minutes(240), rows))
        draw("empty", 344f, 164f, WidgetData(minutes(20), minutes(240), emptyList()))
        draw("setup", 164f, 164f, WidgetData(null, minutes(240), emptyList()))
        // A full-screen widget must stay within what Android accepts.
        val big = drawWidget(app, 400f, 800f, WidgetData(minutes(162), minutes(240), rows), Light)
        assertTrue(big.byteCount <= 2_500_000)
    }

    @Test fun listsWhatIsLeft() = runBlocking {
        app.saveLimit("a", "Social", "", Spec(setOf("a"), Week(Limits(60, 5))))
        app.saveLimit("part:reels", "Reels", "", Spec(setOf("part:reels"), Week(Limits(0))))
        val data = TideWidget.load(app)
        assertEquals(listOf("Social" to "1h left · 5 opens left"), data.rows.map { it.name to it.left })
    }

    @Test fun saysHowMuchIsLeftOfTheGoal() {
        assertEquals("1h 18m left of 4h", WidgetData(minutes(162), minutes(240), emptyList()).status)
        assertEquals("51m over 4h", WidgetData(minutes(291), minutes(240), emptyList()).status)
        assertEquals("Tap to finish setup", WidgetData(null, minutes(240), emptyList()).status)
    }
}
