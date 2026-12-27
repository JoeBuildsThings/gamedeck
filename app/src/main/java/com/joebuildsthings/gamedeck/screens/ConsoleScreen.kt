package com.joebuildsthings.gamedeck.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joebuildsthings.gamedeck.core.detect.PlayTime
import com.joebuildsthings.gamedeck.core.sessions.SessionRecord
import com.joebuildsthings.gamedeck.core.telemetry.DeviceMath
import com.joebuildsthings.gamedeck.core.telemetry.DeviceReading
import com.joebuildsthings.gamedeck.overlay.panel.PanelRules
import com.joebuildsthings.gamedeck.ui.components.Meter
import com.joebuildsthings.gamedeck.ui.components.Text
import com.joebuildsthings.gamedeck.ui.theme.GameDeckTheme
import com.joebuildsthings.gamedeck.ui.theme.Line
import com.joebuildsthings.gamedeck.ui.theme.LocalTint
import com.joebuildsthings.gamedeck.ui.theme.Motion
import com.joebuildsthings.gamedeck.ui.theme.NumStyle
import com.joebuildsthings.gamedeck.ui.theme.TextLow
import com.joebuildsthings.gamedeck.ui.theme.TextMid
import kotlin.math.roundToInt

private const val START = 135f
private const val SWEEP = 270f

/** The phone itself, read once a second while this screen is open, and the last sessions. */
@Composable
fun BoxScope.ConsoleScreen(device: DeviceReading, sessions: List<SessionRecord>, onSession: (SessionRecord) -> Unit) {
    val tint = LocalTint.current
    val temp = device.batteryTempC
    val hot = PanelRules.isHot(temp)
    val level by animateFloatAsState(DeviceMath.heatFraction(temp), Motion.medium(), label = "temp")
    val light = if (hot) Color(0xFFFF7A2E) else tint.light

    Box(
        Modifier.align(Alignment.Center).size(150.dp).drawBehind {
            drawCircle(Color(0xD9000000), size.width / 2)
            val stroke = Stroke(7.dp.toPx(), cap = StrokeCap.Butt)
            val inset = 9.dp.toPx()
            val area = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2)
            drawArc(Color(0xFF303336), START, SWEEP, false, Offset(inset, inset), area, style = stroke)
            drawArc(light, START, SWEEP * level, false, Offset(inset, inset), area, style = stroke)
        },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (temp > 0f) "${temp.roundToInt()}°C" else "N/A", style = NumStyle.Huge)
            Text("Battery temp", style = GameDeckTheme.type.small, color = TextMid)
        }
    }

    Column(Modifier.align(Alignment.CenterStart).padding(start = 24.dp, top = 18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        val clock = device.cpuMhz?.takeIf { it >= 100 }
        Meter("CPU clock", clock?.let { "${PanelRules.ghz(it)} GHz" } ?: "N/A", if (clock == null) 0f else (device.cpuClockPercent ?: 0) / 100f)
        Meter("RAM", device.ramPercent?.let { "$it%" } ?: "N/A", (device.ramPercent ?: 0) / 100f)
        Meter("Battery", "${device.batteryPercent}%", device.batteryPercent / 100f)
    }

    // The list reaches over the machine, so it brings its own darkness.
    Spacer(
        Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(330.dp)
            .background(Brush.horizontalGradient(0f to Color.Transparent, 0.3f to Color(0xE6000000), 1f to Color(0xF2000000)))
    )
    Column(Modifier.align(Alignment.TopEnd).padding(top = 58.dp, end = 20.dp).width(232.dp)) {
        Row(Modifier.fillMaxWidth().height(24.dp)) {
            Text("Recent sessions", style = GameDeckTheme.type.small, color = TextMid, modifier = Modifier.weight(1f))
            Text("FPS", style = GameDeckTheme.type.small, color = TextMid, textAlign = TextAlign.End, modifier = Modifier.width(44.dp))
            Text("Max temp", style = GameDeckTheme.type.small, color = TextMid, textAlign = TextAlign.End, modifier = Modifier.width(62.dp))
        }
        if (sessions.isEmpty()) Text("No sessions yet", color = TextMid, modifier = Modifier.padding(top = 12.dp))
        for (record in sessions.take(4)) {
            Row(
                Modifier.fillMaxWidth().height(54.dp).clickable { onSession(record) }
                    .drawBehind { drawLine(Line, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(record.label, style = GameDeckTheme.type.row, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(PlayTime.format(record.durationMs), style = GameDeckTheme.type.small, color = TextLow)
                }
                Text(record.reportedAvgFps?.roundToInt()?.toString() ?: "N/A", style = NumStyle.Medium, textAlign = TextAlign.End, modifier = Modifier.width(44.dp))
                Text(
                    "${record.peakTempC.roundToInt()}°C", style = NumStyle.Medium, textAlign = TextAlign.End, modifier = Modifier.width(62.dp),
                    color = if (PanelRules.isHot(record.peakTempC)) Color(0xFFFF7A2E) else Color.White
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
