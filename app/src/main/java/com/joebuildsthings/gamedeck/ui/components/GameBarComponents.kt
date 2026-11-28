package com.joebuildsthings.gamedeck.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joebuildsthings.gamedeck.core.state.PerfProfile
import com.joebuildsthings.gamedeck.ui.theme.BgDark
import com.joebuildsthings.gamedeck.ui.theme.GlassStroke
import com.joebuildsthings.gamedeck.ui.theme.GridLine
import com.joebuildsthings.gamedeck.ui.theme.InkLight
import com.joebuildsthings.gamedeck.ui.theme.LineDark
import com.joebuildsthings.gamedeck.ui.theme.MutedGrey
import com.joebuildsthings.gamedeck.ui.theme.PanelDark

/** Dark tactical backdrop: faint grid plus an accent glow bleeding in from the top. */
fun Modifier.gamingBackdrop(accent: Color): Modifier = this.drawBehind {
    drawRect(BgDark)
    drawRect(
        Brush.radialGradient(
            colors = listOf(accent.copy(alpha = 0.22f), Color.Transparent),
            center = Offset(size.width * 0.5f, 0f),
            radius = size.width * 0.9f
        )
    )
    val step = 24.dp.toPx()
    var x = 0f
    while (x < size.width) {
        drawLine(GridLine, Offset(x, 0f), Offset(x, size.height), 1f)
        x += step
    }
    var y = 0f
    while (y < size.height) {
        drawLine(GridLine, Offset(0f, y), Offset(size.width, y), 1f)
        y += step
    }
}

/** Parallelogram used by the profile selector segments. */
class SkewShape(private val skew: Dp = 10.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val s = with(density) { skew.toPx() }.coerceAtMost(size.width / 3f)
        return Outline.Generic(Path().apply {
            moveTo(s, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width - s, size.height)
            lineTo(0f, size.height)
            close()
        })
    }
}

/** Animated light strip with a sweeping highlight, like the RGB bar on a gaming phone back. */
@Composable
fun NeonStrip(accent: Color, modifier: Modifier = Modifier, thickness: Dp = 2.dp) {
    val transition = rememberInfiniteTransition(label = "strip")
    val sweep by transition.animateFloat(
        initialValue = -0.3f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "sweep"
    )
    Canvas(modifier.fillMaxWidth().height(thickness)) {
        drawRect(accent.copy(alpha = 0.25f))
        val w = size.width * 0.3f
        val start = size.width * sweep - w / 2f
        drawRect(
            Brush.horizontalGradient(
                colors = listOf(Color.Transparent, accent, Color.White, accent, Color.Transparent),
                startX = start,
                endX = start + w
            )
        )
    }
}

@Composable
fun PulsingDot(color: Color, modifier: Modifier = Modifier, size: Dp = 8.dp) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val a by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "alpha"
    )
    Box(
        modifier
            .size(size)
            .alpha(a)
            .clip(CircleShape)
            .background(color)
    )
}

/**
 * 240 degree arc gauge with a glow pass. [fraction] is 0..1; value text sits in the middle.
 */
@Composable
fun NeonGauge(
    fraction: Float,
    value: String,
    unit: String,
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    diameter: Dp = 96.dp,
    valueSize: Int = 22
) {
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "gauge"
    )
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = size.minDimension * 0.08f
                val inset = stroke * 1.6f
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                val topLeft = Offset(inset, inset)
                drawArc(LineDark, 150f, 240f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                if (animated > 0f) {
                    drawArc(
                        color.copy(alpha = 0.25f), 150f, 240f * animated, false, topLeft, arcSize,
                        style = Stroke(stroke * 2.4f, cap = StrokeCap.Round)
                    )
                    drawArc(
                        Brush.sweepGradient(listOf(color.copy(alpha = 0.6f), color, Color.White, color)),
                        150f, 240f * animated, false, topLeft, arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round)
                    )
                }
                drawTicks(color, inset)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = value,
                    color = InkLight,
                    fontSize = valueSize.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = unit,
                    color = color,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
        Text(
            text = label,
            color = MutedGrey,
            fontSize = 9.sp,
            letterSpacing = 1.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

private fun DrawScope.drawTicks(color: Color, inset: Float) {
    val r = size.minDimension / 2f
    val c = center
    for (i in 0..12) {
        val deg = 150f + i * 20f
        val rad = Math.toRadians(deg.toDouble())
        val outer = r - inset * 0.25f
        val inner = outer - inset * 0.35f
        val cos = kotlin.math.cos(rad).toFloat()
        val sin = kotlin.math.sin(rad).toFloat()
        drawLine(
            color.copy(alpha = 0.35f),
            Offset(c.x + cos * inner, c.y + sin * inner),
            Offset(c.x + cos * outer, c.y + sin * outer),
            1.5f
        )
    }
}

/** Three-way performance profile selector built from skewed segments. */
@Composable
fun ProfileSelector(
    selected: PerfProfile,
    accent: Color,
    onSelect: (PerfProfile) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        PerfProfile.entries.forEach { profile ->
            val isOn = profile == selected
            val bg by animateColorAsState(
                if (isOn) accent.copy(alpha = 0.28f) else PanelDark,
                label = "segBg"
            )
            val shape = SkewShape(if (compact) 6.dp else 10.dp)
            Box(
                Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(bg)
                    .border(1.dp, if (isOn) accent else GlassStroke, shape)
                    .clickable { onSelect(profile) }
                    .padding(vertical = if (compact) 6.dp else 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = profile.title,
                        color = if (isOn) InkLight else MutedGrey,
                        fontSize = if (compact) 9.sp else 11.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    if (!compact) {
                        Text(
                            text = profile.tagline.uppercase(),
                            color = if (isOn) accent else MutedGrey,
                            fontSize = 8.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}

enum class TileGlyph { RETICLE, LOCK, RESET, POWER, COLLAPSE }

/** Square quick-toggle tile for the game bar grid. */
@Composable
fun GameBarTile(
    label: String,
    glyph: TileGlyph,
    active: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tint = if (active) accent else InkLight.copy(alpha = 0.8f)
    MechaFrame(
        accentColor = if (active) accent else LineDark,
        bgColor = if (active) accent.copy(alpha = 0.18f) else PanelDark,
        cutDp = 8.dp,
        modifier = modifier.clickable { onClick() }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Canvas(Modifier.size(20.dp)) { drawGlyph(glyph, tint) }
            Text(
                text = label,
                color = tint,
                fontSize = 8.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.8.sp,
                textAlign = TextAlign.Center,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

private fun DrawScope.drawGlyph(glyph: TileGlyph, color: Color) {
    val w = size.width
    val h = size.height
    val s = Stroke(width = w * 0.1f, cap = StrokeCap.Round)
    when (glyph) {
        TileGlyph.RETICLE -> {
            drawCircle(color, radius = w * 0.32f, style = s)
            drawLine(color, Offset(w / 2, 0f), Offset(w / 2, h * 0.3f), s.width, StrokeCap.Round)
            drawLine(color, Offset(w / 2, h * 0.7f), Offset(w / 2, h), s.width, StrokeCap.Round)
            drawLine(color, Offset(0f, h / 2), Offset(w * 0.3f, h / 2), s.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.7f, h / 2), Offset(w, h / 2), s.width, StrokeCap.Round)
        }
        TileGlyph.LOCK -> {
            drawRect(color, Offset(w * 0.18f, h * 0.45f), Size(w * 0.64f, h * 0.5f), style = s)
            drawArc(color, 180f, 180f, false, Offset(w * 0.3f, h * 0.1f), Size(w * 0.4f, h * 0.7f), style = s)
        }
        TileGlyph.RESET -> {
            drawArc(color, 40f, 290f, false, Offset(w * 0.12f, h * 0.12f), Size(w * 0.76f, h * 0.76f), style = s)
            drawLine(color, Offset(w * 0.82f, h * 0.18f), Offset(w * 0.82f, h * 0.42f), s.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.82f, h * 0.42f), Offset(w * 0.58f, h * 0.42f), s.width, StrokeCap.Round)
        }
        TileGlyph.POWER -> {
            drawArc(color, 300f, 300f, false, Offset(w * 0.12f, h * 0.16f), Size(w * 0.76f, h * 0.76f), style = s)
            drawLine(color, Offset(w / 2, h * 0.05f), Offset(w / 2, h * 0.5f), s.width, StrokeCap.Round)
        }
        TileGlyph.COLLAPSE -> {
            drawLine(color, Offset(w * 0.65f, h * 0.15f), Offset(w * 0.3f, h / 2), s.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.3f, h / 2), Offset(w * 0.65f, h * 0.85f), s.width, StrokeCap.Round)
        }
    }
}

/** Segmented bar with an accent label; used for battery and RAM in the bar panel. */
@Composable
fun LabeledBar(label: String, value: String, percent: Int, accent: Color, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = MutedGrey, fontSize = 9.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            Text(value, color = accent, fontSize = 9.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
        }
        SegmentedLoadBar(percent = percent, accentColor = accent, segments = 16, modifier = Modifier.fillMaxWidth())
    }
}
