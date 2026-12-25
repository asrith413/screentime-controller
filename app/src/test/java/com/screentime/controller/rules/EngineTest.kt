package com.screentime.controller.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineTest {
    private val app = "com.example"
    private val budget = Budget("rule", "Example", Limits(minutes = 20, opens = 2), setOf(app))
    private val limits = listOf(budget)
    private val engine = Engine()

    @Test fun promptAloneDoesNotCountAsAnOpen() {
        assertEquals(Decision.Prompt(false), engine.check(app, limits, 0))
        assertEquals(0, engine.usageOf(app).opens)
    }

    @Test fun allowedAfterPromptAndCountedOnce() {
        assertTrue(engine.start(app, limits, 5))
        assertEquals(Decision.Allow, engine.check(app, limits, 0))
        assertEquals(1, engine.usageOf(app).opens)
    }

    @Test fun asksAgainWhenChosenTimeEnds() {
        engine.start(app, limits, 5)
        engine.use(app, 5 * MINUTE_MS)
        assertEquals(Decision.Prompt(true), engine.check(app, limits, 0))
    }

    @Test fun blocksMidUseWhenDailyTimeEnds() {
        engine.start(app, limits, 30)
        engine.use(app, 20 * MINUTE_MS)
        assertEquals(Decision.Block(BlockReason.TIME, budget), engine.check(app, limits, 0))
        assertFalse(engine.start(app, limits, 5))
    }

    @Test fun lastAllowedOpenKeepsWorkingThenBlocks() {
        engine.start(app, limits, 5)
        engine.use(app, 5 * MINUTE_MS)
        engine.check(app, limits, 0)
        engine.start(app, limits, 5)
        assertEquals(Decision.Allow, engine.check(app, limits, 0))
        engine.use(app, 5 * MINUTE_MS)
        assertEquals(Decision.Block(BlockReason.OPENS, budget), engine.check(app, limits, 0))
    }

    @Test fun quickReturnIsTheSameOpen() {
        engine.start(app, limits, 5)
        engine.leaveAllExcept(emptySet(), 1_000)
        engine.leaveAllExcept(emptySet(), 20_000)
        assertEquals(Decision.Allow, engine.check(app, limits, 31_000))
    }

    @Test fun lateReturnAsksAgain() {
        engine.start(app, limits, 5)
        engine.leaveAllExcept(emptySet(), 1_000)
        assertEquals(Decision.Prompt(false), engine.check(app, limits, 31_001))
    }

    @Test fun newDayClearsUsage() {
        engine.start(app, limits, 20)
        engine.use(app, 20 * MINUTE_MS)
        engine.check(app, limits, 0)
        engine.loadUsage(emptyMap())
        assertEquals(Decision.Prompt(false), engine.check(app, limits, 0))
    }

    @Test fun usageFromBeforeInstallCanBlockStraightAway() {
        engine.raise(app, Usage(25 * MINUTE_MS, 1))
        assertEquals(Decision.Block(BlockReason.TIME, budget), engine.check(app, limits, 0))
    }

    @Test fun raisingNeverLowersUsage() {
        engine.raise(app, Usage(10 * MINUTE_MS, 1))
        engine.raise(app, Usage(5 * MINUTE_MS, 2))
        assertEquals(Usage(10 * MINUTE_MS, 2), engine.usageOf(app))
    }

    @Test fun warnsOnceNearTheEnd() {
        engine.start(app, limits, 5)
        assertFalse(engine.takeWarning(app, limits))
        engine.use(app, 4 * MINUTE_MS)
        assertTrue(engine.takeWarning(app, limits))
        assertFalse(engine.takeWarning(app, limits))
    }

    private val group = Budget("group:1", "Social", Limits(minutes = 30), setOf("x", "y", "web:x.com"))

    @Test fun appsInAGroupUseUpOneLimitTogether() {
        engine.start("x", listOf(group), 30)
        engine.use("x", 20 * MINUTE_MS)
        assertEquals(10 * MINUTE_MS, engine.timeLeft(listOf(group)))
        engine.start("web:x.com", listOf(group), 30)
        engine.use("web:x.com", 10 * MINUTE_MS)
        assertEquals(Decision.Block(BlockReason.TIME, group), engine.check("y", listOf(group), 0))
    }

    @Test fun chosenTimeNeverExceedsWhatIsLeft() {
        engine.raise("x", Usage(26 * MINUTE_MS, 1))
        engine.start("y", listOf(group), 15)
        engine.use("y", 4 * MINUTE_MS)
        assertEquals(Decision.Block(BlockReason.TIME, group), engine.check("y", listOf(group), 0))
    }

    @Test fun theStricterOfTwoLimitsDecides() {
        val own = Budget("x", "X", Limits(minutes = 60, opens = 1), setOf("x"))
        engine.start("x", listOf(own, group), 5)
        assertEquals(30 * MINUTE_MS, engine.timeLeft(listOf(own, group)))
        engine.use("x", 5 * MINUTE_MS)
        assertEquals(Decision.Block(BlockReason.OPENS, own), engine.check("x", listOf(own, group), 0))
        assertEquals(Decision.Prompt(false), engine.check("y", listOf(group), 0))
    }
}
