package com.screentime.controller.service

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.screentime.controller.rules.Box
import com.screentime.controller.rules.ScreenNode

fun Rect.toBox() = Box(left, top, right, bottom)

/** A view on the real screen. */
class RealNode(private val info: AccessibilityNodeInfo) : ScreenNode {
    override val id get() = info.viewIdResourceName
    override val cls get() = info.className?.toString()
    override val text
        get() = (info.text?.takeUnless { it.isEmpty() || info.isShowingHintText } ?: info.contentDescription)?.toString()
    override val visible get() = info.isVisibleToUser
    override val focused get() = info.isFocused
    override val selected get() = info.isSelected
    override val scrollable get() = info.isScrollable
    override val longClickable get() = info.isLongClickable
    override val box get() = Rect().also(info::getBoundsInScreen).toBox()
    override val children
        get() = (0 until info.childCount).asSequence().mapNotNull { info.getChild(it)?.let(::RealNode) }

    override fun find(id: String) = info.findAccessibilityNodeInfosByViewId(id).map(::RealNode)
}
