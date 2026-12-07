package com.joebuildsthings.gamedeck.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.joebuildsthings.gamedeck.ui.theme.BlueText
import com.joebuildsthings.gamedeck.ui.theme.BlueTint
import com.joebuildsthings.gamedeck.ui.theme.Carbon600
import com.joebuildsthings.gamedeck.ui.theme.Carbon700
import com.joebuildsthings.gamedeck.ui.theme.Carbon800
import com.joebuildsthings.gamedeck.ui.theme.Danger
import com.joebuildsthings.gamedeck.ui.theme.GameDeckTheme
import com.joebuildsthings.gamedeck.ui.theme.Motion
import com.joebuildsthings.gamedeck.ui.theme.NumStyle
import com.joebuildsthings.gamedeck.ui.theme.Ok
import com.joebuildsthings.gamedeck.ui.theme.Signature
import com.joebuildsthings.gamedeck.ui.theme.TextHigh
import com.joebuildsthings.gamedeck.ui.theme.TextLow
import com.joebuildsthings.gamedeck.ui.theme.TextMid
import com.joebuildsthings.gamedeck.ui.theme.Warn

/** The signature: a single cut on the top left corner. Every panel and control uses it. */
class ChamferShape(private val cut: Dp = 12.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val c = with(density) { cut.toPx() }.coerceAtMost(size.minDimension / 2f)
        return Outline.Generic(Path().apply {
            moveTo(c, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            lineTo(0f, c)
            close()
        })
    }
}

@Composable
fun rememberChamfer(cut: Dp = 12.dp): Shape = remember(cut) { ChamferShape(cut) }

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    cut: Dp = 12.dp,
    color: Color = Carbon800,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .clip(rememberChamfer(cut))
            .background(color)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = GameDeckTheme.type.labelMedium,
        color = TextMid,
        modifier = modifier.padding(start = 4.dp)
    )
}

/** A value that rolls up when it changes. Size snaps so the layout never animates. */
@Composable
fun AnimatedValue(text: String, style: TextStyle, color: Color = TextHigh, modifier: Modifier = Modifier) {
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            (slideInVertically(Motion.short()) { it / 2 } + fadeIn(Motion.short()))
                .togetherWith(slideOutVertically(Motion.short()) { -it / 2 } + fadeOut(Motion.short()))
                .using(SizeTransform(clip = true) { _, _ -> snap() })
        },
        modifier = modifier,
        label = "value"
    ) { value ->
        Text(text = value, style = style, color = color, maxLines = 1)
    }
}

@Composable
fun Readout(
    value: String,
    unit: String,
    label: String,
    modifier: Modifier = Modifier,
    valueStyle: TextStyle = NumStyle.Large,
    valueColor: Color = TextHigh
) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.Bottom) {
            AnimatedValue(value, valueStyle, valueColor)
            if (unit.isNotEmpty()) {
                Spacer(Modifier.width(4.dp))
                Text(
                    text = unit,
                    style = GameDeckTheme.type.labelMedium,
                    color = TextMid,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(text = label, style = GameDeckTheme.type.labelSmall, color = TextLow)
    }
}

/** Equal segments; the selection marker slides between them in the draw phase only. */
@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp
) {
    val position by animateFloatAsState(selectedIndex.toFloat(), Motion.medium(), label = "segment")
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(rememberChamfer(8.dp))
            .background(Carbon700)
            .drawBehind {
                val w = size.width / options.size
                val x = position * w
                drawRect(BlueTint, Offset(x, 0f), Size(w, size.height))
                val bar = 2.dp.toPx()
                drawRect(Signature, Offset(x, size.height - bar), Size(w, bar))
            }
    ) {
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { index, option ->
                val color by animateColorAsState(
                    if (index == selectedIndex) TextHigh else TextMid,
                    Motion.short(),
                    label = "segmentText"
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelect(index) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(option, style = GameDeckTheme.type.labelLarge, color = color)
                }
            }
        }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    filled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val container by animateColorAsState(
        if (filled) com.joebuildsthings.gamedeck.ui.theme.BlueFill else Carbon700,
        Motion.medium(),
        label = "buttonColor"
    )
    Box(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(rememberChamfer(10.dp))
            .background(container)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        AnimatedValue(
            text = text,
            style = GameDeckTheme.type.labelLarge,
            color = if (filled) Color.White else TextHigh
        )
    }
}

@Composable
fun ListRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = TextMid,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = GameDeckTheme.type.bodyLarge,
            color = TextHigh,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(12.dp))
        Text(text = value, style = GameDeckTheme.type.labelMedium, color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .height(1.dp)
            .background(Carbon600)
    )
}

@Composable
fun StatusDot(on: Boolean, modifier: Modifier = Modifier) {
    val color by animateColorAsState(if (on) Ok else TextLow, Motion.medium(), label = "dot")
    Box(modifier.size(8.dp).clip(CircleShape).background(color))
}

/** Thermal headroom: 0 is cool, 1 is where the system starts throttling. */
fun headroomColor(fraction: Float): Color = when {
    fraction >= 0.9f -> Danger
    fraction >= 0.7f -> Warn
    else -> Signature
}

@Composable
fun HeadroomBar(fraction: Float, modifier: Modifier = Modifier) {
    val clamped = fraction.coerceIn(0f, 1f)
    val animated by animateFloatAsState(clamped, Motion.medium(), label = "headroom")
    val fill by animateColorAsState(headroomColor(clamped), Motion.medium(), label = "headroomColor")
    Canvas(modifier.fillMaxWidth().height(4.dp)) {
        drawRect(Carbon700)
        drawRect(fill, size = Size(size.width * animated, size.height))
    }
}

enum class Glyph { Reticle, Lock, Reset, Power, Collapse, Moon, Timer, Swap, Plus, Gear, Info, Chevron, Close, Check, Home, Grid, Bolt, Sun, History }

/** Glyphs are drawn, not loaded: no vector resources, and filled shapes are built once per size. */
@Composable
fun GlyphIcon(glyph: Glyph, tint: Color, modifier: Modifier = Modifier, size: Dp = 20.dp) {
    Spacer(
        modifier.size(size).drawWithCache {
            val shape = glyphPath(glyph, this.size)
            onDrawBehind { drawGlyph(glyph, tint, shape) }
        }
    )
}

/** The glyphs that need a Path, built in the draw cache instead of on every frame. */
private fun glyphPath(glyph: Glyph, size: Size): Path? {
    val w = size.width
    val h = size.height
    return when (glyph) {
        Glyph.Moon -> {
            val outer = Path().apply { addOval(Rect(w * 0.16f, h * 0.16f, w * 0.84f, h * 0.84f)) }
            val bite = Path().apply { addOval(Rect(w * 0.38f, h * 0.04f, w * 1.02f, h * 0.68f)) }
            Path().apply { op(outer, bite, PathOperation.Difference) }
        }
        Glyph.Bolt -> Path().apply {
            moveTo(w * 0.58f, h * 0.06f)
            lineTo(w * 0.24f, h * 0.56f)
            lineTo(w * 0.5f, h * 0.56f)
            lineTo(w * 0.42f, h * 0.94f)
            lineTo(w * 0.76f, h * 0.42f)
            lineTo(w * 0.5f, h * 0.42f)
            close()
        }
        else -> null
    }
}

private fun DrawScope.drawGlyph(glyph: Glyph, color: Color, shape: Path?) {
    val w = size.width
    val h = size.height
    val stroke = 1.75.dp.toPx()
    val s = Stroke(width = stroke, cap = StrokeCap.Round)
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
        drawLine(color, Offset(x1 * w, y1 * h), Offset(x2 * w, y2 * h), stroke, StrokeCap.Round)
    when (glyph) {
        Glyph.Reticle -> {
            drawCircle(color, radius = w * 0.3f, style = s)
            line(0.5f, 0.05f, 0.5f, 0.28f)
            line(0.5f, 0.72f, 0.5f, 0.95f)
            line(0.05f, 0.5f, 0.28f, 0.5f)
            line(0.72f, 0.5f, 0.95f, 0.5f)
        }
        Glyph.Lock -> {
            drawRect(color, Offset(w * 0.2f, h * 0.45f), Size(w * 0.6f, h * 0.45f), style = s)
            drawArc(color, 180f, 180f, false, Offset(w * 0.32f, h * 0.12f), Size(w * 0.36f, h * 0.66f), style = s)
        }
        Glyph.Reset -> {
            drawArc(color, 40f, 290f, false, Offset(w * 0.14f, h * 0.14f), Size(w * 0.72f, h * 0.72f), style = s)
            line(0.8f, 0.16f, 0.8f, 0.4f)
            line(0.8f, 0.4f, 0.56f, 0.4f)
        }
        Glyph.Power -> {
            drawArc(color, 300f, 300f, false, Offset(w * 0.14f, h * 0.18f), Size(w * 0.72f, h * 0.72f), style = s)
            line(0.5f, 0.08f, 0.5f, 0.48f)
        }
        Glyph.Collapse -> {
            line(0.62f, 0.2f, 0.32f, 0.5f)
            line(0.32f, 0.5f, 0.62f, 0.8f)
        }
        Glyph.Moon, Glyph.Bolt -> if (shape != null) drawPath(shape, color, style = s)
        Glyph.Timer -> {
            drawCircle(color, radius = w * 0.34f, center = Offset(w * 0.5f, h * 0.56f), style = s)
            line(0.5f, 0.56f, 0.5f, 0.36f)
            line(0.5f, 0.56f, 0.64f, 0.64f)
            line(0.4f, 0.1f, 0.6f, 0.1f)
        }
        Glyph.Swap -> {
            line(0.15f, 0.34f, 0.85f, 0.34f)
            line(0.85f, 0.34f, 0.68f, 0.18f)
            line(0.85f, 0.66f, 0.15f, 0.66f)
            line(0.15f, 0.66f, 0.32f, 0.82f)
        }
        Glyph.Plus -> {
            line(0.5f, 0.15f, 0.5f, 0.85f)
            line(0.15f, 0.5f, 0.85f, 0.5f)
        }
        Glyph.Gear -> {
            drawCircle(color, radius = w * 0.17f, style = s)
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                val cx = kotlin.math.cos(a).toFloat()
                val cy = kotlin.math.sin(a).toFloat()
                drawLine(
                    color,
                    Offset(w * (0.5f + cx * 0.28f), h * (0.5f + cy * 0.28f)),
                    Offset(w * (0.5f + cx * 0.42f), h * (0.5f + cy * 0.42f)),
                    stroke,
                    StrokeCap.Round
                )
            }
        }
        Glyph.Info -> {
            drawCircle(color, radius = w * 0.4f, style = s)
            line(0.5f, 0.45f, 0.5f, 0.72f)
            drawCircle(color, radius = stroke * 0.7f, center = Offset(w * 0.5f, h * 0.3f))
        }
        Glyph.Chevron -> {
            line(0.38f, 0.2f, 0.68f, 0.5f)
            line(0.68f, 0.5f, 0.38f, 0.8f)
        }
        Glyph.Close -> {
            line(0.22f, 0.22f, 0.78f, 0.78f)
            line(0.78f, 0.22f, 0.22f, 0.78f)
        }
        Glyph.Check -> {
            line(0.18f, 0.52f, 0.42f, 0.76f)
            line(0.42f, 0.76f, 0.84f, 0.28f)
        }
        Glyph.Home -> {
            line(0.12f, 0.5f, 0.5f, 0.16f)
            line(0.5f, 0.16f, 0.88f, 0.5f)
            drawRect(color, Offset(w * 0.24f, h * 0.46f), Size(w * 0.52f, h * 0.4f), style = s)
        }
        Glyph.Grid -> {
            drawRect(color, Offset(w * 0.14f, h * 0.14f), Size(w * 0.3f, h * 0.3f), style = s)
            drawRect(color, Offset(w * 0.56f, h * 0.14f), Size(w * 0.3f, h * 0.3f), style = s)
            drawRect(color, Offset(w * 0.14f, h * 0.56f), Size(w * 0.3f, h * 0.3f), style = s)
            drawRect(color, Offset(w * 0.56f, h * 0.56f), Size(w * 0.3f, h * 0.3f), style = s)
        }
        Glyph.Sun -> {
            drawCircle(color, radius = w * 0.18f, style = s)
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0 + 22.5)
                val cx = kotlin.math.cos(a).toFloat()
                val cy = kotlin.math.sin(a).toFloat()
                drawLine(
                    color,
                    Offset(w * (0.5f + cx * 0.3f), h * (0.5f + cy * 0.3f)),
                    Offset(w * (0.5f + cx * 0.44f), h * (0.5f + cy * 0.44f)),
                    stroke,
                    StrokeCap.Round
                )
            }
        }
        Glyph.History -> {
            drawArc(color, 300f, 300f, false, Offset(w * 0.12f, h * 0.12f), Size(w * 0.76f, h * 0.76f), style = s)
            line(0.5f, 0.3f, 0.5f, 0.52f)
            line(0.5f, 0.52f, 0.66f, 0.62f)
            line(0.12f, 0.2f, 0.16f, 0.4f)
        }
    }
}

@Composable
fun ToolButton(
    glyph: Glyph,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = BlueText
) {
    val container by animateColorAsState(if (active) BlueTint else Carbon700, Motion.short(), label = "tool")
    Column(
        modifier
            .clip(rememberChamfer(8.dp))
            .background(container)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        GlyphIcon(glyph, if (active) tint else TextHigh)
        Text(label, style = GameDeckTheme.type.labelSmall, color = if (active) TextHigh else TextMid)
    }
}
