package com.screentime.controller.service

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.graphics.Rect
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowInsets
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.screentime.controller.ui.GuardTheme
import com.screentime.controller.ui.NOTE_MS

/** A window drawn over whatever is limited: the whole screen for an app, or just the page of a website. */
class OverlayWindow(private val service: AccessibilityService, private val onBack: () -> Unit) {
    private val windows = service.getSystemService(WindowManager::class.java)
    private val audio = service.getSystemService(AudioManager::class.java)
    // Asks the covered app to pause its sound while the overlay is up.
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
        .setOnAudioFocusChangeListener { }
        .build()

    private var cover: Pane? = null
    private var note: Pane? = null

    /** What is being covered, or null when nothing is shown. */
    var target: String? = null
        private set

    fun show(target: String, area: Rect? = null, content: @Composable () -> Unit) {
        hide()
        hideNote()
        cover = Pane(if (area == null) fullScreen() else over(area)) { GuardTheme(content = content) }
        this.target = target
        audio.requestAudioFocus(focus)
    }

    fun hide() {
        val shown = cover ?: return
        shown.close()
        audio.abandonAudioFocusRequest(focus)
        cover = null
        target = null
    }

    /**
     * Shows [content] at the top of the screen for a moment, while touches keep going to the app below. This is not a
     * toast because Android silently drops those from background apps that may not send notifications.
     */
    fun note(content: @Composable () -> Unit) {
        hideNote()
        val shown = Pane(atTop()) { GuardTheme(seeThrough = true, content = content) }
        note = shown
        shown.root.postDelayed({ if (note === shown) hideNote() }, NOTE_MS)
    }

    fun hideNote() {
        note?.close()
        note = null
    }

    private fun atTop() = LayoutParams(
        LayoutParams.WRAP_CONTENT,
        LayoutParams.WRAP_CONTENT,
        LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE or LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        fitInsetsTypes = WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
    }

    private fun fullScreen() = layoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)

    /** Touches outside [area], the Back button and the keyboard stay with the app, so a browser's own bar keeps working. */
    private fun over(area: Rect) = layoutParams(area.width(), area.height()).apply {
        flags = flags or LayoutParams.FLAG_NOT_FOCUSABLE
        gravity = Gravity.TOP or Gravity.LEFT
        x = area.left
        y = area.top
    }

    private fun layoutParams(width: Int, height: Int) = LayoutParams(
        width,
        height,
        LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.OPAQUE,
    ).apply {
        layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        fitInsetsTypes = 0
    }

    /** A window showing [content] from the moment it is made until it is closed. */
    private inner class Pane(params: LayoutParams, content: @Composable () -> Unit) {
        private val owner = Owner()
        val root = object : FrameLayout(service) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
                if (event.action == KeyEvent.ACTION_UP) onBack()
                return true
            }
        }

        init {
            root.setViewTreeLifecycleOwner(owner)
            root.setViewTreeSavedStateRegistryOwner(owner)
            root.addView(ComposeView(service).apply { setContent(content) })
            windows.addView(root, params)
            owner.registry.currentState = Lifecycle.State.RESUMED
        }

        fun close() {
            owner.registry.currentState = Lifecycle.State.DESTROYED
            windows.removeViewImmediate(root)
        }
    }

    private class Owner : LifecycleOwner, SavedStateRegistryOwner {
        val registry = LifecycleRegistry(this)
        private val saved = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry get() = saved.savedStateRegistry

        init {
            saved.performRestore(null)
        }
    }
}
