package com.screentime.controller.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryTest {
    private val today = 100L
    /** One letter per day up to yesterday: y within the goal, n over it, - no record. */
    private fun days(text: String) = text.withIndex().filter { it.value != '-' }
        .associate { today - text.length + it.index to (it.value == 'y') }

    @Test fun countsDaysInARowUpToYesterday() {
        assertEquals(3, streak(days("ynyyy"), today))
        assertEquals(0, streak(days("yyyn"), today))
        assertEquals(1, streak(days("yy-y"), today))
        assertEquals(0, streak(emptyMap(), today))
        // Today can still go over the goal, so it does not count yet.
        assertEquals(2, streak(days("yy") + (today to true), today))
    }

    @Test fun findsTheLongestRun() {
        assertEquals(4, bestStreak(days("yyyynyy"), today))
        assertEquals(2, bestStreak(days("yy-yy"), today))
        assertEquals(0, bestStreak(days("nn"), today))
    }

    @Test fun celebratesMilestones() {
        assertTrue(Streak(days("yyy"), today).isMilestone)
        assertEquals(7, Streak(days("yyy"), today).next)
        assertEquals(3, Streak(days("yy"), today).next)
    }

    private fun hours(at: Int, minutes: Long) = List(24) { if (it == at) minutes * MINUTE_MS else 0 }

    @Test fun comparesTwoWeeks() {
        val recorded = (today - 14 until today - 7).associateWith { hours(9, 120) } + (today - 7 until today).associateWith { hours(21, 90) }
        val week = weekSummary(recorded, today)!!
        assertEquals(90 * MINUTE_MS, week.average)
        assertEquals(120 * MINUTE_MS, week.averageBefore)
        assertEquals(21, week.hardestHour)
        assertEquals(today - 7, week.firstDay)
    }

    @Test fun missingDaysDoNotLowerTheAverage() {
        val week = weekSummary(mapOf(today - 2 to hours(8, 60), today - 1 to hours(8, 30)), today)!!
        assertEquals(45 * MINUTE_MS, week.average)
        assertNull(week.averageBefore)
        assertNull(week.days[0])
    }

    @Test fun todayIsLeftOutAndNoRecordMeansNoSummary() = assertNull(weekSummary(mapOf(today to hours(8, 60)), today))
}
