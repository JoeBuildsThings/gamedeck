package com.joebuildsthings.gamedeck.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.joebuildsthings.gamedeck.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The machine behind the lobby. It ships as two small pictures, its metal and its light, and is put
 * together once for each colour. After that it is one still picture, so it costs nothing to show.
 */
object Bay {
    private val mutex = Mutex()
    private var tint = 0
    private var picture: ImageBitmap? = null

    suspend fun paint(context: Context, tint: Int): ImageBitmap = mutex.withLock {
        picture?.takeIf { this.tint == tint } ?: withContext(Dispatchers.Default) { build(context, tint) }.also {
            this.tint = tint
            picture = it
        }
    }

    /** Lets go of the picture while no screen shows it. */
    fun release() {
        picture = null
    }

    private fun build(context: Context, tint: Int): ImageBitmap {
        val options = BitmapFactory.Options().apply { inScaled = false; inMutable = true }
        val metal = BitmapFactory.decodeResource(context.resources, R.drawable.bay_metal, options)
        val light = BitmapFactory.decodeResource(context.resources, R.drawable.bay_light, options)
        val ramp = BayMath.ramp(tint)
        val width = metal.width
        val metalRow = IntArray(width)
        val lightRow = IntArray(width)
        for (y in 0 until metal.height) {
            metal.getPixels(metalRow, 0, width, 0, y, width, 1)
            light.getPixels(lightRow, 0, width, 0, y, width, 1)
            for (x in 0 until width) metalRow[x] = BayMath.screen(metalRow[x], ramp[lightRow[x] and 0xFF])
            metal.setPixels(metalRow, 0, width, 0, y, width, 1)
        }
        light.recycle()
        metal.setHasAlpha(false)
        metal.prepareToDraw()
        return metal.asImageBitmap()
    }
}

/** Pure, unit tested. */
object BayMath {
    private const val KNEE = 150
    private const val WHITEN = 0.55f

    /** Light of strength 0 to 255 in [tint]: black, then the colour, then towards white. */
    fun ramp(tint: Int): IntArray = IntArray(256) { v ->
        fun channel(shift: Int): Int {
            val c = tint shr shift and 0xFF
            return if (v <= KNEE) c * v / KNEE else (c + (255 - c) * WHITEN * (v - KNEE) / (255 - KNEE)).toInt().coerceIn(0, 255)
        }
        (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    /** Adds light to a surface without ever passing white. */
    fun screen(a: Int, b: Int): Int {
        fun channel(shift: Int): Int {
            val x = a shr shift and 0xFF
            val y = b shr shift and 0xFF
            return 255 - (255 - x) * (255 - y) / 255
        }
        return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }
}
