package com.screentime.controller.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LimitsTest {
    private val both = Limits(minutes = 60, opens = 10)
    private val wednesday = LocalDate.of(2026, 12, 23).toEpochDay()
    private val saturday = wednesday + 3
    private fun every(limits: Limits, vararg targets: String = arrayOf("a")) = Spec(targets.toSet(), Week(limits))

    @Test fun allowsWhenNeitherLimitIsReached() =
        assertNull(blockReasonForNewOpen(both, Usage(59 * MINUTE_MS, 9)))

    @Test fun blocksWhenTimeRunsOutFirst() =
        assertEquals(BlockReason.TIME, blockReasonForNewOpen(both, Usage(60 * MINUTE_MS, 2)))

    @Test fun blocksWhenOpensRunOutFirst() =
        assertEquals(BlockReason.OPENS, blockReasonForNewOpen(both, Usage(5 * MINUTE_MS, 10)))

    @Test fun ignoresLimitsThatAreOff() {
        assertNull(blockReasonForNewOpen(Limits(minutes = 60), Usage(0, 500)))
        assertNull(blockReasonForNewOpen(Limits(opens = 3), Usage(900 * MINUTE_MS, 2)))
    }

    @Test fun zeroMinutesBlocksAllDay() =
        assertEquals(BlockReason.TIME, blockReasonForNewOpen(Limits(minutes = 0), Usage()))

    @Test fun shareFollowsTheLimitThatIsCloser() {
        assertEquals(0.5f, shareUsed(both, Usage(6 * MINUTE_MS, 5)), 0f)
        assertEquals(1f, shareUsed(Limits(minutes = 0), Usage()), 0f)
    }

    @Test fun differentDaysHaveDifferentLimits() {
        val week = Week(Limits(30), Limits(120), setOf(6, 7))
        assertEquals(Limits(30), week.on(wednesday))
        assertEquals(Limits(120), week.on(saturday))
        assertTrue(Week(Limits(), Limits(), setOf(6)).isEmpty)
        assertTrue(!Week(Limits(), Limits(5), setOf(6)).isEmpty)
    }

    @Test fun stricterChangeAppliesNow() =
        assertEquals(Plan(every(Limits(30, 5))), change(every(both), every(Limits(30, 5)), wednesday))

    @Test fun looserChangeWaitsUntilTomorrow() {
        val plan = change(every(both), every(Limits(90, 10)), wednesday)
        assertEquals(every(both), plan.on(wednesday).active)
        assertEquals(every(Limits(90, 10)), plan.on(wednesday + 1).active)
        assertNull(plan.on(wednesday + 1).pending)
    }

    @Test fun mixedChangeAppliesOnlyTheStricterPartNow() {
        val plan = change(every(both), every(Limits(90, 5)), wednesday)
        assertEquals(Limits(60, 5), plan.on(wednesday).active.week.on(wednesday))
        assertEquals(Limits(90, 5), plan.on(wednesday + 1).active.week.on(wednesday + 1))
    }

    @Test fun removingWaitsButANewLimitDoesNot() {
        val removed = change(every(both), Spec(setOf("a")), wednesday)
        assertEquals(both, removed.on(wednesday).active.week.on(wednesday))
        assertTrue(removed.on(wednesday + 1).active.week.isEmpty)
        assertEquals(Plan(every(both)), change(Spec(), every(both), wednesday))
        // Setting up something again after its limit was removed starts afresh.
        assertEquals(Plan(every(both)), change(Spec(setOf("a", "old")), every(both), wednesday))
    }

    @Test fun addingAnAppToAGroupIsNowAndTakingOneOutIsTomorrow() {
        val group = every(both, "a", "b")
        assertEquals(setOf("a", "b", "c"), change(group, every(both, "a", "b", "c"), wednesday).active.targets)
        val smaller = change(group, every(both, "a"), wednesday)
        assertEquals(setOf("a", "b"), smaller.on(wednesday).active.targets)
        assertEquals(setOf("a"), smaller.on(wednesday + 1).active.targets)
    }

    @Test fun looserLimitsForOtherDaysNeedNoWait() {
        val now = Week(Limits(30), Limits(60), setOf(6, 7))
        val wanted = Week(Limits(30), Limits(180), setOf(6, 7))
        assertEquals(Plan(Spec(setOf("a"), wanted)), change(Spec(setOf("a"), now), Spec(setOf("a"), wanted), wednesday))
        // But on the Saturday itself it has to wait.
        assertEquals(Limits(60), change(Spec(setOf("a"), now), Spec(setOf("a"), wanted), saturday).active.week.on(saturday))
    }

    @Test fun findsTheNextDayWithSomethingLeft() {
        assertEquals(wednesday + 1, nextFreeDay(listOf(Plan(every(both))), wednesday))
        val weekendsOnly = Plan(Spec(setOf("a"), Week(Limits(0), Limits(60), setOf(6, 7))))
        assertEquals(saturday, nextFreeDay(listOf(weekendsOnly), wednesday))
        assertNull(nextFreeDay(listOf(Plan(every(Limits(0)))), wednesday))
    }
}
