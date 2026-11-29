package com.joebuildsthings.gamedeck.ui.components

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.joebuildsthings.gamedeck.ui.theme.BlueFill
import com.joebuildsthings.gamedeck.ui.theme.BlueTint
import com.joebuildsthings.gamedeck.ui.theme.Carbon600
import com.joebuildsthings.gamedeck.ui.theme.Carbon700
import com.joebuildsthings.gamedeck.ui.theme.Cyan
import com.joebuildsthings.gamedeck.ui.theme.Motion
import com.joebuildsthings.gamedeck.ui.theme.NumStyle
import com.joebuildsthings.gamedeck.ui.theme.Signature
import com.joebuildsthings.gamedeck.ui.theme.TextHigh
import com.joebuildsthings.gamedeck.ui.theme.TextLow
import com.joebuildsthings.gamedeck.ui.theme.TextMid

/**
 * Lit edge: a blurred stroke under a crisp blue to cyan stroke, following [shape].
 * Drawn outside the bounds, so the parent must not clip.
 */
fun Modifier.glowBorder(
    color: Color = Signature,
    shape: Shape,
    glow: Dp = 10.dp,
    stroke: Dp = 1.5.dp,
    intensity: Float = 1f
): Modifier = this.drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    // Compose 1.7 has no Path.addOutline, so convert each outline kind by hand.
    val path = when (outline) {
        is Outline.Generic -> outline.path
        is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
        is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
    }
    val strokePx = stroke.toPx()
    // Resolve outside apply: inside it, `color` would mean the framework Paint's own property.
    val glowArgb = color.copy(alpha = 0.75f * intensity).toArgb()
    val glowRadius = glow.toPx().coerceAtLeast(1f)
    val glowPaint = Paint().asFrameworkPaint().apply {
        isAntiAlias = true
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = strokePx * 3f
        setColor(glowArgb)
        maskFilter = BlurMaskFilter(glowRadius, BlurMaskFilter.Blur.NORMAL)
    }
    val edge = Brush.linearGradient(listOf(color, Cyan, color), Offset.Zero, Offset(size.width, size.height))
    onDrawWithContent {
        if (intensity > 0f) {
            drawIntoCanvas { it.nativeCanvas.drawPath(path.asAndroidPath(), glowPaint) }
        }
        drawContent()
        drawPath(path, edge, alpha = 0.35f + 0.65f * intensity, style = Stroke(strokePx))
    }
}

/** Card shape cut on the top left and bottom right, like gaming phone UI panels. */
class CutCornerShape(private val cut: Dp = 16.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val c = with(density) { cut.toPx() }.coerceAtMost(size.minDimension / 3f)
        return Outline.Generic(Path().apply {
            moveTo(c, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width, size.height - c)
            lineTo(size.width - c, size.height)
            lineTo(0f, size.height)
            lineTo(0f, c)
            close()
        })
    }
}

@Composable
fun rememberCutCorner(cut: Dp = 16.dp): Shape = remember(cut) { CutCornerShape(cut) }

/** Ring gauge for the stat row: value inside, label beneath. */
@Composable
fun RingGauge(
    fraction: Float,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    color: Color = Signature,
    diameter: Dp = 40.dp
) {
    val animated by animateFloatAsState(fraction.coerceIn(0f, 1f), Motion.medium(), label = "ring")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w = 3.dp.toPx()
                val inset = w / 2f
                val arcSize = Size(size.width - w, size.height - w)
                drawArc(Carbon600, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(w))
                drawArc(
                    Brush.sweepGradient(listOf(color, Cyan, color)),
                    -90f, 360f * animated, false, Offset(inset, inset), arcSize,
                    style = Stroke(w, cap = StrokeCap.Round)
                )
            }
            Text(value, style = NumStyle.Small.copy(fontSize = NumStyle.Small.fontSize * 0.82f), color = TextHigh, maxLines = 1)
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextLow, maxLines = 1)
    }
}

/**
 * Decorative HUD rings behind the featured game. The only looping motion in the app:
 * one slow revolution a minute, so it reads as alive without pulling focus.
 */
@Composable
fun HudRings(modifier: Modifier = Modifier, color: Color = Signature) {
    val transition = rememberInfiniteTransition(label = "hud")
    val turn by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(60_000, easing = LinearEasing)),
        label = "turn"
    )
    Canvas(modifier) {
        val r = size.minDimension / 2f
        drawCircle(
            Brush.radialGradient(listOf(color.copy(alpha = 0.22f), Color.Transparent), center, r),
            radius = r
        )
        drawCircle(Carbon600, radius = r * 0.98f, style = Stroke(1.dp.toPx()))
        rotate(turn) {
            for (i in 0 until 60) {
                val a = Math.toRadians(i * 6.0)
                val len = if (i % 5 == 0) 0.06f else 0.03f
                val cos = kotlin.math.cos(a).toFloat()
                val sin = kotlin.math.sin(a).toFloat()
                drawLine(
                    color.copy(alpha = if (i % 5 == 0) 0.5f else 0.25f),
                    Offset(center.x + cos * r * 0.9f, center.y + sin * r * 0.9f),
                    Offset(center.x + cos * r * (0.9f - len), center.y + sin * r * (0.9f - len)),
                    1.dp.toPx()
                )
            }
            val arc = Size(r * 1.56f, r * 1.56f)
            val tl = Offset(center.x - r * 0.78f, center.y - r * 0.78f)
            drawArc(color.copy(alpha = 0.7f), 200f, 70f, false, tl, arc, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            drawArc(Cyan.copy(alpha = 0.55f), 20f, 40f, false, tl, arc, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        }
        rotate(-turn * 1.5f) {
            drawCircle(
                color.copy(alpha = 0.35f),
                radius = r * 0.66f,
                style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 8.dp.toPx())))
            )
        }
    }
}

/** Lit platform under the featured card. */
@Composable
fun Pedestal(modifier: Modifier = Modifier, color: Color = Signature) {
    Canvas(modifier) {
        val c = Offset(size.width / 2f, size.height / 2f)
        drawOval(
            Brush.radialGradient(listOf(Cyan.copy(alpha = 0.45f), color.copy(alpha = 0.18f), Color.Transparent), c, size.width / 2f),
            topLeft = Offset.Zero,
            size = size
        )
        drawOval(
            color.copy(alpha = 0.8f),
            topLeft = Offset(size.width * 0.12f, size.height * 0.3f),
            size = Size(size.width * 0.76f, size.height * 0.4f),
            style = Stroke(1.5.dp.toPx())
        )
    }
}

/** Primary action with chevrons, after the gaming phone "Start game" control. */
@Composable
fun ChevronButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val shape = rememberCutCorner(12.dp)
    Row(
        modifier
            .glowBorder(Signature, shape, intensity = if (enabled) 1f else 0f)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(BlueFill, Signature)))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Canvas(Modifier.size(width = 18.dp, height = 14.dp)) {
            val s = 2.dp.toPx()
            for (i in 0..1) {
                val x = i * size.width * 0.45f
                drawLine(Color.White, Offset(x, 0f), Offset(x + size.width * 0.4f, size.height / 2f), s, StrokeCap.Round)
                drawLine(Color.White, Offset(x + size.width * 0.4f, size.height / 2f), Offset(x, size.height), s, StrokeCap.Round)
            }
        }
        Text(text, style = MaterialTheme.typography.titleMedium, color = Color.White)
    }
}

/** Square icon button that sits next to the primary action. */
@Composable
fun SquareGlyphButton(glyph: Glyph, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 50.dp) {
    val shape = rememberCutCorner(10.dp)
    Box(
        modifier
            .size(size)
            .glowBorder(Signature, shape, intensity = 0.4f)
            .clip(shape)
            .background(BlueTint)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        GlyphIcon(glyph, TextHigh)
    }
}

/** Bottom tabs with slanted ends; the selected tab is lit. */
@Composable
fun AngledTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        labels.forEachIndexed { index, label ->
            val on = index == selected
            val shape = remember(index) { SlantShape(slantLeft = index == 0) }
            Box(
                Modifier
                    .width(176.dp)
                    .height(40.dp)
                    .glowBorder(Signature, shape, glow = 8.dp, intensity = if (on) 1f else 0f)
                    .clip(shape)
                    .background(if (on) Brush.verticalGradient(listOf(Signature.copy(alpha = 0.55f), BlueTint)) else Brush.verticalGradient(listOf(Carbon700, Carbon700)))
                    .clickable { onSelect(index) },
                contentAlignment = Alignment.Center
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) TextHigh else TextMid)
            }
        }
    }
}

private class SlantShape(private val slantLeft: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val s = size.height * 0.6f
        return Outline.Generic(Path().apply {
            if (slantLeft) {
                moveTo(s, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height); lineTo(0f, size.height)
            } else {
                moveTo(0f, 0f); lineTo(size.width - s, 0f); lineTo(size.width, size.height); lineTo(0f, size.height)
            }
            close()
        })
    }
}

@Composable
fun AppIcon(bitmap: Bitmap?, size: Dp, modifier: Modifier = Modifier) {
    val image = remember(bitmap) { bitmap?.asImageBitmap() }
    if (image != null) {
        Image(image, contentDescription = null, modifier = modifier.size(size).clip(RoundedCornerShape(size * 0.22f)))
    } else {
        Box(modifier.size(size).clip(RoundedCornerShape(size * 0.22f)).background(Carbon700))
    }
}

/** Square tool toggle for the in game sidebar. */
@Composable
fun ToolTile(glyph: Glyph, label: String, active: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Cyan) {
    val shape = rememberCutCorner(8.dp)
    Column(
        modifier
            .glowBorder(Signature, shape, glow = 6.dp, intensity = if (active) 0.9f else 0f)
            .clip(shape)
            .background(if (active) BlueTint else Carbon700)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        GlyphIcon(glyph, if (active) tint else TextHigh)
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (active) TextHigh else TextMid, textAlign = TextAlign.Center, maxLines = 1)
    }
}
