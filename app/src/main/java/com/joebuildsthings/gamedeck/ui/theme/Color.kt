package com.joebuildsthings.gamedeck.ui.theme

import android.graphics.Color as AndroidColor
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

// Real black, with neutral greys on top. Colour belongs to whatever is switched on.
val Black = Color(0xFF000000)
val Surface = Color(0xFF111213)
val Raised = Color(0xFF1C1E20)
val Line = Color(0xFF2E3134)

val TextHigh = Color(0xFFF1F3F5)
val TextMid = Color(0xFFB4B7BA)
val TextLow = Color(0xFF8E9296)

// Status only.
val Warn = Color(0xFFFFC23A)
val Danger = Color(0xFFFF6B5E)

/** The light of the selected game. */
@Immutable
data class Tint(val argb: Int) {
    val base: Color = Color(argb)
    val light: Color = lerp(base, Color.White, 0.42f)
    val deep: Color = lerp(base, Color.Black, 0.52f)

    companion object {
        const val DEFAULT = 0xFF18B0FF.toInt()
        val Default = Tint(DEFAULT)
    }
}

val LocalTint = staticCompositionLocalOf { Tint.Default }

/** Finds the one colour an icon is remembered by. Pure apart from the colour maths. */
object IconTint {
    private const val HUES = 12
    private const val MIN_SATURATION = 0.35f
    private const val MIN_VALUE = 0.30f
    private const val MIN_SHARE = 0.04f

    /** The strongest family of vivid pixels, or [Tint.DEFAULT] for icons without a clear colour. */
    fun of(pixels: IntArray): Int {
        val weight = FloatArray(HUES)
        val hueSum = FloatArray(HUES)
        val hsv = FloatArray(3)
        for (pixel in pixels) {
            if (pixel ushr 24 < 128) continue
            AndroidColor.colorToHSV(pixel, hsv)
            if (hsv[1] < MIN_SATURATION || hsv[2] < MIN_VALUE) continue
            val shifted = (hsv[0] + 15f) % 360f
            val slot = (shifted / 30f).toInt().coerceIn(0, HUES - 1)
            val force = hsv[1] * hsv[2]
            weight[slot] += force
            hueSum[slot] += shifted * force
        }
        val best = weight.indices.maxByOrNull { weight[it] } ?: return Tint.DEFAULT
        if (weight[best] < pixels.size * MIN_SHARE) return Tint.DEFAULT
        val hue = (hueSum[best] / weight[best] - 15f + 360f) % 360f
        return AndroidColor.HSVToColor(floatArrayOf(hue, 0.86f, 1f))
    }
}
