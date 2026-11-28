package com.joebuildsthings.gamedeck.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.joebuildsthings.gamedeck.ui.theme.AccentRed
import com.joebuildsthings.gamedeck.ui.theme.LineDark
import com.joebuildsthings.gamedeck.ui.theme.PanelDark
import kotlin.math.roundToInt

class ChamferedHudShape(private val cutDp: Dp = 10.dp) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val cut = with(density) { cutDp.toPx() }.coerceAtMost(size.minDimension / 2f)
        val path = Path().apply {
            moveTo(cut, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width, size.height - cut)
            lineTo(size.width - cut, size.height)
            lineTo(0f, size.height)
            lineTo(0f, cut)
            close()
        }
        return Outline.Generic(path)
    }
}

@Composable
fun MechaFrame(
    accentColor: Color,
    bgColor: Color = PanelDark,
    cutDp: Dp = 10.dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = remember(cutDp) { ChamferedHudShape(cutDp) }
    Box(
        modifier = modifier
            .clip(shape)
            .background(bgColor)
            .border(1.dp, accentColor.copy(alpha = 0.45f), shape)
            .drawWithContent {
                drawContent()
                val cut = cutDp.toPx().coerceAtMost(size.minDimension / 2f)
                val stroke = 2.dp.toPx()
                val tick = 14.dp.toPx()
                drawLine(accentColor, Offset(cut, 0f), Offset(cut + tick, 0f), stroke)
                drawLine(accentColor, Offset(0f, cut), Offset(cut, 0f), stroke)
                drawLine(accentColor, Offset(0f, cut), Offset(0f, cut + tick), stroke)
                drawLine(
                    accentColor,
                    Offset(size.width - cut - tick, size.height),
                    Offset(size.width - cut, size.height),
                    stroke
                )
                drawLine(
                    accentColor,
                    Offset(size.width - cut, size.height),
                    Offset(size.width, size.height - cut),
                    stroke
                )
                drawLine(
                    accentColor,
                    Offset(size.width, size.height - cut - tick),
                    Offset(size.width, size.height - cut),
                    stroke
                )
            },
        content = content
    )
}

@Composable
fun SegmentedLoadBar(
    percent: Int,
    accentColor: Color,
    segments: Int = 10,
    modifier: Modifier = Modifier
) {
    val litCount = ((percent.coerceIn(0, 100) / 100f) * segments).roundToInt()
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until segments) {
            val active = i < litCount
            val segColor = when {
                !active -> LineDark
                i >= segments - 2 && percent > 85 -> AccentRed
                else -> accentColor
            }
            Box(
                Modifier
                    .weight(1f)
                    .height(6.dp)
                    .background(segColor)
            )
        }
    }
}
