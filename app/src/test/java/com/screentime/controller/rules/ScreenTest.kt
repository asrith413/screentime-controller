package com.screentime.controller.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenTest {
    private fun shown(window: AppWindow, learned: String? = null) = readAddress(window, learned)
    private fun at(window: AppWindow) = (shown(window) as Address.Page).address
    private val bar = Box(120, 130, 900, 230)

    @Test fun recognisesAddresses() {
        for ((text, address) in listOf(
            "instagram.com" to "instagram.com",
            "https://www.instagram.com/reels/abc" to "instagram.com/reels/abc",
            "m.youtube.com/shorts/xyz" to "m.youtube.com/shorts/xyz",
            "\u200Ereddit.com/r/all" to "reddit.com/r/all",
            "example.com. Search or enter address" to "example.com",
            "Example.CO.UK" to "example.co.uk",
            "shop.example.com:8080/cart" to "shop.example.com:8080/cart",
        )) assertEquals(address, addressOf(text))
    }

    @Test fun otherTextIsNotAnAddress() {
        for (text in listOf(null, "", "Search or type web address", "cats and dogs", "hello", "v1.2", "3.5", "10:42", "localhost:8080", "what is instagram.com"))
            assertNull(text, addressOf(text))
    }

    @Test fun matchesSitesAndSections() {
        assertTrue(isAt("m.youtube.com/watch?v=1", "youtube.com"))
        assertTrue(isAt("youtube.com", "youtube.com"))
        assertTrue(isAt("youtube.com/shorts/abc", "youtube.com/shorts"))
        assertTrue(isAt("instagram.com/reels/abc", "instagram.com/reel"))
        assertFalse(isAt("youtube.com/watch?v=1", "youtube.com/shorts"))
        assertFalse(isAt("notyoutube.com", "youtube.com"))
        assertFalse(isAt("youtube.com.example.net", "youtube.com"))
        assertFalse(isAt("example.com/?next=youtube.com", "youtube.com"))
    }

    @Test fun readsTheAddressBar() = assertEquals("instagram.com/explore", at(chrome("instagram.com/explore")))

    @Test fun typingAnAddressIsNotVisitingIt() = assertEquals(Address.None, shown(chrome("instagram.com", typing = true)))

    @Test fun searchWordsAreNotAPage() = assertEquals(Address.None, shown(chrome("cute dogs")))

    @Test fun aBarThatScrolledAwayIsHiddenNotGone() =
        assertEquals(Address.Hidden, shown(window("com.android.chrome", page())))

    @Test fun textInsideThePageIsIgnored() {
        val link = FakeNode(text = "instagram.com", box = Box(0, 270, 400, 320))
        assertEquals(Address.Hidden, shown(window("com.android.chrome", page(link))))
    }

    @Test fun readsFirefoxInBothItsVersions() {
        assertEquals("x.com", at(window("org.mozilla.firefox", FakeNode("org.mozilla.firefox:id/mozac_browser_toolbar_url_view", text = "x.com", box = bar), page())))
        assertEquals("x.com", at(window("org.mozilla.firefox", FakeNode("ADDRESSBAR_URL_BOX", text = "x.com. Search or enter address", box = bar), page())))
    }

    @Test fun findsTheBarOfAnUnknownBrowserAndRemembersIt() {
        fun other(text: String) = window(
            "com.mi.browser", FakeNode("com.mi.browser:id/title", text = text, box = Box(100, 2250, 900, 2350)), page(),
        )
        val found = shown(other("facebook.com")) as Address.Page
        assertEquals("title", found.barId)
        // Now that the name is known, a bar showing something else means no page is open.
        assertEquals(Address.None, shown(other("Search"), learned = "title"))
        assertEquals(Address.Hidden, shown(other("Search")))
    }

    @Test fun anAppWithoutAPageHasNoAddress() =
        assertEquals(Address.None, shown(window("com.example", FakeNode(text = "example.com", box = bar))))

    private val reels = PARTS.first { it.id == "reels" }
    private fun instagram(box: Box, visible: Boolean = true) =
        window("com.instagram.android", FakeNode("com.instagram.android:id/clips_viewer_view_pager", box = box, visible = visible))

    @Test fun reelsCountOnlyWhenTheyFillTheScreen() {
        assertTrue(isOpen(reels, instagram(Box(0, 0, 1080, 2250))))
        assertFalse(isOpen(reels, instagram(Box(0, 900, 1080, 1700))))
        assertFalse(isOpen(reels, instagram(PHONE, visible = false)))
        assertFalse(isOpen(reels, window("com.instagram.android", FakeNode("com.instagram.android:id/feed"))))
    }

    @Test fun facebookReelsAreRecognisedByLayout() {
        val part = PARTS.first { it.id == "fbreels" }
        val video = FakeNode(cls = "android.view.SurfaceView")
        val button = FakeNode(cls = "android.widget.Button", longClickable = true, inside = listOf(video))
        fun list(vararg nodes: FakeNode) = FakeNode(cls = "androidx.recyclerview.widget.RecyclerView", scrollable = true, inside = nodes.toList())
        assertTrue(isOpen(part, window("com.facebook.katana", list(button))))
        assertTrue(isOpen(part, window("com.facebook.katana", FakeNode(text = "Reels, tab 2 of 6", selected = true))))
        assertFalse(isOpen(part, window("com.facebook.katana", list(FakeNode(cls = "android.view.ViewGroup", inside = listOf(video))))))
        assertFalse(isOpen(part, window("com.facebook.katana", FakeNode(text = "Reels, tab 2 of 6"))))
    }

    @Test fun knowsWhatEachTargetIs() {
        assertEquals("youtube.com", webTarget("youtube.com").site)
        assertEquals("Reels", partTarget(reels).part?.name)
        assertTrue("com.instagram.android".isApp)
        assertFalse(webTarget("youtube.com").isApp)
        assertEquals(listOf("instagram.com", "x.com", "twitter.com"), sitesOf(listOf("com.instagram.android", "com.twitter.android")))
    }
}
