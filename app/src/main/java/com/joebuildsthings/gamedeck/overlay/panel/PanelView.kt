package com.joebuildsthings.gamedeck.overlay.panel

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import com.joebuildsthings.gamedeck.R
import com.joebuildsthings.gamedeck.core.detect.PlayTime
import com.joebuildsthings.gamedeck.core.telemetry.DeviceMath
import kotlin.math.roundToInt

/**
 * The in game panel, built from a few plain Views that draw themselves with Canvas. No Compose, no
 * GPU context: it costs the game one small buffer and a redraw of the numbers that changed.
 */
@SuppressLint("ViewConstructor")
class PanelView(context: Context, private val listener: PanelListener) : ViewGroup(context) {

    private val dp = resources.displayMetrics.density
    private val font = resources.getFont(R.font.rubik_extrabold)

    private val fps = FpsTile(context, font)
    private val heat = ReadingTile(context, font, PanelIcon.HEAT)
    private val battery = ReadingTile(context, font, PanelIcon.BATTERY)
    private val memory = ReadingTile(context, font, PanelIcon.MEMORY)
    private val clock = ReadingTile(context, font, PanelIcon.CLOCK)
    private val readings = listOf(heat, battery, memory, clock)

    private val focus = ToolButton(context, font, PanelIcon.MOON, "Do not disturb", Blocks.FOCUS)
    private val brightness = ToolButton(context, font, PanelIcon.SUN, "Hold brightness", Blocks.BATTERY)
    private val reticle = ToolButton(context, font, PanelIcon.CROSSHAIR, "Reticle", Blocks.CLOCK)
    private val timer = ToolButton(context, font, PanelIcon.TIMER, "Timer", Blocks.MEMORY)
    private val settings = ToolButton(context, font, PanelIcon.SLIDERS, "Game settings", Blocks.FPS)
    private val close = ToolButton(context, font, PanelIcon.CLOSE, "Close. Hold to hide for this game", Blocks.HOT)
    private val buttons = listOf(focus, brightness, reticle, timer, settings, close)

    private var shown: PanelState? = null

    init {
        background = GradientDrawable().apply {
            setColor(Blocks.INK)
            cornerRadius = PanelLayout.PANEL_RADIUS * dp
        }
        addView(fps)
        readings.forEach(::addView)
        buttons.forEach(::addView)
        fps.setOnClickListener { listener.onSetUpFps() }
        focus.setOnClickListener { listener.onToggleFocus() }
        brightness.setOnClickListener { listener.onToggleBrightness() }
        reticle.setOnClickListener { listener.onToggleReticle() }
        timer.setOnClickListener { listener.onToggleTimer() }
        timer.setOnLongClickListener { listener.onResetTimer(); true }
        settings.setOnClickListener { listener.onGameSettings() }
        close.setOnClickListener { listener.onClose() }
        close.setOnLongClickListener { listener.onHideForGame(); true }
        show(PanelState())
    }

    /** Shows [state]. Cheap when nothing changed. Main thread only. */
    fun show(state: PanelState) {
        val old = shown
        shown = state
        if (old == null || old.fpsAllowed != state.fpsAllowed || old.fps != state.fps || old.fpsHistory != state.fpsHistory) {
            fps.show(state.fpsAllowed, state.fps, state.fpsHistory)
        }
        if (old == null || old.device != state.device) {
            val d = state.device
            val hot = PanelRules.isHot(d.batteryTempC)
            heat.show(
                "Heat", d.batteryTempC.takeIf { it > 0f }?.roundToInt()?.toString(), "°", DeviceMath.heatFraction(d.batteryTempC),
                if (hot) Blocks.HOT else Blocks.HEAT, if (hot) Blocks.HOT_PALE else Blocks.HEAT_PALE
            )
            battery.show("Battery", "${d.batteryPercent}", "%", d.batteryPercent / 100f, Blocks.BATTERY, Blocks.BATTERY_PALE)
            memory.show("Memory", d.ramPercent?.toString(), "%", (d.ramPercent ?: 0) / 100f, Blocks.MEMORY, Blocks.MEMORY_PALE)
            clock.show("Clock", d.cpuMhz?.takeIf { it >= 100 }?.let(PanelRules::ghz), "GHz", (d.cpuClockPercent ?: 0) / 100f, Blocks.CLOCK, Blocks.CLOCK_PALE)
        }
        focus.show(state.focus)
        brightness.show(state.brightnessLock)
        reticle.show(state.reticle)
        timer.show(state.timerMs != null, state.timerMs?.let(PlayTime::clock))
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        size(fps, PanelLayout.fps)
        readings.forEachIndexed { i, v -> size(v, PanelLayout.reading(i)) }
        buttons.forEachIndexed { i, v -> size(v, PanelLayout.button(i)) }
        setMeasuredDimension(px(PanelLayout.WIDTH), px(PanelLayout.HEIGHT))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        put(fps, PanelLayout.fps)
        readings.forEachIndexed { i, v -> put(v, PanelLayout.reading(i)) }
        buttons.forEachIndexed { i, v -> put(v, PanelLayout.button(i)) }
    }

    /** A tap on the game closes the panel. The game receives that tap as well. */
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) listener.onClose()
        return true
    }

    private fun size(view: View, box: PanelLayout.Box) =
        view.measure(exactly(px(box.right) - px(box.left)), exactly(px(box.bottom) - px(box.top)))

    private fun put(view: View, box: PanelLayout.Box) = view.layout(px(box.left), px(box.top), px(box.right), px(box.bottom))
    private fun exactly(size: Int) = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY)
    private fun px(value: Float) = (value * dp).roundToInt()
}
