package com.joebuildsthings.gamedeck

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View

/** The aim reticle: four short strokes and a dot, drawn in a touch transparent window. */
class ReticleView(context: Context) : View(context) {

    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = CYAN
        strokeWidth = 3.5f
        style = Paint.Style.STROKE
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = WHITE
        style = Paint.Style.FILL
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        canvas.drawLine(cx - LENGTH, cy, cx - GAP, cy, stroke)
        canvas.drawLine(cx + GAP, cy, cx + LENGTH, cy, stroke)
        canvas.drawLine(cx, cy - LENGTH, cx, cy - GAP, stroke)
        canvas.drawLine(cx, cy + GAP, cx, cy + LENGTH, stroke)
        canvas.drawCircle(cx, cy, DOT_RADIUS, dot)
    }

    private companion object {
        const val GAP = 5f
        const val LENGTH = 11f
        const val DOT_RADIUS = 2.2f
        const val CYAN = 0xFF35D0FF.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
    }
}
