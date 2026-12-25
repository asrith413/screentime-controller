package com.screentime.controller.rules

data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top

    fun covers(other: Box, width: Float, height: Float) =
        this.width >= other.width * width && this.height >= other.height * height
}

/** The few facts about a view that limits need. Tests use made-up ones, so the rules can be checked without a phone. */
interface ScreenNode {
    /** The name its app gave this view, such as "com.example:id/url_bar". */
    val id: String?
    val cls: String?
    /** What it shows, or else its spoken description. */
    val text: String?
    val visible: Boolean
    val focused: Boolean
    val selected: Boolean
    val scrollable: Boolean
    val longClickable: Boolean
    val box: Box
    val children: Sequence<ScreenNode>
    fun find(id: String): List<ScreenNode>
}

/** An app's window. [pip] is true for a small floating video. */
class AppWindow(val pkg: String, val box: Box, val pip: Boolean, val root: ScreenNode)

sealed interface Address {
    /** The page that is open. [bar] is where the address bar is and [barId] its name, if it has one. */
    data class Page(val address: String, val bar: Box, val barId: String?) : Address
    /** No page is open: a new tab, the list of tabs, search results, or someone typing an address. */
    data object None : Address
    /** A page is open, but its address bar has scrolled away. */
    data object Hidden : Address
}

/** Names browsers give their address bar. Other browsers are recognised by what the bar shows. */
private val BAR_IDS = setOf(
    "url_bar", "url_bar_title", "mozac_browser_toolbar_url_view", "ADDRESSBAR_URL_BOX", "location_bar_edit_text",
    "url_field", "omnibarTextInput", "addressbarEdit", "address_bar_edit_text", "bro_omnibar_address_title_text",
    "bro_omnibox_collapsed_title", "display_url",
)
private const val MOST_NODES = 500

/**
 * Finds the address in a browser window without ever looking inside the page itself.
 * [learned] is the bar's name from an earlier look, for browsers that are not in [BAR_IDS].
 */
fun readAddress(window: AppWindow, learned: String? = null): Address {
    var pageShown = false
    var bar: ScreenNode? = null
    var barWithoutAddress = false
    val queue = ArrayDeque(listOf(window.root))
    var looked = 0
    while (queue.isNotEmpty() && looked++ < MOST_NODES) {
        val node = queue.removeFirst()
        if (!node.visible) continue
        if (node.cls.orEmpty().endsWith("WebView")) {
            pageShown = true
            continue
        }
        val name = node.id?.substringAfterLast('/')
        val address = if (node.focused) null else addressOf(node.text)
        if (name in BAR_IDS) return address?.let { Address.Page(it, node.box, name) } ?: Address.None
        if (bar == null && address != null && node.isNearEdge(window.box)) bar = node
        if (name != null && name == learned) barWithoutAddress = true
        queue += node.children
    }
    val address = addressOf(bar?.text)
    return when {
        !pageShown -> Address.None
        bar != null && address != null -> Address.Page(address, bar.box, bar.id?.substringAfterLast('/'))
        barWithoutAddress -> Address.None
        else -> Address.Hidden
    }
}

private fun ScreenNode.isNearEdge(window: Box) =
    box.bottom <= window.top + window.height / 5 || box.top >= window.bottom - window.height / 5

private val HOST = Regex("""([\p{L}\p{N}-]+\.)+(\p{L}{2,}|xn--[\p{L}\p{N}-]+)""")

/** The address in [text] without "https://" and "www.", or null if the text is something else. */
fun addressOf(text: String?): String? {
    // Firefox describes its bar as "example.com. Search or enter address".
    val shown = text.orEmpty().filter { it.category != CharCategory.FORMAT }.trim().lowercase().substringBefore(". ")
    val address = shown.substringAfter("://").removePrefix("www.")
    return address.takeIf { ' ' !in it && HOST.matches(it.takeWhile { c -> c !in "/?#:" }) }
}

/** Whether [address] is on [place], a site such as "youtube.com" or a section such as "youtube.com/shorts". */
fun isAt(address: String, place: String): Boolean {
    val host = address.takeWhile { it !in "/?#:" }
    val site = place.substringBefore('/')
    return (host == site || host.endsWith(".$site")) &&
        address.substringAfter('/', "").startsWith(place.substringAfter('/', ""))
}

/** Whether a short-video section fills the screen. A small preview in a feed does not count. */
fun isOpen(part: Part, window: AppWindow): Boolean =
    if (part.viewIds.isEmpty()) isFacebookReel(window)
    else part.viewIds.any { id ->
        window.root.find("${window.pkg}:id/$id").any { it.visible && it.box.covers(window.box, 0.8f, 0.5f) }
    }

private val REEL_LABELS = setOf("FbShortsComposerAttachmentComponentSpec_STICKER", "FbShortsComposerAttachmentComponentSpec_GIF")

/** Facebook names nothing, but a reel is a full-screen list holding a full-screen button that holds a full-screen video. */
private fun isFacebookReel(window: AppWindow): Boolean {
    val steps = listOf<(ScreenNode) -> Boolean>(
        { it.cls.orEmpty().endsWith("RecyclerView") && it.scrollable },
        { it.cls.orEmpty().endsWith("Button") && it.longClickable },
        { it.cls.orEmpty().endsWith("SurfaceView") },
    )
    var looked = 0
    fun search(node: ScreenNode, step: Int): Boolean {
        if (looked++ > MOST_NODES || !node.visible) return false
        val text = node.text.orEmpty()
        if (text in REEL_LABELS || (node.selected && text.startsWith("Reels,"))) return true
        val next = if (steps[step](node) && node.box.covers(window.box, 0.9f, 0.75f)) step + 1 else step
        return next == steps.size || node.children.any { search(it, next) }
    }
    return search(window.root, 0)
}
