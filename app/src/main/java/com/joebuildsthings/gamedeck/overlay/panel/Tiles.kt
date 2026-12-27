package com.joebuildsthings.gamedeck.overlay.panel

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import com.joebuildsthings.gamedeck.core.frames.FpsReading
import kotlin.math.roundToInt

/** Solid colours, one per reading, so each is recognised before it is read. */
internal object Blocks {
    const val INK = 0xFF14110F.toInt()
    const val BUTTON = 0xFF322B27.toInt()
    const val WHITE = 0xFFFFFFFF.toInt()
    const val FPS = 0xFFB7F34A.toInt()
    const val FPS_LOW = 0xFFFFB020.toInt()
    const val HEAT = 0xFFFF9A3D.toInt()
    const val HEAT_PALE = 0xFFFFE0C2.toInt()
    const val HOT = 0xFFFF6A4D.toInt()
    const val HOT_PALE = 0xFFFFC9B8.toInt()
    const val BATTERY = 0xFFFFD21F.toInt()
    const val BATTERY_PALE = 0xFFFFF2B0.toInt()
    const val MEMORY = 0xFFFF6FB5.toInt()
    const val MEMORY_PALE = 0xFFFFD3EA.toInt()
    const val CLOCK = 0xFF3CC4FF.toInt()
    const val CLOCK_PALE = 0xFFC9EEFF.toInt()
    const val FOCUS = 0xFFB79BFF.toInt()
}

/** What every tile shares. Nothing here allocates while drawing. */
internal abstract class Tile(context: Context, font: Typeface) : View(context) {
    protected val dp: Float = resources.displayMetrics.density
    protected val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    protected val text = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = font
        color = Blocks.INK
    }

    protected fun drawIcon(canvas: Canvas, icon: android.graphics.Path, x: Float, y: Float, color: Int) {
        fill.color = color
        canvas.save()
        canvas.translate(x, y)
        canvas.drawPath(icon, fill)
        canvas.restore()
    }
}

/** The big number, its slowest one percent, and one bar for each of the last seconds. */
@SuppressLint("ViewConstructor")
internal class FpsTile(context: Context, font: Typeface) : Tile(context, font) {
    private var allowed = false
    private var number = ""
    private var low = ""
    private var slow = false
    private val bars = FloatArray(PanelState.HISTORY)
    private var barCount = 0

    fun show(allowed: Boolean, reading: FpsReading?, history: List<Float>) {
        this.allowed = allowed
        number = reading?.fps?.roundToInt()?.toString().orEmpty()
        low = reading?.lowFps?.takeIf { it > 0f }?.let { "low ${it.roundToInt()}" }.orEmpty()
        slow = reading != null && PanelRules.isFpsLow(reading.fps, history)
        barCount = minOf(history.size, bars.size)
        for (i in 0 until barCount) bars[i] = PanelRules.bar(history[history.size - barCount + i], history)
        isClickable = !allowed
        contentDescription = when {
            !allowed -> "Set up FPS"
            number.isEmpty() -> "FPS not available"
            else -> "$number frames per second"
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val radius = PanelLayout.TILE_RADIUS * dp
        fill.color = if (slow) Blocks.FPS_LOW else Blocks.FPS
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, fill)
        if (!allowed || number.isEmpty()) {
            text.textSize = 26 * dp
            canvas.drawText(if (allowed) "No FPS" else "Set up", 11 * dp, 36 * dp, text)
            canvas.drawText(if (allowed) "here" else "FPS", 11 * dp, 64 * dp, text)
            return
        }
        text.textSize = (if (number.length > 2) 58 else 74) * dp
        canvas.drawText(number, 8 * dp, 66 * dp, text)
        text.textSize = 12 * dp
        canvas.drawText("FPS", 12 * dp, 86 * dp, text)
        canvas.drawText(low, width - 12 * dp - text.measureText(low), 86 * dp, text)

        val step = (width - 22 * dp) / PanelState.HISTORY
        val bottom = height - 9 * dp
        fill.color = Blocks.INK
        for (i in 0 until barCount) {
            val left = 11 * dp + (PanelState.HISTORY - barCount + i) * step
            val tall = maxOf(bars[i] * 32 * dp, 2 * dp)
            fill.alpha = if (i >= barCount - 3) 255 else 150
            canvas.drawRoundRect(left, bottom - tall, left + step * 0.66f, bottom, step / 3, step / 3, fill)
        }
        fill.alpha = 255
    }
}

/** One reading. The strong colour fills the tile up to its value. */
@SuppressLint("ViewConstructor")
internal class ReadingTile(context: Context, font: Typeface, icon: PanelIcon) : Tile(context, font) {
    private val shape = icon.path(18 * dp)
    private var value = ""
    private var unit = ""
    private var level = 0f
    private var strong = Blocks.CLOCK
    private var pale = Blocks.CLOCK_PALE

    fun show(name: String, value: String?, unit: String, level: Float, strong: Int, pale: Int) {
        this.value = value ?: "N/A"
        this.unit = if (value == null) "" else unit
        this.level = if (value == null) 0f else level.coerceIn(0f, 1f)
        this.strong = strong
        this.pale = pale
        contentDescription = "$name ${this.value}${this.unit}"
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val radius = PanelLayout.TILE_RADIUS * dp
        val w = width.toFloat()
        val h = height.toFloat()
        fill.color = pale
        canvas.drawRoundRect(0f, 0f, w, h, radius, radius, fill)
        if (level > 0f) {
            canvas.save()
            canvas.clipRect(0f, h * (1 - level), w, h)
            fill.color = strong
            canvas.drawRoundRect(0f, 0f, w, h, radius, radius, fill)
            canvas.restore()
        }
        drawIcon(canvas, shape, w - 26 * dp, 8 * dp, Blocks.INK)
        val base = h - 11 * dp
        text.textSize = 24 * dp
        canvas.drawText(value, 8 * dp, base, text)
        val end = 8 * dp + text.measureText(value) + dp
        text.textSize = (if (unit.length > 1) 9 else 14) * dp
        canvas.drawText(unit, end, base, text)
    }
}

/** A tool. Lit in its own colour while on. */
@SuppressLint("ViewConstructor")
internal class ToolButton(
    context: Context,
    font: Typeface,
    icon: PanelIcon,
    private val name: String,
    private val lit: Int
) : Tile(context, font) {
    private val shape = icon.path(22 * dp)
    private var on = false
    private var label: String? = null

    init {
        isClickable = true
        contentDescription = name
    }

    fun show(on: Boolean, label: String? = null) {
        if (on == this.on && label == this.label) return
        this.on = on
        this.label = label
        contentDescription = when {
            label != null -> "$name $label"
            on -> "$name on"
            else -> name
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        // The view covers half of each gap as touch area; the visible block sits inside it.
        val inset = PanelLayout.GAP / 2 * dp
        val radius = PanelLayout.TILE_RADIUS * dp
        fill.color = if (on) lit else Blocks.BUTTON
        canvas.drawRoundRect(inset, inset, width - inset, height - inset, radius, radius, fill)
        val ink = if (on) Blocks.INK else Blocks.WHITE
        val time = label
        if (time == null) {
            drawIcon(canvas, shape, width / 2f - 11 * dp, height / 2f - 11 * dp, ink)
        } else {
            text.color = ink
            text.textSize = (if (time.length > 5) 10 else 13) * dp
            canvas.drawText(time, (width - text.measureText(time)) / 2, height / 2f + 5 * dp, text)
        }
    }
}
