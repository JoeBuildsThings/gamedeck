package com.joebuildsthings.gamedeck.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joebuildsthings.gamedeck.ui.icons.Icon
import com.joebuildsthings.gamedeck.ui.theme.GameDeckTheme
import com.joebuildsthings.gamedeck.ui.theme.Line
import com.joebuildsthings.gamedeck.ui.theme.LocalTint
import com.joebuildsthings.gamedeck.ui.theme.Motion
import com.joebuildsthings.gamedeck.ui.theme.NumStyle
import com.joebuildsthings.gamedeck.ui.theme.Raised
import com.joebuildsthings.gamedeck.ui.theme.Surface
import com.joebuildsthings.gamedeck.ui.theme.TextHigh
import com.joebuildsthings.gamedeck.ui.theme.TextLow
import com.joebuildsthings.gamedeck.ui.theme.TextMid
import com.joebuildsthings.gamedeck.ui.theme.Tint

/** All four corners cut, as on the Start button. */
val CutShape: Shape = GenericShape { size, _ ->
    val c = size.height * 0.22f
    moveTo(c, 0f); lineTo(size.width - c, 0f); lineTo(size.width, c); lineTo(size.width, size.height - c)
    lineTo(size.width - c, size.height); lineTo(c, size.height); lineTo(0f, size.height - c); lineTo(0f, c); close()
}

/** Top left and bottom right cut, as on the in game panel. */
val PlateShape: Shape = GenericShape { size, _ ->
    val c = minOf(size.height * 0.4f, 34f)
    moveTo(c, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height - c); lineTo(size.width - c, size.height)
    lineTo(0f, size.height); lineTo(0f, c); close()
}

val HexShape: Shape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    moveTo(w / 2, 0f); lineTo(w, h * 0.25f); lineTo(w, h * 0.75f); lineTo(w / 2, h); lineTo(0f, h * 0.75f); lineTo(0f, h * 0.25f); close()
}

fun litBrush(tint: Tint): Brush = Brush.verticalGradient(listOf(tint.base.copy(alpha = 0.92f), tint.deep))

@Composable
fun Mark(icon: Icon, size: Dp, color: Color, modifier: Modifier = Modifier) {
    Spacer(
        modifier.size(size).drawWithCache {
            val path = icon.path(this.size.width).asComposePath()
            onDrawBehind { drawPath(path, color) }
        }
    )
}

@Composable
fun AppIcon(bitmap: Bitmap?, size: Dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(size * 0.23f)
    val image = remember(bitmap) { bitmap?.asImageBitmap() }
    if (image != null) {
        Image(image, contentDescription = null, modifier = modifier.size(size).clip(shape), contentScale = ContentScale.Crop)
    } else {
        Box(modifier.size(size).clip(shape).background(Raised))
    }
}

/** A bare icon with a full size touch area. */
@Composable
fun IconButton(icon: Icon, name: String, onClick: () -> Unit, modifier: Modifier = Modifier, iconSize: Dp = 22.dp) {
    Box(
        modifier.size(44.dp).clip(CutShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = name },
        contentAlignment = Alignment.Center
    ) { Mark(icon, iconSize, TextHigh) }
}

@Composable
fun StartButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tint = LocalTint.current
    val press = remember { MutableInteractionSource() }
    val down by press.collectIsPressedAsState()
    val give by animateFloatAsState(if (down) 0.96f else 1f, Motion.short(), label = "start")
    Box(
        modifier
            .scale(give)
            .drawBehind {
                // A soft halo, drawn as one gradient instead of a blur.
                val r = size.width * 0.5f
                scale(1.24f, 0.62f) { drawCircle(Brush.radialGradient(0.5f to tint.base.copy(alpha = 0.42f), 1f to Color.Transparent, radius = r), r) }
            }
            .clip(CutShape)
            .background(litBrush(tint))
            .border(1.2.dp, tint.light, CutShape)
            .clickable(press, indication = null, role = Role.Button, onClick = onClick)
            .drawWithCache {
                val u = 1.dp.toPx()
                val stroke = Stroke(2.4f * u)
                fun chevron(x: Float, way: Float) = Path().apply {
                    moveTo(x, size.height / 2 - 6 * u); lineTo(x + way * 6 * u, size.height / 2); lineTo(x, size.height / 2 + 6 * u)
                }
                val marks = listOf(
                    chevron(14 * u, 1f) to 0.5f, chevron(21 * u, 1f) to 1f,
                    chevron(size.width - 14 * u, -1f) to 0.5f, chevron(size.width - 21 * u, -1f) to 1f
                )
                onDrawBehind { marks.forEach { (path, alpha) -> drawPath(path, Color.White, alpha, stroke) } }
            },
        contentAlignment = Alignment.Center
    ) { Text(text, style = GameDeckTheme.type.button) }
}

/** A function of the chosen game. The light rises into it when it switches on. */
@Composable
fun HexToggle(icon: Icon, name: String, on: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val tint = LocalTint.current
    val level by animateFloatAsState(if (on) 1f else 0f, Motion.medium(), label = name)
    Column(
        modifier.width(55.dp).toggleable(on, role = Role.Switch, onValueChange = { onToggle() }).padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .width(34.dp).height(38.dp)
                .clip(HexShape)
                .background(Raised)
                .drawBehind {
                    val top = size.height * (1 - level)
                    drawRect(litBrush(tint), Offset(0f, top), Size(size.width, size.height - top))
                }
                .border(1.1.dp, if (on) tint.light else Color(0xFF4A5057), HexShape),
            contentAlignment = Alignment.Center
        ) { Mark(icon, 17.dp, if (on) Color.White else TextMid) }
        Spacer(Modifier.height(4.dp))
        Text(name, style = GameDeckTheme.type.small, color = if (on) TextHigh else TextMid, maxLines = 1)
    }
}

@Composable
fun HexButton(icon: Icon, name: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tint = LocalTint.current
    Box(
        modifier.width(46.dp).height(50.dp).clip(HexShape).background(Color(0xEB101215)).border(1.4.dp, tint.light, HexShape)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = name },
        contentAlignment = Alignment.Center
    ) { Mark(icon, 20.dp, Color.White) }
}

/** The two halves of the plate at the bottom of the lobby. */
@Composable
fun PlateTabs(tabs: List<Pair<Icon, String>>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val tint = LocalTint.current
    Row(
        modifier
            .width(244.dp).height(40.dp)
            .clip(GenericShape { size, _ ->
                val c = size.height * 0.56f
                moveTo(c, 0f); lineTo(size.width - c, 0f); lineTo(size.width, size.height); lineTo(0f, size.height); close()
            })
            .background(Brush.verticalGradient(listOf(Color(0xFF2B2D30), Color(0xFF151618))))
    ) {
        tabs.forEachIndexed { i, (icon, name) ->
            val on = i == selected
            Row(
                Modifier.weight(1f).fillMaxHeight()
                    .then(if (on) Modifier.background(litBrush(tint)) else Modifier)
                    .selectable(on, role = Role.Tab, onClick = { onSelect(i) })
                    .padding(start = if (i == 0) 16.dp else 0.dp, end = if (i == tabs.lastIndex) 16.dp else 0.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Mark(icon, 17.dp, if (on) Color.White else TextMid)
                Spacer(Modifier.width(7.dp))
                Text(name, color = if (on) Color.White else TextMid)
            }
        }
    }
}

/** The slanted switch from the in game panel. */
@Composable
fun SlantSwitch(on: Boolean, modifier: Modifier = Modifier) {
    val tint = LocalTint.current
    val level by animateFloatAsState(if (on) 1f else 0f, Motion.short(), label = "switch")
    Spacer(
        modifier.width(49.dp).height(18.dp).drawWithCache {
            val lean = 7.dp.toPx()
            fun slant(wide: Float) = Path().apply {
                moveTo(lean, 0f); lineTo(lean + wide, 0f); lineTo(wide, size.height); lineTo(0f, size.height); close()
            }
            val track = slant(size.width - lean)
            val half = (size.width - lean) / 2
            val knob = slant(half)
            val light = litBrush(tint)
            onDrawBehind {
                drawPath(track, Color(0xFF3A3C3F))
                drawPath(track, light, alpha = level)
                translate(left = half * level) { drawPath(knob, if (on) Color.White else TextMid) }
            }
        }
    )
}

@Composable
fun Choices(name: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, note: String = "") {
    val tint = LocalTint.current
    Column(modifier) {
        Row {
            Text(name, color = TextMid, modifier = Modifier.weight(1f))
            Text(note, color = TextLow)
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().height(40.dp).background(Surface).border(1.dp, Line)) {
            options.forEachIndexed { i, option ->
                val on = enabled && i == selected
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .then(if (on) Modifier.background(litBrush(tint)) else Modifier)
                        .selectable(on, enabled = enabled, role = Role.RadioButton, onClick = { onSelect(i) }),
                    contentAlignment = Alignment.Center
                ) { Text(option, style = GameDeckTheme.type.row, color = if (on) Color.White else if (enabled) TextMid else Color(0xFF55585B)) }
            }
        }
    }
}

/** One line of a list: a name on the left, anything on the right. */
@Composable
fun ListRow(name: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, end: @Composable RowScope.() -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .drawBehind { drawLine(Line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(name, style = GameDeckTheme.type.row, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        end()
    }
}

@Composable
fun SwitchRow(name: String, on: Boolean, onToggle: () -> Unit) {
    ListRow(name, Modifier.toggleable(on, role = Role.Switch, onValueChange = { onToggle() })) { SlantSwitch(on) }
}

/** A value that leads somewhere, or a lit button when the player still has to act. */
@Composable
fun StateRow(name: String, done: Boolean, doneText: String, actText: String, onClick: () -> Unit) {
    ListRow(name, onClick = onClick) {
        if (done) {
            Text(doneText, color = TextLow)
            Spacer(Modifier.width(8.dp))
            Mark(Icon.CHEVRON, 14.dp, TextLow)
        } else {
            SmallButton(actText, lit = true, onClick = onClick)
        }
    }
}

@Composable
fun SmallButton(text: String, modifier: Modifier = Modifier, lit: Boolean = false, icon: Icon? = null, color: Color = Color.White, onClick: () -> Unit) {
    val tint = LocalTint.current
    Row(
        modifier.height(36.dp).clip(CutShape)
            .then(if (lit) Modifier.background(litBrush(tint)) else Modifier.background(Raised))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Mark(icon, 16.dp, color)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = color, maxLines = 1)
    }
}

/** A standing bar with its value beside it, as on the in game panel. */
@Composable
fun Meter(name: String, value: String, level: Float, hot: Boolean = false, modifier: Modifier = Modifier) {
    val filled by animateFloatAsState(level.coerceIn(0f, 1f), Motion.medium(), label = name)
    val top by animateColorAsState(if (hot) Color(0xFFFF7A2E) else Color(0xFFD6D8DA), Motion.medium(), label = "heat")
    Row(modifier.height(74.dp), verticalAlignment = Alignment.Bottom) {
        Spacer(
            Modifier.width(15.dp).fillMaxHeight().drawBehind {
                drawRect(Color(0xFF1A1B1D))
                val y = size.height * (1 - filled)
                drawRect(Brush.verticalGradient(listOf(top, if (hot) Color(0xFFC22A10) else Color(0xFF6D6F72)), startY = y), Offset(0f, y), Size(size.width, size.height - y))
                drawRect(Color.White, Offset(0f, y), Size(size.width, 1.6.dp.toPx()))
            }
        )
        Spacer(Modifier.width(8.dp))
        Column {
            Text(value, style = NumStyle.Large)
            Text(name, style = GameDeckTheme.type.small, color = TextMid)
        }
    }
}

/** Battery temperature through one session. Draws once and is kept until the data changes. */
@Composable
fun TempChart(values: List<Float>, minutes: Int, modifier: Modifier = Modifier) {
    val tint = Color(0xFFFF7A2E)
    val low = remember(values) { ((values.minOrNull() ?: 30f) / 5).toInt() * 5f }
    val high = remember(values) { maxOf(low + 10f, (kotlin.math.ceil((values.maxOrNull() ?: 40f) / 5.0) * 5).toFloat()) }
    Column(modifier) {
        Row(Modifier.weight(1f)) {
            Column(Modifier.fillMaxHeight().width(40.dp), verticalArrangement = Arrangement.SpaceBetween) {
                for (t in listOf(high, (high + low) / 2, low)) Text("${t.toInt()}°C", style = GameDeckTheme.type.small, color = TextLow)
            }
            Spacer(
                Modifier.weight(1f).fillMaxHeight().padding(vertical = 7.dp).drawWithCache {
                    val line = Path()
                    values.forEachIndexed { i, v ->
                        val x = if (values.size < 2) 0f else size.width * i / (values.size - 1)
                        val y = size.height * (1 - ((v - low) / (high - low)).coerceIn(0f, 1f))
                        if (i == 0) line.moveTo(x, y) else line.lineTo(x, y)
                    }
                    val stroke = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    onDrawBehind {
                        for (i in 0..2) {
                            val y = size.height * i / 2
                            drawLine(Line, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                        }
                        if (values.size > 1) drawPath(line, tint, style = stroke)
                    }
                }
            )
        }
        Row(Modifier.fillMaxWidth().padding(start = 40.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            for (i in 0..3) Text("${minutes * i / 3} min", style = GameDeckTheme.type.small, color = TextLow)
        }
    }
}
