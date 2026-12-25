package com.screentime.controller.rules

val PHONE = Box(0, 0, 1080, 2400)
val PAGE = Box(0, 260, 1080, 2300)

/** A made-up view. */
class FakeNode(
    override val id: String? = null,
    override val cls: String? = "android.view.View",
    override val text: String? = null,
    override val box: Box = PHONE,
    override val visible: Boolean = true,
    override val focused: Boolean = false,
    override val selected: Boolean = false,
    override val scrollable: Boolean = false,
    override val longClickable: Boolean = false,
    private val inside: List<FakeNode> = emptyList(),
) : ScreenNode {
    override val children get() = inside.asSequence()
    override fun find(id: String): List<ScreenNode> = listOfNotNull(takeIf { it.id == id }) + inside.flatMap { it.find(id) }
}

fun window(pkg: String, vararg nodes: FakeNode, pip: Boolean = false) =
    AppWindow(pkg, PHONE, pip, FakeNode(inside = nodes.toList()))

fun page(vararg nodes: FakeNode) = FakeNode(cls = "android.webkit.WebView", box = PAGE, inside = nodes.toList())

fun chrome(address: String, typing: Boolean = false, bar: Box = Box(120, 130, 900, 230)) = window(
    "com.android.chrome",
    FakeNode("com.android.chrome:id/url_bar", "android.widget.EditText", address, bar, focused = typing), page(),
)
