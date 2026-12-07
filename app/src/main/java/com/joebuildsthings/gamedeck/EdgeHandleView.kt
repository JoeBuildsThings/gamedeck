package com.joebuildsthings.gamedeck

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.content.res.ResourcesCompat
import kotlin.math.abs

/**
 * The collapsed sidebar: a lit bar on the screen edge, drawn with plain Canvas calls so a
 * running game pays for no Compose runtime at all. Vertical drags move it, an inward swipe or
 * a tap opens the sidebar. When a game is first detected it shows a short "GameDeck" label so
 * the handle is noticed.
 */
@SuppressLint("ViewConstructor")
class EdgeHandleView(
    context: Context,
    private val onLeft: Boolean,
    private val listener: Listener
) : View(context) {

    interface Listener {
        fun onOpen()
        fun onDrag(dy: Int)
        fun onDragEnd()
    }

    private val density = resources.displayMetrics.density
    private val barWidth = 8 * density
    private val barHeight = 80 * density
    private val barInset = 4 * density
    private val verticalPad = 8 * density
    private val labelGap = 4 * density
    private val labelPadH = 10 * density
    private val labelPadV = 6 * density
    private val swipeSlop = 20 * density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labelBackground = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CARBON_800_A92 }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = TEXT_HIGH
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 13f, resources.displayMetrics)
        typeface = ResourcesCompat.getFont(context, R.font.barlow_medium)
    }
    private val labelText = context.getString(R.string.app_name)
    private val barRect = RectF()
    private val labelRect = RectF()

    private var showLabel = true
    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f
    private var dragging = false
    private var opened = false

    init {
        contentDescription = context.getString(R.string.handle_description)
        isClickable = true
        isFocusable = false
        postDelayed({
            showLabel = false
            requestLayout()
            invalidate()
        }, LABEL_MS)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val labelWidth = if (showLabel) labelPaint.measureText(labelText) + labelPadH * 2 + labelGap else 0f
        val w = barInset * 2 + barWidth + labelWidth
        val h = barHeight + verticalPad * 2
        setMeasuredDimension(w.toInt(), h.toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val left = if (onLeft) barInset else w - barInset - barWidth
        barRect.set(left, verticalPad, left + barWidth, verticalPad + barHeight)
        barPaint.shader = LinearGradient(
            0f, barRect.top, 0f, barRect.bottom,
            intArrayOf(SIGNATURE, CYAN, SIGNATURE), null, Shader.TileMode.CLAMP
        )
        if (showLabel) {
            val textW = labelPaint.measureText(labelText)
            val labelW = textW + labelPadH * 2
            val labelH = labelPaint.textSize + labelPadV * 2
            val labelLeft = if (onLeft) barRect.right + barInset + labelGap else 0f
            val top = h / 2f - labelH / 2f
            labelRect.set(labelLeft, top, labelLeft + labelW, top + labelH)
        }
    }

    override fun onDraw(canvas: Canvas) {
        val r = barWidth / 2
        canvas.drawRoundRect(barRect, r, r, barPaint)
        if (showLabel) {
            val corner = 6 * density
            canvas.drawRoundRect(labelRect, corner, corner, labelBackground)
            val baseline = labelRect.centerY() - (labelPaint.ascent() + labelPaint.descent()) / 2
            canvas.drawText(labelText, labelRect.left + labelPadH, baseline, labelPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                lastY = event.rawY
                dragging = false
                opened = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (opened) return true
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                val inward = if (onLeft) dx > swipeSlop else dx < -swipeSlop
                when {
                    inward && abs(dx) > abs(dy) -> {
                        opened = true
                        listener.onOpen()
                    }
                    dragging || abs(dy) > touchSlop -> {
                        dragging = true
                        listener.onDrag((event.rawY - lastY).toInt())
                        lastY = event.rawY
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

    private companion object {
        const val LABEL_MS = 3_000L
        // Design tokens from docs/DESIGN.md, as ARGB ints for Canvas.
        const val SIGNATURE = 0xFF1F7BFF.toInt()
        const val CYAN = 0xFF35D0FF.toInt()
        const val TEXT_HIGH = 0xFFE8EEF8.toInt()
        const val CARBON_800_A92 = 0xEB0C1320.toInt()
    }
}
