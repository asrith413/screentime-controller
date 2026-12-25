package com.screentime.controller.ui

import android.content.pm.ApplicationInfo
import com.screentime.controller.rules.Limits
import com.screentime.controller.rules.MINUTE_MS
import com.screentime.controller.rules.Plan
import com.screentime.controller.rules.Spec
import com.screentime.controller.rules.Streak
import com.screentime.controller.rules.Week
import com.screentime.controller.rules.change
import com.screentime.controller.rules.weekSummary
import com.screentime.controller.websitesFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class WordsTest {
    private val wednesday = LocalDate.of(2026, 12, 23).toEpochDay()

    @Test fun namesDays() {
        assertEquals("Mon–Fri", daysText(setOf(1, 2, 3, 4, 5)))
        assertEquals("Sat, Sun", daysText(setOf(7, 6)))
        assertEquals("Mon, Wed–Fri, Sun", daysText(setOf(1, 3, 4, 5, 7)))
        assertEquals("30m Mon–Fri, 2h Sat, Sun", weekText(Week(Limits(30), Limits(120), setOf(6, 7))))
        assertEquals("1h · 1 open", weekText(Week(Limits(60, 1))))
        assertEquals("no limit Mon–Fri, blocked Sat, Sun", weekText(Week(Limits(), Limits(0), setOf(6, 7))))
    }

    @Test fun saysWhatChangesTomorrow() {
        val now = Spec(setOf("a", "b"), Week(Limits(60)))
        assertNull(pendingText(Plan(now)))
        assertEquals("Ends tonight", pendingText(change(now, Spec(setOf("a", "b")), wednesday)))
        assertEquals("From tomorrow: 2h", pendingText(change(now, Spec(setOf("a", "b"), Week(Limits(120))), wednesday)))
        assertEquals("Covers less from tomorrow", pendingText(change(now, Spec(setOf("a"), Week(Limits(60))), wednesday)))
    }

    @Test fun saysWhenABlockEnds() {
        fun text(week: Week) = blockedText(Plan(Spec(setOf("a"), week)), wednesday)
        assertEquals("Blocked until midnight", text(Week(Limits(60))))
        assertEquals("Blocked until Saturday", text(Week(Limits(0), Limits(60), setOf(6, 7))))
        assertEquals("Blocked every day", text(Week(Limits(0))))
    }

    @Test fun describesFocus() {
        assertEquals("3 apps and 1 website", coverText(setOf("a", "b", "c", "web:x.com")))
        assertEquals("1 website", coverText(setOf("web:x.com")))
        assertEquals("", coverText(setOf("part:reels")))
    }

    @Test fun describesStreaks() {
        fun streak(n: Int) = Streak((1..n).associate { wednesday - it to true }, wednesday)
        assertEquals("Start a streak", streakTitle(streak(0)))
        assertEquals("1 day in a row", streakTitle(streak(1)))
        assertEquals("within your goal. 1 more day to reach 3.", streakText(streak(2), 240))
        assertEquals("That's a milestone. Next: 14 days.", streakText(streak(7), 240))
    }

    @Test fun comparesWeeks() {
        fun hours(minutes: Long) = List(24) { if (it == 0) minutes * MINUTE_MS else 0 }
        fun text(before: Long, now: Long) = compareText(
            weekSummary((1L..7).associate { wednesday - it to hours(now) } + (8L..14).associate { wednesday - it to hours(before) }, wednesday)!!,
        )
        assertEquals("42m less a day than the week before", text(142, 100))
        assertEquals("1h more a day than the week before", text(40, 100))
        assertEquals("The same as the week before", text(100, 100))
        assertEquals(listOf("a", "a and b", "a, b and c", "a, b and 2 more"), (1..4).map { listText("abcd".take(it).map(Char::toString)) })
        assertEquals("16–22 December", weekRange(wednesday - 7))
        assertEquals("28 December–3 January", weekRange(LocalDate.of(2026, 12, 28).toEpochDay()))
    }

    @Test fun suggestsAppsForAGroup() {
        val apps = listOf(
            InstalledApp("com.instagram.android", "Instagram", -1),
            InstalledApp("com.example.chat", "New social app", ApplicationInfo.CATEGORY_SOCIAL),
            InstalledApp("com.whatsapp", "WhatsApp", ApplicationInfo.CATEGORY_SOCIAL),
            InstalledApp("com.google.android.gm", "Gmail", ApplicationInfo.CATEGORY_SOCIAL, system = true),
            InstalledApp("com.example.notes", "Notes", ApplicationInfo.CATEGORY_PRODUCTIVITY),
        )
        fun suggested(kind: String) = KINDS.first { it.name == kind }.suggest(apps)
        assertEquals(listOf("com.instagram.android", "com.example.chat"), suggested("Social"))
        assertEquals(listOf("com.whatsapp"), suggested("Messaging"))
        assertEquals(emptyList<String>(), suggested("Time wasters"))
    }

    @Test fun websitesNeverCountTwiceNextToABrowser() {
        val apps = listOf("com.instagram.android", "com.google.android.youtube")
        assertEquals(listOf("instagram.com", "youtube.com"), websitesFor(apps) { false })
        assertEquals(emptyList<String>(), websitesFor(apps + "com.android.chrome") { it == "com.android.chrome" })
    }
}
