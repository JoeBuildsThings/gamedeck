package com.joebuildsthings.gamedeck.overlay.panel

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import com.joebuildsthings.gamedeck.R
import com.joebuildsthings.gamedeck.core.frames.FpsReading
import com.joebuildsthings.gamedeck.core.telemetry.DeviceMath
import com.joebuildsthings.gamedeck.core.telemetry.DeviceReading
import com.joebuildsthings.gamedeck.ui.icons.Icon
import kotlin.math.roundToInt

/** Greys for everything that rests, and one light for whatever is switched on. */
internal object Shade {
    /** One flat, opaque grey: a gradient here was a third of the open panel's whole cost. */
    const val SHELL = 0xFF232426.toInt()
    const val LINE = 0xFF47494C.toInt()
    const val WELL = 0xFF151617.toInt()
    const val REST = 0xFF3A3C3F.toInt()
    const val WORD = 0xFFB4B7BA.toInt()
    const val WHITE = 0xFFFFFFFF.toInt()
    const val INK = 0xFF041016.toInt()
    const val METER = 0xFFD6D8DA.toInt()
    const val METER_LOW = 0xFF77797C.toInt()
    const val STUTTER = 0xFFFFC23A.toInt()
}

/** The light of everything that is on: cool normally, warm once the phone is too hot. */
internal class Mood(val light: Int, val deep: Int) {
    companion object {
        val COOL = Mood(0xFF2AD6FF.toInt(), 0xFF0B6E9E.toInt())
        val HOT = Mood(0xFFFF7A2E.toInt(), 0xFFC22A10.toInt())
    }
}

/** Fonts and the scale, shared by every part of one panel. */
internal class Kit(context: Context, val dp: Float) {
    val words: Typeface = context.resources.getFont(R.font.barlow_medium)
    val strong: Typeface = context.resources.getFont(R.font.barlow_semibold)
    val digits: Typeface = context.resources.getFont(R.font.digits_semibold)
    val bigDigits: Typeface = context.resources.getFont(R.font.digits_bold)
}

/** What every part shares. Nothing here allocates while drawing. */
@SuppressLint("ViewConstructor")
internal abstract class Part(context: Context, protected val kit: Kit) : View(context) {
    protected val dp = kit.dp
    protected val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    protected val lit = Paint(Paint.ANTI_ALIAS_FLAG)
    protected val ink = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    var mood: Mood = Mood.COOL
        set(value) {
            if (field === value) return
            field = value
            shade()
            invalidate()
        }

    /** The gradient of a part that is on. Rebuilt only when the size or the mood changes. */
    protected open fun shade() {
        lit.shader = LinearGradient(0f, 0f, 0f, height.toFloat().coerceAtLeast(1f), mood.light, mood.deep, Shader.TileMode.CLAMP)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = shade()

    protected fun word(canvas: Canvas, text: String, x: Float, y: Float, size: Float, color: Int, face: Typeface = kit.words, align: Paint.Align = Paint.Align.LEFT) {
        ink.typeface = face
        ink.textSize = size * dp
        ink.color = color
        ink.textAlign = align
        canvas.drawText(text, x * dp, y * dp, ink)
    }

    protected fun widthOf(text: String, size: Float, face: Typeface): Float {
        ink.typeface = face
        ink.textSize = size * dp
        return ink.measureText(text) / dp
    }

    protected fun shape(canvas: Canvas, path: Path, x: Float, y: Float, color: Int) {
        fill.color = color
        canvas.save()
        canvas.translate(x * dp, y * dp)
        canvas.drawPath(path, fill)
        canvas.restore()
    }
}

/** A part that is on or off, and moves between the two so the change is seen. */
@SuppressLint("ViewConstructor")
internal abstract class Switchable(context: Context, kit: Kit) : Part(context, kit) {
    protected var level = 0f
        private set
    private var on = false
    private var busy = false
    private var motion: ValueAnimator? = null

    protected fun turn(on: Boolean, busy: Boolean = false) {
        if (on == this.on && busy == this.busy) return
        this.on = on
        this.busy = busy
        motion?.cancel()
        if (!isAttachedToWindow) {
            level = if (on) 1f else 0f
            return invalidate()
        }
        motion = (if (busy) ValueAnimator.ofFloat(0.15f, 1f) else ValueAnimator.ofFloat(level, if (on) 1f else 0f)).apply {
            duration = if (busy) 700L else 180L
            if (busy) {
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
            }
            addUpdateListener {
                level = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        motion?.cancel()
        super.onDetachedFromWindow()
    }
}

/** One of the pages down the side. */
@SuppressLint("ViewConstructor")
internal class RailButton(context: Context, kit: Kit, icon: Icon, private val name: String) : Part(context, kit) {
    private val glyph = icon.path(24 * dp)
    private var chosen = false

    init {
        isClickable = true
        contentDescription = name
    }

    fun show(chosen: Boolean) {
        this.chosen = chosen
        isSelected = chosen
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (chosen) {
            fill.color = mood.light
            canvas.drawRect(0f, 8 * dp, 3 * dp, height - 10 * dp, fill)
        }
        shape(canvas, glyph, 27f, 18f, if (chosen) Shade.WHITE else Shade.WORD)
        word(canvas, name, 39f, 59f, 12f, if (chosen) Shade.WHITE else Shade.WORD, align = Paint.Align.CENTER)
    }
}

/** The game's name and the time. */
@SuppressLint("ViewConstructor")
internal class HeaderPart(context: Context, kit: Kit) : Part(context, kit) {
    private var name = ""
    private var clock = ""
    private var battery = ""

    fun show(name: String, clock: String, batteryPercent: Int) {
        val charge = if (batteryPercent > 0) "$batteryPercent%" else ""
        if (name == this.name && clock == this.clock && charge == battery) return
        this.name = name
        this.clock = clock
        battery = charge
        contentDescription = "$name, $clock, battery $charge"
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val right = width / dp
        word(canvas, clock, right, 16f, 15f, Shade.WHITE, kit.digits, Paint.Align.RIGHT)
        val chargeAt = right - widthOf(clock, 15f, kit.digits) - 12f
        word(canvas, battery, chargeAt, 16f, 13f, Shade.WORD, align = Paint.Align.RIGHT)
        canvas.save()
        canvas.clipRect(0f, 0f, (chargeAt - widthOf(battery, 13f, kit.words) - 10f) * dp, height.toFloat())
        word(canvas, name, 0f, 16f, 14f, Shade.WHITE, kit.strong)
        canvas.restore()
    }
}

/** A tool on a shield. The light rises into it when it switches on. */
@SuppressLint("ViewConstructor")
internal class ShieldButton(context: Context, kit: Kit, icon: Icon, private val name: String) : Switchable(context, kit) {
    private val glyph = icon.path(20 * dp)
    private val shield = Path()
    private var label = name

    init {
        isClickable = true
        contentDescription = name
    }

    fun show(on: Boolean, label: String = name, busy: Boolean = false) {
        if (label != this.label) {
            this.label = label
            invalidate()
        }
        contentDescription = "$name ${if (busy) "working" else if (on) "on" else "off"}${if (label != name) ", $label" else ""}"
        turn(on, busy)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val c = w / 2f
        shield.reset()
        shield.moveTo(c - 21 * dp, TOP * dp)
        shield.lineTo(c + 21 * dp, TOP * dp)
        shield.lineTo(c + 21 * dp, (TOP + 22) * dp)
        shield.lineTo(c, (TOP + TALL) * dp)
        shield.lineTo(c - 21 * dp, (TOP + 22) * dp)
        shield.close()
        super.onSizeChanged(w, h, oldw, oldh)
    }

    override fun shade() {
        lit.shader = LinearGradient(0f, TOP * dp, 0f, (TOP + TALL) * dp, mood.light, mood.deep, Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        fill.color = Shade.REST
        canvas.drawPath(shield, fill)
        if (level > 0f) {
            canvas.save()
            canvas.clipRect(0f, (TOP + TALL * (1 - level)) * dp, width.toFloat(), (TOP + TALL) * dp)
            canvas.drawPath(shield, lit)
            canvas.restore()
        }
        val c = width / 2f / dp
        shape(canvas, glyph, c - 10f, TOP + 6f, if (level > 0.5f) Shade.INK else Shade.WORD)
        word(canvas, label, c, 61f, 12f, if (level > 0.5f) Shade.WHITE else Shade.WORD, align = Paint.Align.CENTER)
    }

    private companion object {
        const val TOP = 8f
        const val TALL = 36f
    }
}

/** A name with a row of choices under it. */
@SuppressLint("ViewConstructor")
internal class ChoicePart(context: Context, kit: Kit, private val name: String, private val options: List<String>, private val onPick: (Int) -> Unit) :
    Part(context, kit) {
    private var chosen = 0
    private var access = TuneAccess.Unsupported

    fun show(chosen: Int, access: TuneAccess) {
        if (chosen == this.chosen && access == this.access) return
        this.chosen = chosen
        this.access = access
        contentDescription = if (access == TuneAccess.Unsupported) "$name, needs Android 14" else "$name ${options.getOrNull(chosen).orEmpty()}"
        invalidate()
    }

    override fun shade() {
        lit.shader = LinearGradient(0f, TOP * dp, 0f, height.toFloat(), mood.light, mood.deep, Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val open = access != TuneAccess.Unsupported
        word(canvas, name, 0f, 14f, 12f, Shade.WORD)
        if (!open) word(canvas, "Android 14", w / dp, 14f, 12f, Shade.WORD, align = Paint.Align.RIGHT)
        if (access == TuneAccess.Busy) word(canvas, "Applying", w / dp, 14f, 12f, mood.light, align = Paint.Align.RIGHT)
        fill.color = Shade.LINE
        canvas.drawRect(0f, TOP * dp, w, h, fill)
        fill.color = Shade.WELL
        canvas.drawRect(dp, TOP * dp + dp, w - dp, h - dp, fill)
        val step = w / options.size
        if (open) canvas.drawRect(chosen * step, TOP * dp, (chosen + 1) * step, h, lit)
        for (i in options.indices) {
            val on = open && i == chosen
            word(canvas, options[i], (i + 0.5f) * step / dp, (TOP + 20f), 14f, if (on) Shade.INK else if (open) Shade.WORD else Shade.LINE, kit.strong, Paint.Align.CENTER)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_UP && access == TuneAccess.Ready) {
            val picked = (event.x / width * options.size).toInt().coerceIn(options.indices)
            if (picked != chosen) onPick(picked)
            performClick()
        }
        return true
    }

    private companion object {
        const val TOP = 22f
    }
}

/** The numbers that move: frame rate, heat, memory, and one bar for each of the last frames. */
@SuppressLint("ViewConstructor")
internal class LivePart(context: Context, kit: Kit) : Part(context, kit) {
    private var allowed = false
    private var fps = NONE
    private var low = NONE
    private var ms = NONE
    private var temp = NONE
    private var ram = NONE
    private var hot = false
    private val shownLevels = FloatArray(2)
    private val wantedLevels = FloatArray(2)
    private val shownBars = FloatArray(BARS)
    private val wantedBars = FloatArray(BARS)
    private val stutter = BooleanArray(BARS)
    private val floor = Path()
    private val meter = Paint()
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var stepsLeft = 0

    /** One step in between instead of a running animation: it reads as movement at the cost of one redraw. */
    private val step = object : Runnable {
        override fun run() {
            val part = 1f / stepsLeft
            for (i in shownLevels.indices) shownLevels[i] += (wantedLevels[i] - shownLevels[i]) * part
            for (i in shownBars.indices) shownBars[i] += (wantedBars[i] - shownBars[i]) * part
            invalidate()
            if (--stepsLeft > 0) postDelayed(this, STEP_MS)
        }
    }

    fun show(allowed: Boolean, reading: FpsReading?, device: DeviceReading) {
        this.allowed = allowed
        fps = reading?.fps?.roundToInt()?.toString() ?: NONE
        low = reading?.lowFps?.takeIf { it > 0f }?.roundToInt()?.toString() ?: NONE
        ms = reading?.let { PanelRules.frameMs(it.fps) }?.toString() ?: NONE
        temp = device.batteryTempC.takeIf { it > 0f }?.let { "${it.roundToInt()}°C" } ?: NONE
        ram = device.ramPercent?.let { "$it%" } ?: NONE
        hot = PanelRules.isHot(device.batteryTempC)
        wantedLevels[0] = DeviceMath.heatFraction(device.batteryTempC)
        wantedLevels[1] = (device.ramPercent ?: 0) / 100f
        val frames = reading?.frameMs.orEmpty().takeLast(BARS)
        val typical = PanelRules.typical(frames)
        for (i in 0 until BARS) {
            val frame = frames.getOrNull(frames.size - BARS + i)
            wantedBars[i] = frame?.let(PanelRules::frameBar) ?: 0f
            stutter[i] = frame != null && PanelRules.isStutter(frame, typical)
        }
        isClickable = !allowed
        contentDescription = if (allowed) "$fps frames per second, slowest $low, $temp, memory $ram" else "Set up FPS"
        removeCallbacks(step)
        stepsLeft = STEPS
        step.run()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(step)
        super.onDetachedFromWindow()
    }

    override fun shade() {
        meter.shader = LinearGradient(0f, METER_TOP * dp, 0f, FLOOR * dp, Shade.METER, Shade.METER_LOW, Shader.TileMode.CLAMP)
        lit.shader = LinearGradient(0f, METER_TOP * dp, 0f, FLOOR * dp, Mood.HOT.light, Mood.HOT.deep, Shader.TileMode.CLAMP)
        floor.reset()
        floor.moveTo(GRAPH * dp, 77 * dp)
        floor.lineTo((GRAPH + 58) * dp, 110 * dp)
        floor.lineTo((GRAPH + 116) * dp, 77 * dp)
        stroke.strokeWidth = 1.6f * dp
    }

    override fun onDraw(canvas: Canvas) {
        if (allowed) {
            word(canvas, "FPS", 0f, 24f, 12f, Shade.WORD)
            word(canvas, fps, 22f, 25f, 27f, Shade.WHITE, kit.bigDigits)
            word(canvas, "1% low", if (fps == NONE) 68f else 58f, 24f, 12f, Shade.WORD)
            if (low != NONE) word(canvas, low, 94f, 24f, 17f, Shade.WHITE, kit.digits)
            val wide = widthOf(ms, 24f, kit.bigDigits)
            val from = GRAPH + 58f - (wide + 17f) / 2
            word(canvas, ms, from, 25f, 24f, Shade.WHITE, kit.bigDigits)
            if (ms != NONE) word(canvas, "ms", from + wide + 4f, 24f, 12f, Shade.WORD)
        } else {
            word(canvas, "FPS", 0f, 24f, 12f, Shade.WORD)
            word(canvas, "Set up", 24f, 24f, 15f, mood.light, kit.strong)
        }
        word(canvas, "Frame time", GRAPH + 58f, 40f, 12f, Shade.WORD, align = Paint.Align.CENTER)
        meter(canvas, 0f, shownLevels[0], temp, "Temp", hot)
        meter(canvas, 58f, shownLevels[1], ram, "RAM", false)
        val typicalColor = if (hot) mood.light else Shade.METER
        stroke.strokeWidth = 1.9f * dp
        for (i in 0 until BARS) {
            if (shownBars[i] <= 0f) continue
            val x = (GRAPH + 4.6f + i * 3.05f) * dp
            val away = kotlin.math.abs(i - (BARS - 1) / 2f) / (BARS / 2f)
            val y = (106f - away * 30f) * dp
            stroke.color = if (stutter[i]) Shade.STUTTER else typicalColor
            canvas.drawLine(x, y, x, y - shownBars[i] * 34 * dp, stroke)
        }
        stroke.strokeWidth = 1.6f * dp
        stroke.color = typicalColor
        canvas.drawPath(floor, stroke)
    }

    private fun meter(canvas: Canvas, x: Float, level: Float, value: String, name: String, warm: Boolean) {
        fill.color = Shade.WELL
        canvas.drawRect(x * dp, METER_TOP * dp, (x + 15) * dp, FLOOR * dp, fill)
        val top = FLOOR - (FLOOR - METER_TOP) * level
        canvas.drawRect(x * dp, top * dp, (x + 15) * dp, FLOOR * dp, if (warm) lit else meter)
        fill.color = Shade.WHITE
        canvas.drawRect(x * dp, top * dp, (x + 15) * dp, (top + 1.6f) * dp, fill)
        word(canvas, value, x + 20f, FLOOR - 13f, 18f, Shade.WHITE, kit.digits)
        word(canvas, name, x + 20f, FLOOR, 11f, Shade.WORD)
    }

    private companion object {
        const val NONE = "N/A"
        const val BARS = 36
        const val STEPS = 2
        const val STEP_MS = 90L
        const val METER_TOP = 36f
        const val FLOOR = 110f
        const val GRAPH = 110f
    }
}

/** A setting with a slanted switch, or an action when [isAction]. */
@SuppressLint("ViewConstructor")
internal class RowPart(context: Context, kit: Kit, private val name: String, private val isAction: Boolean = false) : Switchable(context, kit) {
    private val track = Path()
    private val knob = Path()
    private val chevron = Icon.CHEVRON.path(14 * dp)
    private var value = ""

    init {
        isClickable = true
        contentDescription = name
    }

    fun show(on: Boolean, value: String = "") {
        if (value != this.value) {
            this.value = value
            invalidate()
        }
        contentDescription = "$name ${if (on) "on" else "off"} $value"
        turn(on)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        slant(track, 42f)
        slant(knob, 21f)
        super.onSizeChanged(w, h, oldw, oldh)
    }

    private fun slant(path: Path, wide: Float) {
        path.reset()
        path.moveTo(7 * dp, 0f)
        path.lineTo((7 + wide) * dp, 0f)
        path.lineTo(wide * dp, 18 * dp)
        path.lineTo(0f, 18 * dp)
        path.close()
    }

    override fun shade() {
        lit.shader = LinearGradient(0f, 0f, 0f, 18 * dp, mood.light, mood.deep, Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        val right = width / dp
        word(canvas, name, 0f, 27f, 15f, Shade.WHITE)
        if (isAction) return shape(canvas, chevron, right - 14f, 15f, Shade.WORD)
        if (value.isNotEmpty()) word(canvas, value, right - 58f, 28f, 17f, Shade.WHITE, kit.digits, Paint.Align.RIGHT)
        canvas.save()
        canvas.translate((right - 49f) * dp, 13 * dp)
        fill.color = Shade.REST
        canvas.drawPath(track, fill)
        if (level > 0f) {
            lit.alpha = (255 * level).toInt()
            canvas.drawPath(track, lit)
            lit.alpha = 255
        }
        canvas.translate(21 * level * dp, 0f)
        fill.color = if (level > 0.5f) Shade.WHITE else Shade.WORD
        canvas.drawPath(knob, fill)
        canvas.restore()
    }
}

/** Plain facts under the graphics choices. */
@SuppressLint("ViewConstructor")
internal class FactsPart(context: Context, kit: Kit) : Part(context, kit) {
    private var facts: List<Pair<String, String>> = emptyList()

    fun show(facts: List<Pair<String, String>>) {
        if (facts == this.facts) return
        this.facts = facts
        contentDescription = facts.joinToString { "${it.first} ${it.second}" }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) = facts.forEachIndexed { i, (name, value) ->
        val y = 20f + i * 30f
        word(canvas, name, 0f, y, 14f, Shade.WORD)
        word(canvas, value, width / dp, y, 17f, Shade.WHITE, kit.digits, Paint.Align.RIGHT)
    }
}

/** The last times this game was played. */
@SuppressLint("ViewConstructor")
internal class HistoryPart(context: Context, kit: Kit) : Part(context, kit) {
    private var rows: List<PlayedRow> = emptyList()

    fun show(rows: List<PlayedRow>) {
        if (rows == this.rows) return
        this.rows = rows
        contentDescription = if (rows.isEmpty()) "No sessions yet" else rows.joinToString { "${it.day}, ${it.time}, ${it.fps} FPS, ${it.temp}" }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val right = width / dp
        if (rows.isEmpty()) return word(canvas, "No sessions yet", 0f, 20f, 14f, Shade.WORD)
        word(canvas, "Played", 118f, 12f, 12f, Shade.WORD, align = Paint.Align.RIGHT)
        word(canvas, "FPS", 164f, 12f, 12f, Shade.WORD, align = Paint.Align.RIGHT)
        word(canvas, "Max temp", right, 12f, 12f, Shade.WORD, align = Paint.Align.RIGHT)
        rows.forEachIndexed { i, row ->
            val top = 22f + i * 44f
            fill.color = Shade.LINE
            canvas.drawRect(0f, top * dp, width.toFloat(), top * dp + dp, fill)
            word(canvas, row.day, 0f, top + 27f, 14f, Shade.WHITE)
            word(canvas, row.time, 118f, top + 28f, 16f, Shade.WHITE, kit.digits, Paint.Align.RIGHT)
            word(canvas, row.fps, 164f, top + 28f, 16f, Shade.WHITE, kit.digits, Paint.Align.RIGHT)
            word(canvas, row.temp, right, top + 28f, 16f, if (row.hot) Mood.HOT.light else Shade.WHITE, kit.digits, Paint.Align.RIGHT)
        }
    }
}
