package com.joebuildsthings.gamedeck.overlay.panel

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import com.joebuildsthings.gamedeck.core.detect.PlayTime
import com.joebuildsthings.gamedeck.core.tune.GameTune
import com.joebuildsthings.gamedeck.ui.icons.Icon
import kotlin.math.roundToInt

/**
 * The in game panel, built from a few plain Views that draw themselves with Canvas. No Compose, no
 * GPU context: it costs the game one small buffer and a redraw of the part that changed.
 */
@SuppressLint("ViewConstructor")
class PanelView(context: Context, private val listener: PanelListener) : ViewGroup(context) {

    private val dp = resources.displayMetrics.let { it.density * PanelLayout.scale(it.heightPixels / it.density) }
    private val kit = Kit(context, dp)

    private val rail = listOf(
        RailButton(context, kit, Icon.GAUGE, "Performance"),
        RailButton(context, kit, Icon.IMAGE, "Graphics"),
        RailButton(context, kit, Icon.WRENCH, "Tools"),
        RailButton(context, kit, Icon.HISTORY, "History")
    )
    private val header = HeaderPart(context, kit)

    private val focusTile = ShieldButton(context, kit, Icon.MOON, "DND")
    private val boostTile = ShieldButton(context, kit, Icon.BOLT, "Boost")
    private val reticleTile = ShieldButton(context, kit, Icon.CROSSHAIR, "Crosshair")
    private val timerTile = ShieldButton(context, kit, Icon.TIMER, "Timer")
    private val tiles = listOf(focusTile, boostTile, reticleTile, timerTile)
    private val maxFps = fpsChoice()
    private val live = LivePart(context, kit)
    private val brightness = RowPart(context, kit, "Lock brightness")

    private val resolution = ChoicePart(context, kit, "Resolution", GameTune.RESOLUTIONS.map { "$it%" }) {
        tune { copy(resolution = GameTune.RESOLUTIONS[it]) }
    }
    private val maxFpsAlone = fpsChoice()
    private val facts = FactsPart(context, kit)

    private val focusRow = RowPart(context, kit, "Do Not Disturb")
    private val brightnessRow = RowPart(context, kit, "Lock brightness")
    private val reticleRow = RowPart(context, kit, "Crosshair")
    private val timerRow = RowPart(context, kit, "Timer")
    private val openRow = RowPart(context, kit, "Open GameDeck", isAction = true)
    private val hideRow = RowPart(context, kit, "Hide for this game", isAction = true)
    private val rows = listOf(focusRow, brightnessRow, reticleRow, timerRow, openRow, hideRow)

    private val history = HistoryPart(context, kit)

    private val boxes = LinkedHashMap<View, PanelLayout.Box>()
    private val pages: List<List<View>> = listOf(
        tiles + listOf(maxFps, live, brightness),
        listOf(resolution, maxFpsAlone, facts),
        rows,
        listOf(history)
    )
    private var page = 0
    private var shown: PanelState? = null

    init {
        background = Shell(dp)
        rail.forEachIndexed { i, view ->
            boxes[view] = PanelLayout.rail(i)
            view.setOnClickListener { open(i) }
        }
        boxes[header] = PanelLayout.header
        tiles.forEachIndexed { i, view -> boxes[view] = PanelLayout.tile(i) }
        boxes[maxFps] = PanelLayout.maxFps
        boxes[live] = PanelLayout.live
        boxes[brightness] = PanelLayout.bottomRow
        boxes[resolution] = PanelLayout.resolution
        boxes[maxFpsAlone] = PanelLayout.maxFpsAlone
        boxes[facts] = PanelLayout.facts
        rows.forEachIndexed { i, view -> boxes[view] = PanelLayout.row(i) }
        boxes[history] = PanelLayout.history
        boxes.keys.forEach(::addView)

        for (view in listOf(focusTile, focusRow)) view.setOnClickListener { listener.onToggleFocus() }
        for (view in listOf(brightness, brightnessRow)) view.setOnClickListener { listener.onToggleBrightness() }
        for (view in listOf(reticleTile, reticleRow)) view.setOnClickListener { listener.onToggleReticle() }
        for (view in listOf(timerTile, timerRow)) {
            view.setOnClickListener { listener.onToggleTimer() }
            view.setOnLongClickListener { listener.onResetTimer(); true }
        }
        boostTile.setOnClickListener { listener.onToggleBoost() }
        live.setOnClickListener { listener.onSetUpFps() }
        openRow.setOnClickListener { listener.onOpenApp() }
        hideRow.setOnClickListener { listener.onHideForGame() }
        open(0)
    }

    private fun fpsChoice() = ChoicePart(context, kit, "Max FPS", GameTune.FRAME_CAPS.map { if (it == GameTune.NO_CAP) "Default" else "$it" }) {
        tune { copy(frameCap = GameTune.FRAME_CAPS[it]) }
    }

    private fun tune(change: GameTune.() -> GameTune) {
        shown?.let { listener.onTune(it.tune.change()) }
    }

    private fun open(index: Int) {
        page = index
        rail.forEachIndexed { i, view -> view.show(i == index) }
        pages.forEachIndexed { i, views -> views.forEach { it.visibility = if (i == index) View.VISIBLE else View.GONE } }
        shown?.let(::show)
    }

    /** Shows [state]. Only the open page is touched, and each part redraws only when it changed. */
    fun show(state: PanelState) {
        shown = state
        val mood = if (PanelRules.isHot(state.device.batteryTempC)) Mood.HOT else Mood.COOL
        boxes.keys.forEach { (it as Part).mood = mood }
        header.show(state.name, state.clock, state.device.batteryPercent)
        val cap = GameTune.FRAME_CAPS.indexOf(state.tune.frameCap)
        val timer = state.timerMs?.let(PlayTime::clock)
        when (page) {
            0 -> {
                focusTile.show(state.focus)
                val freed = state.boost.freedMb?.takeIf { state.boost.on && it > 0 }
                boostTile.show(state.boost.on, if (state.boost.cpuHeld) "CPU max" else if (freed != null) "+$freed MB" else "Boost", state.boost.busy)
                reticleTile.show(state.reticle)
                timerTile.show(timer != null, timer ?: "Timer")
                maxFps.show(cap, state.tuneAccess)
                live.show(state.fpsAllowed, state.fps, state.device)
                brightness.show(state.brightnessLock)
            }
            1 -> {
                resolution.show(GameTune.RESOLUTIONS.indexOf(state.tune.resolution), state.tuneAccess)
                maxFpsAlone.show(cap, state.tuneAccess)
                facts.show(
                    listOf(
                        "Render size" to PanelRules.size(state.screenWidth, state.screenHeight, state.tune.resolution),
                        "Display" to "${state.refreshHz} Hz",
                        "CPU clock" to (state.device.cpuMhz?.takeIf { it >= 100 }?.let { "${PanelRules.ghz(it)} GHz" } ?: "N/A")
                    )
                )
            }
            2 -> {
                focusRow.show(state.focus)
                brightnessRow.show(state.brightnessLock)
                reticleRow.show(state.reticle)
                timerRow.show(timer != null, timer.orEmpty())
            }
            else -> history.show(state.played)
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        boxes.forEach { (view, box) -> view.measure(exactly(px(box.right) - px(box.left)), exactly(px(box.bottom) - px(box.top))) }
        setMeasuredDimension(px(PanelLayout.WIDTH), px(PanelLayout.HEIGHT))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) =
        boxes.forEach { (view, box) -> view.layout(px(box.left), px(box.top), px(box.right), px(box.bottom)) }

    /** A tap on the game closes the panel. The game receives that tap as well. */
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) listener.onClose()
        return true
    }

    private fun exactly(size: Int) = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY)
    private fun px(value: Float) = (value * dp).roundToInt()

    /** The grey body with its two lit corners. */
    private class Shell(private val dp: Float) : Drawable() {
        private val body = Path()
        private val corners = Path()
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        override fun onBoundsChange(bounds: Rect) {
            val e = dp
            val w = bounds.width() - e
            val h = bounds.height() - e
            val cut = PanelLayout.CUT * dp
            body.reset()
            body.moveTo(cut, e)
            body.lineTo(w, e)
            body.lineTo(w, h - cut)
            body.lineTo(w - cut, h)
            body.lineTo(e, h)
            body.lineTo(e, cut)
            body.close()
            corners.reset()
            corners.moveTo(e, 54 * dp)
            corners.lineTo(e, cut)
            corners.lineTo(cut, e)
            corners.lineTo(82 * dp, e)
            corners.moveTo(w, h - 56 * dp)
            corners.lineTo(w, h - cut)
            corners.lineTo(w - cut, h)
            corners.lineTo(w - 80 * dp, h)
            fill.color = Shade.SHELL
        }

        override fun draw(canvas: Canvas) {
            canvas.drawPath(body, fill)
            line.color = Shade.LINE
            line.strokeWidth = dp
            canvas.drawPath(body, line)
            canvas.drawLine(PanelLayout.RAIL * dp, 24 * dp, PanelLayout.RAIL * dp, 328 * dp, line)
            line.color = 0xFFE4E6E8.toInt()
            line.strokeWidth = 1.6f * dp
            canvas.drawPath(corners, line)
        }

        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(filter: ColorFilter?) = Unit

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
