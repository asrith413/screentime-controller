package com.screentime.controller.rules

import com.screentime.controller.rules.EventKind.PAUSED
import com.screentime.controller.rules.EventKind.RESUMED
import com.screentime.controller.rules.EventKind.SCREEN_OFF
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class PhoneTest {
    private val hour = 60 * MINUTE_MS
    private fun on(t: Long, pkg: String, cls: String = "Main") = AppEvent(t, RESUMED, pkg, cls)
    private fun off(t: Long, pkg: String, cls: String = "Main") = AppEvent(t, PAUSED, pkg, cls)

    @Test fun addsUpTimeAndOpens() {
        val f = foreground(listOf(on(0, "a"), off(100_000, "a"), on(200_000, "a"), off(250_000, "a")), 0, hour)
        assertEquals(Usage(150_000, 2), f.totals()["a"])
    }

    @Test fun movingBetweenScreensOfOneAppIsOneOpen() {
        val f = foreground(listOf(on(0, "a", "X"), off(50, "a", "X"), on(60, "a", "Y"), off(1_060, "a", "Y")), 0, hour)
        assertEquals(1, f.totals().getValue("a").opens)
    }

    @Test fun latePauseOfPreviousAppDoesNotStopTheNewOne() {
        val f = foreground(listOf(on(0, "a"), on(1_000, "b"), off(1_100, "a"), off(5_000, "b")), 0, hour)
        assertEquals(1_000, f.totals().getValue("a").usedMs)
        assertEquals(4_000, f.totals().getValue("b").usedMs)
    }

    @Test fun screenOffStopsCounting() {
        val f = foreground(listOf(on(0, "a"), AppEvent(3_000, SCREEN_OFF)), 0, hour)
        assertEquals(3_000, f.totals().getValue("a").usedMs)
    }

    @Test fun appOpenAcrossTheStartCountsOnlyTheInsidePart() {
        val f = foreground(listOf(on(0, "a"), off(hour + 5_000, "a")), hour, 2 * hour)
        assertEquals(Usage(5_000, 0), f.totals()["a"])
    }

    @Test fun appStillOpenCountsUntilNow() =
        assertEquals(hour, foreground(listOf(on(0, "a")), 0, hour).totals().getValue("a").usedMs)

    @Test fun splitsAcrossHoursAndMidnightAndSkipsHomeScreen() {
        val f = foreground(listOf(on(22 * hour + hour / 2, "a"), on(24 * hour + hour / 4, "home")), 0, 25 * hour)
        val (first, second) = byDay(f, 0L..1L, ZoneOffset.UTC, setOf("home"))
        assertEquals(hour / 2, first.hours[22])
        assertEquals(hour, first.hours[23])
        assertEquals(hour / 4, second.hours[0])
        assertEquals(hour / 4, second.totalMs)
        assertEquals(1, first.opens)
    }

    @Test fun aDayTheLogOnlyPartlyCoversIsMarked() {
        val f = foreground(listOf(on(10 * hour, "a"), off(11 * hour, "a")), 0, 48 * hour)
        assertEquals(listOf(false, true), byDay(f, 0L..1L, ZoneOffset.UTC, emptySet(), since = 10 * hour).map { it.whole })
        assertEquals(listOf(true, true), byDay(f, 0L..1L, ZoneOffset.UTC, emptySet(), since = -hour).map { it.whole })
    }

    @Test fun windowCanCrossMidnight() {
        assertTrue(inWindow(1380, 420, 1400))
        assertTrue(inWindow(1380, 420, 10))
        assertFalse(inWindow(1380, 420, 420))
        assertFalse(inWindow(600, 600, 600))
        assertTrue(inWindow(540, 1020, 540))
    }

    @Test fun formatsDurations() =
        assertEquals(listOf("0m", "<1m", "42m", "3h", "3h 42m"),
            listOf(0, 5_000, 42 * MINUTE_MS, 3 * hour, 222 * MINUTE_MS).map { duration(it.toLong()) })
}
