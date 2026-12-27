package com.joebuildsthings.gamedeck.overlay.panel

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.joebuildsthings.gamedeck.R
import kotlin.math.abs

/**
 * The closed panel: three small blocks on the screen edge. It is drawn once and never again while a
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
    }

    override fun onDraw(canvas: Canvas) {
        val bar = 12 * dp
        val left = if (onLeft) 0f else width - bar
        // The outer corners run off the screen, so the tab looks attached to the edge.
        val outside = 8 * dp
        paint.color = Blocks.INK
        canvas.drawRoundRect(
            if (onLeft) -outside else left, 0f, if (onLeft) bar else width + outside, height.toFloat(), 7 * dp, 7 * dp, paint
        )
        val block = (height - 4 * GAP_DP * dp) / 3
        for (i in 0 until 3) {
            paint.color = COLORS[i]
            val top = GAP_DP * dp + i * (block + GAP_DP * dp)
            canvas.drawRoundRect(left + 3 * dp, top, left + 9 * dp, top + block, 3 * dp, 3 * dp, paint)
        }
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
        private const val GAP_DP = 4
        private val COLORS = intArrayOf(Blocks.FPS, Blocks.HEAT, Blocks.CLOCK)
    }
}
