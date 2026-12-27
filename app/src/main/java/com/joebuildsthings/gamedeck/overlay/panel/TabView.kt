package com.joebuildsthings.gamedeck.overlay.panel

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.joebuildsthings.gamedeck.R
import kotlin.math.abs

/**
 * The closed panel: a small grey blade with one lit line on the screen edge. It is drawn once and never again while a
 * game runs. A tap or an inward swipe opens the panel, a vertical drag moves the tab.
 */
@SuppressLint("ViewConstructor")
class TabView(
    context: Context,
    private val onLeft: Boolean,
    private val listener: Listener
) : View(context) {

    interface Listener {
        fun onOpen()
        /** The player is moving the tab along the edge by [dy] pixels. */
        fun onDrag(dy: Int)
        fun onDragEnd()
    }

    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val swipe = 16 * dp
    private val exclusion = listOf(Rect())
    private val blade = Path()
    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f
    private var dragging = false
    private var opened = false

    init {
        contentDescription = context.getString(R.string.handle_description)
        isClickable = true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension((WIDTH_DP * dp).toInt(), (HEIGHT_DP * dp).toInt())

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        // Without this a swipe on the tab would also be Android's back gesture.
        exclusion[0].set(0, 0, w, h)
        systemGestureExclusionRects = exclusion
        val edge = if (onLeft) 0f else w.toFloat()
        val inner = if (onLeft) 14 * dp else w - 14 * dp
        blade.reset()
        blade.moveTo(edge, 0f)
        blade.lineTo(inner, 14 * dp)
        blade.lineTo(inner, h - 14 * dp)
        blade.lineTo(edge, h.toFloat())
        blade.close()
    }

    override fun onDraw(canvas: Canvas) {
        paint.color = Shade.SHELL
        canvas.drawPath(blade, paint)
        paint.color = Mood.COOL.light
        val x = if (onLeft) 7 * dp else width - 10 * dp
        canvas.drawRect(x, 20 * dp, x + 3 * dp, height - 20 * dp, paint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        // Raw coordinates: the window itself moves under the finger while dragging.
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                lastY = downY
                dragging = false
                opened = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (opened) return true
                val inward = if (onLeft) event.rawX - downX else downX - event.rawX
                val dy = event.rawY - downY
                if (!dragging && inward > swipe && inward > abs(dy)) {
                    opened = true
                    listener.onOpen()
                    return true
                }
                if (!dragging && abs(dy) > slop) dragging = true
                if (dragging) {
                    val step = (event.rawY - lastY).toInt()
                    if (step != 0) {
                        lastY += step
                        listener.onDrag(step)
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                if (dragging) listener.onDragEnd() else if (!opened) performClick()
            }
            MotionEvent.ACTION_CANCEL -> if (dragging) listener.onDragEnd()
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        listener.onOpen()
        return true
    }

    companion object {
        const val WIDTH_DP = 26
        const val HEIGHT_DP = 72
    }
}
