package com.joebuildsthings.gamedeck.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.input.InputManager
import android.os.Build
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import com.joebuildsthings.gamedeck.CrashLog
import com.joebuildsthings.gamedeck.R
import com.joebuildsthings.gamedeck.ReticleView
import com.joebuildsthings.gamedeck.core.telemetry.DeviceMath
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs
import com.joebuildsthings.gamedeck.overlay.panel.PanelListener
import com.joebuildsthings.gamedeck.overlay.panel.PanelState
import com.joebuildsthings.gamedeck.overlay.panel.PanelView
import com.joebuildsthings.gamedeck.overlay.panel.TabView
import kotlin.math.roundToInt

/**
 * The only class that touches the window manager. The player can take the overlay permission away at
 * any moment, so every call survives a refusal. Main thread only.
 */
class OverlayWindows(private val context: Context, private val listener: PanelListener, private val onOpen: () -> Unit) {

    private val manager: WindowManager? = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private var tab: TabView? = null
    private var tabParams: LayoutParams? = null
    private var panel: PanelView? = null
    private var reticle: View? = null

    val isPanelOpen: Boolean get() = panel != null
    val isReticleOn: Boolean get() = reticle != null
    val screen: Rect get() = manager?.currentWindowMetrics?.bounds ?: Rect()
    val refreshHz: Int
        get() = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate?.roundToInt() ?: 0

    fun showTab() {
        if (tab != null) return
        val left = GameDeckPrefs.isHandleLeft(context)
        val params = params(LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN).apply {
            gravity = Gravity.TOP or (if (left) Gravity.LEFT else Gravity.RIGHT)
            y = clamp(GameDeckPrefs.handleY(context))
        }
        val view = TabView(context, left, object : TabView.Listener {
            override fun onOpen() = this@OverlayWindows.onOpen()
            override fun onDrag(dy: Int) = moveTab(dy)
            override fun onDragEnd() {
                tabParams?.let { GameDeckPrefs.saveHandleY(context, it.y) }
            }
        })
        if (add(view, params, "tab")) {
            tab = view
            tabParams = params
        }
    }

    /** True when the panel is on screen. */
    fun openPanel(state: PanelState): Boolean {
        if (panel != null) return true
        val left = GameDeckPrefs.isHandleLeft(context)
        val params = params(
            LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                LayoutParams.FLAG_NOT_TOUCH_MODAL or LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        ).apply {
            gravity = Gravity.CENTER_VERTICAL or (if (left) Gravity.LEFT else Gravity.RIGHT)
            x = (6 * density).toInt()
            windowAnimations = if (left) R.style.PanelFromLeft else R.style.PanelFromRight
        }
        val view = PanelView(context, listener).apply { show(state) }
        if (!add(view, params, "panel")) return false
        panel = view
        tab?.visibility = View.GONE
        return true
    }

    fun updatePanel(state: PanelState) {
        panel?.show(state)
    }

    fun closePanel() {
        panel?.let(::remove)
        panel = null
        tab?.visibility = View.VISIBLE
    }

    fun setReticle(on: Boolean) {
        if (!on) {
            reticle?.let(::remove)
            reticle = null
            return
        }
        if (reticle != null) return
        val size = (28 * density).toInt()
        val params = params(
            LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN
        ).apply {
            width = size
            height = size
            gravity = Gravity.CENTER
            // Android 12 drops touches under another app's opaque overlay, and the reticle sits
            // exactly where players tap, so its window stays at or under the system limit.
            alpha = DeviceMath.passThroughAlpha(maxObscuringOpacity())
        }
        val view = ReticleView(context)
        if (add(view, params, "reticle")) reticle = view
    }

    /** The screen turned: keep the tab where a thumb can reach it. */
    fun onScreenChanged() = moveTab(0)

    fun removeAll() {
        closePanel()
        setReticle(false)
        tab?.let(::remove)
        tab = null
        tabParams = null
    }

    private fun moveTab(dy: Int) {
        val view = tab ?: return
        val params = tabParams ?: return
        params.y = clamp(params.y + dy)
        try {
            manager?.updateViewLayout(view, params)
        } catch (e: RuntimeException) {
            Log.w(TAG, "The tab was already gone", e)
        }
    }

    private fun clamp(y: Int): Int {
        val screen = manager?.currentWindowMetrics?.bounds?.height() ?: context.resources.displayMetrics.heightPixels
        return DeviceMath.clampCoordinate(y, screen, (TabView.HEIGHT_DP * density).toInt())
    }

    private fun params(flags: Int) = LayoutParams(
        LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT
    ).apply {
        layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }

    private fun add(view: View, params: LayoutParams, name: String): Boolean = try {
        manager?.addView(view, params)
        manager != null
    } catch (e: RuntimeException) {
        // BadTokenException and SecurityException both mean Android refused the window.
        CrashLog.record(context, "Overlay.$name", e, notify = true)
        false
    }

    private fun remove(view: View) {
        try {
            manager?.removeView(view)
        } catch (e: RuntimeException) {
            Log.w(TAG, "The window was already gone", e)
        }
    }

    private fun maxObscuringOpacity(): Float =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(InputManager::class.java)?.maximumObscuringOpacityForTouch ?: 0.8f
        } else {
            1f
        }

    private companion object {
        const val TAG = "GameDeckWindows"
    }
}
