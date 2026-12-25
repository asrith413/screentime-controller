package com.screentime.controller.data

import android.app.Notification
import android.database.sqlite.SQLiteDatabase
import android.os.Process
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import com.screentime.controller.App
import com.screentime.controller.rules.DayUsage
import com.screentime.controller.rules.Limits
import com.screentime.controller.rules.MINUTE_MS
import com.screentime.controller.rules.Spec
import com.screentime.controller.rules.Usage
import com.screentime.controller.rules.Week
import com.screentime.controller.service.canWait
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DataTest {
    private val app = ApplicationProvider.getApplicationContext<App>()

    /** Builds the database exactly as version 0.2 left it on the phone. */
    private fun oldDatabase(vararg rows: String) {
        val file = app.getDatabasePath("guard.db").apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            listOf(
                "CREATE TABLE IF NOT EXISTS `AppRule` (`pkg` TEXT NOT NULL, `label` TEXT NOT NULL, `minutes` INTEGER, `opens` INTEGER, `hasPending` INTEGER NOT NULL, `pendingMinutes` INTEGER, `pendingOpens` INTEGER, `pendingFromDay` INTEGER NOT NULL, `message` TEXT NOT NULL, PRIMARY KEY(`pkg`))",
                "CREATE TABLE IF NOT EXISTS `DailyUsage` (`day` INTEGER NOT NULL, `pkg` TEXT NOT NULL, `usedMs` INTEGER NOT NULL, `opens` INTEGER NOT NULL, PRIMARY KEY(`day`, `pkg`))",
                "CREATE TABLE IF NOT EXISTS `OpenRecord` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `day` INTEGER NOT NULL, `pkg` TEXT NOT NULL, `minutes` INTEGER NOT NULL, `reason` TEXT NOT NULL)",
                "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
                "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '45450895bdd6cb58fd5da8741469c443')",
                "PRAGMA user_version = 1", *rows,
            ).forEach(db::execSQL)
        }
    }

    @Test fun updatingFromTheOldVersionKeepsLimitsAndHistory() = runBlocking {
        oldDatabase(
            "INSERT INTO AppRule VALUES ('com.instagram.android', 'Instagram', 60, 10, 1, 90, NULL, 500, 'Read instead')",
            "INSERT INTO AppRule VALUES ('com.example.game', 'Game', 30, NULL, 0, NULL, NULL, 0, '')",
            "INSERT INTO AppRule VALUES ('com.example.gone', 'Removed', NULL, NULL, 0, NULL, NULL, 0, '')",
            "INSERT INTO DailyUsage VALUES (499, 'com.instagram.android', 1200000, 4)",
            "INSERT INTO OpenRecord (day, pkg, minutes, reason) VALUES (499, 'com.instagram.android', 10, 'Just a habit')",
        )
        val (game, instagram) = app.dao.rules().first()
        assertEquals(Spec(setOf("com.example.game"), Week(Limits(30))), game.spec)
        assertNull(game.nextSpec)
        val both = setOf("com.instagram.android", "web:instagram.com")
        assertEquals(Spec(both, Week(Limits(60, 10))), instagram.plan(499).active)
        assertEquals(Spec(both, Week(Limits(90))), instagram.plan(500).active)
        assertEquals("Read instead", instagram.message)
        assertEquals(2, app.dao.rules().first().size)
        assertEquals(DailyUsage(499, "com.instagram.android", 1_200_000, 4), app.dao.usageOn(499).single())
        assertEquals("Just a habit", app.dao.opensSince(499).first().single().reason)
    }

    @Test fun limitsComeBackFromStorageUnchanged() = runBlocking {
        val spec = Spec(setOf("a.b", "web:x.com", "part:reels"), Week(Limits(0, null), Limits(null, 5), setOf(6, 7)))
        val rule = Rule("group:1", "Social", "Go outside", spec, Spec(setOf("a.b")), 9)
        app.dao.saveRule(rule)
        assertEquals(rule, app.dao.rules().first().single())
    }

    @Test fun savingALooserLimitKeepsTodaysOne() = runBlocking {
        val targets = setOf("a")
        app.saveLimit("a", "A", "", Spec(targets, Week(Limits(30))))
        app.saveLimit("a", "A", " Later ", Spec(targets, Week(Limits(60))))
        val rule = app.dao.rules().first().single()
        assertEquals(Limits(30), rule.plan(today()).active.week.on(today()))
        assertEquals(Limits(60), rule.plan(today() + 1).active.week.on(today() + 1))
        assertEquals("Later", rule.message)
    }

    private fun day(offset: Long, minutes: Long, whole: Boolean = true) =
        DayUsage(today() + offset, List(24) { if (it == 9) minutes * MINUTE_MS else 0 }, emptyMap(), whole)

    @Test fun savedDaysNeverShrinkAndKeepTheirGoal() = runBlocking {
        app.prefs.goalMinutes = 120
        app.saveTotals(listOf(day(-2, 80, whole = false), day(-1, 100), day(0, 50)))
        app.prefs.goalMinutes = 60
        app.saveTotals(listOf(day(-1, 40), day(0, 70)))
        val saved = app.dao.totals().first()
        assertEquals(listOf(100 * MINUTE_MS, 70 * MINUTE_MS), saved.map { it.totalMs })
        assertEquals(listOf(120, 60), saved.map { it.goalMinutes })
    }

    @Test fun addsUpAGroupAcrossAppsAndWebsites() {
        val rule = Rule("group:1", "Social", "", Spec(setOf("a", "b", "web:x.com"), Week(Limits(30))), null, 0)
        val counted = listOf(DailyUsage(5, "a", 10 * MINUTE_MS, 1), DailyUsage(5, "web:x.com", 5 * MINUTE_MS, 1))
        val phone = DayUsage(5, List(24) { 0 }, mapOf("a" to Usage(99 * MINUTE_MS, 9), "b" to Usage(20 * MINUTE_MS, 3)))
        val state = limitStates(listOf(rule), counted, phone, 5).single()
        assertEquals(Usage(35 * MINUTE_MS, 5), state.usage)
        assertTrue(state.blocked)
    }

    @Test fun focusCoversLimitsOfOtherDaysButNotShortVideos() {
        val weekend = Rule("a", "A", "", Spec(setOf("a", "web:x.com"), Week(Limits(), Limits(30), setOf(6, 7))), null, 0)
        val reels = Rule("part:reels", "Reels", "", Spec(setOf("part:reels"), Week(Limits(0))), null, 0)
        val removed = Rule("b", "B", "", Spec(setOf("b")), null, 0)
        assertEquals(setOf("a", "web:x.com"), limitedTargets(listOf(weekend, reels, removed), today()))
    }

    private fun notification(pkg: String, category: String? = null, flags: Int = 0) = StatusBarNotification(
        pkg, pkg, 1, null, 1, 1, 0,
        Notification.Builder(app, "c").setCategory(category).build().also { it.flags = flags }, Process.myUserHandle(), 0L,
    )

    @Test fun quietFocusLeavesCallsAlarmsAndMusicAlone() {
        val limited = setOf("chat")
        assertTrue(canWait(notification("chat", Notification.CATEGORY_MESSAGE), limited))
        assertFalse(canWait(notification("other"), limited))
        assertFalse(canWait(notification("chat", Notification.CATEGORY_CALL), limited))
        assertFalse(canWait(notification("chat", Notification.CATEGORY_ALARM), limited))
        assertFalse(canWait(notification("chat", flags = Notification.FLAG_ONGOING_EVENT), limited))
    }
}
