package com.joebuildsthings.gamedeck.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.joebuildsthings.gamedeck.ui.theme.BlueFill
import com.joebuildsthings.gamedeck.ui.theme.BlueTint
import com.joebuildsthings.gamedeck.ui.theme.Carbon600
import com.joebuildsthings.gamedeck.ui.theme.Carbon700
import com.joebuildsthings.gamedeck.ui.theme.Carbon800
import com.joebuildsthings.gamedeck.ui.theme.Carbon900
import com.joebuildsthings.gamedeck.ui.theme.Cyan
import com.joebuildsthings.gamedeck.ui.theme.Danger
import com.joebuildsthings.gamedeck.ui.theme.GameDeckTheme
import com.joebuildsthings.gamedeck.ui.theme.Motion
import com.joebuildsthings.gamedeck.ui.theme.NumStyle
import com.joebuildsthings.gamedeck.ui.theme.Signature
import com.joebuildsthings.gamedeck.ui.theme.TextHigh
import com.joebuildsthings.gamedeck.ui.theme.TextLow
import com.joebuildsthings.gamedeck.ui.theme.TextMid

private fun outlinePath(outline: Outline): Path = when (outline) {
    is Outline.Generic -> outline.path
    is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
    is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
}

/**
 * Lit edge: two wide translucent strokes for the halo and a crisp blue to cyan stroke on top.
 * Plain strokes are cheap to draw every frame, unlike a blur mask filter.
 */
fun Modifier.glowBorder(
    color: Color = Signature,
    shape: Shape,
    glow: Dp = 10.dp,
    stroke: Dp = 1.5.dp,
    intensity: Float = 1f
): Modifier = this.drawWithCache {
    val path = outlinePath(shape.createOutline(size, layoutDirection, this))
    val strokePx = stroke.toPx()
    val glowPx = glow.toPx()
    val edge = Brush.linearGradient(listOf(color, Cyan, color), Offset.Zero, Offset(size.width, size.height))
    onDrawWithContent {
        if (intensity > 0f) {
            drawPath(path, color.copy(alpha = 0.08f * intensity), style = Stroke(glowPx))
            drawPath(path, color.copy(alpha = 0.16f * intensity), style = Stroke(glowPx * 0.45f))
        }
        drawContent()
        drawPath(path, edge, alpha = 0.3f + 0.7f * intensity, style = Stroke(strokePx))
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

/**
 * Angular panel lines over a deep navy field with a blue core light, in the style of
 * gaming phone game modes. Paths are built once per size and drawn without animation.
 */
fun Modifier.mechaBackdrop(): Modifier = this.drawWithCache {
    val w = size.width
    val h = size.height
    val c = Offset(w / 2f, h / 2f)
    val plates = Path().apply {
        // Left and right bracket plates around the centre.
        moveTo(w * 0.30f, 0f); lineTo(w * 0.36f, h * 0.14f); lineTo(w * 0.36f, h * 0.86f); lineTo(w * 0.30f, h)
        moveTo(w * 0.70f, 0f); lineTo(w * 0.64f, h * 0.14f); lineTo(w * 0.64f, h * 0.86f); lineTo(w * 0.70f, h)
        // Diagonal struts from the corners toward the core.
        moveTo(0f, h * 0.22f); lineTo(w * 0.18f, h * 0.22f); lineTo(w * 0.30f, h * 0.40f)
        moveTo(0f, h * 0.78f); lineTo(w * 0.18f, h * 0.78f); lineTo(w * 0.30f, h * 0.60f)
        moveTo(w, h * 0.22f); lineTo(w * 0.82f, h * 0.22f); lineTo(w * 0.70f, h * 0.40f)
        moveTo(w, h * 0.78f); lineTo(w * 0.82f, h * 0.78f); lineTo(w * 0.70f, h * 0.60f)
        // Horizon line through the core.
        moveTo(w * 0.36f, h * 0.5f); lineTo(w * 0.40f, h * 0.5f)
        moveTo(w * 0.60f, h * 0.5f); lineTo(w * 0.64f, h * 0.5f)
    }
    val core = Brush.radialGradient(listOf(Signature.copy(alpha = 0.20f), Color.Transparent), c, h * 0.75f)
    val edge = Brush.verticalGradient(listOf(Carbon900, Color.Transparent, Carbon900))
    onDrawBehind {
        drawRect(Carbon900)
        drawRect(core)
        drawPath(plates, Carbon600, style = Stroke(1.5.dp.toPx(), join = StrokeJoin.Miter))
        drawPath(plates, Signature.copy(alpha = 0.10f), style = Stroke(5.dp.toPx(), join = StrokeJoin.Miter))
        drawRect(edge, alpha = 0.6f)
    }
}

/** Ring gauge: value inside, label beneath. */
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
                drawArc(color, -90f, 360f * animated, false, Offset(inset, inset), arcSize, style = Stroke(w, cap = StrokeCap.Round))
            }
            Text(value, style = NumStyle.Small.copy(fontSize = NumStyle.Small.fontSize * 0.82f), color = TextHigh, maxLines = 1)
        }
        Text(label, style = GameDeckTheme.type.labelSmall, color = TextLow, maxLines = 1)
    }
}

/** GameDeck's own mark: the controller silhouette from the app icon, inside a hexagon. */
private const val MARK_PATH = "M40,36 H68 C76.5,36 81.5,42 82.5,50 L84.5,62 C85.3,68 80.5,72 75.5,70.5 L69,63 H39 L32.5,70.5 C27.5,72 22.7,68 23.5,62 L25.5,50 C26.5,42 31.5,36 40,36 Z"

/**
 * Central emblem with HUD rings. Static between game switches; [turn] animates the rings
 * a short way when the selected game changes, so nothing redraws while the lobby is idle.
 * Paths, brushes and tick positions are built once per size; only the rotation is read
 * while drawing.
 */
@Composable
fun Emblem(turn: Float, modifier: Modifier = Modifier) {
    val rotation by animateFloatAsState(turn, Motion.medium(), label = "emblemTurn")
    val mark = remember { PathParser().parsePathString(MARK_PATH).toPath() }
    Spacer(
        modifier.drawWithCache {
            val r = size.minDimension / 2f
            val c = Offset(size.width / 2f, size.height / 2f)
            val glow = Brush.radialGradient(listOf(Signature.copy(alpha = 0.25f), Color.Transparent), c, r)
            val rim = Stroke(1.dp.toPx())
            val majorTick = Signature.copy(alpha = 0.7f)
            val majorWidth = 2.dp.toPx()
            val minorWidth = 1.dp.toPx()
            val tickStart = FloatArray(TICKS * 2)
            val tickEnd = FloatArray(TICKS * 2)
            for (i in 0 until TICKS) {
                val a = Math.toRadians(i * 5.0)
                val len = if (i % 6 == 0) 0.07f else 0.035f
                val cos = kotlin.math.cos(a).toFloat()
                val sin = kotlin.math.sin(a).toFloat()
                tickStart[i * 2] = c.x + cos * r * 0.9f
                tickStart[i * 2 + 1] = c.y + sin * r * 0.9f
                tickEnd[i * 2] = c.x + cos * r * (0.9f - len)
                tickEnd[i * 2 + 1] = c.y + sin * r * (0.9f - len)
            }
            val arcSize = Size(r * 1.5f, r * 1.5f)
            val arcTopLeft = Offset(c.x - r * 0.75f, c.y - r * 0.75f)
            val arcStroke = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
            val dashed = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 7.dp.toPx())))
            val hr = r * 0.46f
            val hex = Path().apply {
                for (i in 0..5) {
                    val a = Math.toRadians(60.0 * i - 90.0)
                    val x = c.x + kotlin.math.cos(a).toFloat() * hr
                    val y = c.y + kotlin.math.sin(a).toFloat() * hr
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            val hexFill = Brush.radialGradient(listOf(BlueTint, Carbon900), c, hr)
            val hexHalo = Stroke(10.dp.toPx())
            val hexEdge = Brush.linearGradient(listOf(Signature, Cyan, Signature))
            val hexStroke = Stroke(2.dp.toPx())
            val markBrush = Brush.verticalGradient(listOf(Cyan, Signature), 36f, 72f)
            // Controller mark, scaled from its 108 unit icon grid.
            val markScale = hr * 1.1f / 62f
            onDrawBehind {
                drawCircle(glow, radius = r)
                drawCircle(Carbon600, radius = r * 0.97f, style = rim)
                rotate(rotation, c) {
                    for (i in 0 until TICKS) {
                        val major = i % 6 == 0
                        drawLine(
                            if (major) majorTick else Carbon600,
                            Offset(tickStart[i * 2], tickStart[i * 2 + 1]),
                            Offset(tickEnd[i * 2], tickEnd[i * 2 + 1]),
                            if (major) majorWidth else minorWidth
                        )
                    }
                    drawArc(Signature, 200f, 80f, false, arcTopLeft, arcSize, style = arcStroke)
                    drawArc(Cyan.copy(alpha = 0.7f), 20f, 50f, false, arcTopLeft, arcSize, style = arcStroke)
                }
                rotate(-rotation * 0.6f, c) {
                    drawCircle(Signature.copy(alpha = 0.4f), radius = r * 0.62f, style = dashed)
                }
                drawPath(hex, hexFill)
                drawPath(hex, Signature.copy(alpha = 0.18f), style = hexHalo)
                drawPath(hex, hexEdge, style = hexStroke)
                translate(c.x - 54f * markScale, c.y - 54f * markScale) {
                    scale(markScale, markScale, pivot = Offset.Zero) {
                        drawPath(mark, markBrush)
                    }
                }
            }
        }
    )
}

private const val TICKS = 72

/** Simple line chart for FPS and temperature history. The path is rebuilt only when the data or size changes. */
@Composable
fun LineChart(values: List<Float>, modifier: Modifier = Modifier, color: Color = Cyan, minValue: Float? = null, maxValue: Float? = null) {
    Spacer(
        modifier.drawWithCache {
            val baseline = 1.dp.toPx()
            if (values.size < 2) {
                return@drawWithCache onDrawBehind {
                    drawLine(Carbon600, Offset(0f, size.height), Offset(size.width, size.height), baseline)
                }
            }
            val lo = minValue ?: values.min()
            val hi = (maxValue ?: values.max()).let { if (it - lo < 1f) lo + 1f else it }
            val step = size.width / (values.size - 1)
            val line = Path()
            values.forEachIndexed { i, v ->
                val x = i * step
                val y = size.height - ((v - lo) / (hi - lo)).coerceIn(0f, 1f) * size.height
                if (i == 0) line.moveTo(x, y) else line.lineTo(x, y)
            }
            val fill = Path().apply {
                addPath(line)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            val fillBrush = Brush.verticalGradient(listOf(color.copy(alpha = 0.25f), Color.Transparent))
            val lineStroke = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            onDrawBehind {
                drawLine(Carbon600, Offset(0f, size.height), Offset(size.width, size.height), baseline)
                drawPath(fill, fillBrush)
                drawPath(line, color, style = lineStroke)
            }
        }
    )
}

/** Primary action with chevrons, the gaming phone "start" control. */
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
        Text(text, style = GameDeckTheme.type.titleMedium, color = Color.White)
    }
}

/** Square icon button that sits next to the primary action or in a toolbar. [label] is read by screen readers. */
@Composable
fun SquareGlyphButton(
    glyph: Glyph,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 50.dp,
    lit: Float = 0.4f
) {
    val shape = rememberCutCorner(10.dp)
    Box(
        modifier
            .size(size)
            .glowBorder(Signature, shape, intensity = lit)
            .clip(shape)
            .background(BlueTint)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        GlyphIcon(glyph, TextHigh)
    }
}

/**
 * Bottom tabs with slanted outer ends; the selected tab is lit. A positive entry in [badges]
 * shows that count in a Danger badge beside the tab's label.
 */
@Composable
fun AngledTabs(
    labels: List<String>,
    glyphs: List<Glyph>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    badges: List<Int> = emptyList(),
    tabWidth: Dp = 184.dp
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        labels.forEachIndexed { index, label ->
            val on = index == selected
            val shape = remember(index, labels.size) { SlantShape(slantLeft = index == 0, slantRight = index == labels.lastIndex) }
            Row(
                Modifier
                    .width(tabWidth)
                    .height(42.dp)
                    .glowBorder(Signature, shape, glow = 8.dp, intensity = if (on) 1f else 0f)
                    .clip(shape)
                    .background(if (on) Brush.verticalGradient(listOf(Signature.copy(alpha = 0.5f), BlueTint)) else Brush.verticalGradient(listOf(Carbon800, Carbon800)))
                    .clickable { onSelect(index) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlyphIcon(glyphs[index], if (on) TextHigh else TextMid, size = 18.dp)
                Spacer(Modifier.width(8.dp))
                Text(label, style = GameDeckTheme.type.labelLarge, color = if (on) TextHigh else TextMid)
                val badge = badges.getOrElse(index) { 0 }
                if (badge > 0) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (badge > 99) "99+" else badge.toString(),
                        style = NumStyle.Small,
                        color = Carbon900,
                        modifier = Modifier
                            .clip(rememberCutCorner(4.dp))
                            .background(Danger)
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}

/** Slants only the outer ends of the tab row, so interior edges stay square and meet flush. */
private class SlantShape(private val slantLeft: Boolean, private val slantRight: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val s = size.height * 0.6f
        val topLeft = if (slantLeft) s else 0f
        val topRight = if (slantRight) size.width - s else size.width
        return Outline.Generic(Path().apply {
            moveTo(topLeft, 0f); lineTo(topRight, 0f); lineTo(size.width, size.height); lineTo(0f, size.height)
            close()
        })
    }
}

@Composable
fun AppIcon(bitmap: Bitmap?, size: Dp, modifier: Modifier = Modifier) {
    val image = remember(bitmap) { bitmap?.asImageBitmap() }
    if (image != null) {
        Image(image, contentDescription = null, modifier = modifier.size(size).clip(rememberCutCorner(size * 0.2f)))
    } else {
        Box(modifier.size(size).clip(rememberCutCorner(size * 0.2f)).background(Carbon700))
    }
}

/** Square tool toggle for the in game sidebar and game settings. */
@Composable
fun ToolTile(
    glyph: Glyph,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Cyan,
    locked: Boolean = false
) {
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
        GlyphIcon(glyph, if (active) tint else if (locked) TextLow else TextHigh)
        Text(
            label,
            style = GameDeckTheme.type.labelSmall,
            color = if (active) TextHigh else if (locked) TextLow else TextMid,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
