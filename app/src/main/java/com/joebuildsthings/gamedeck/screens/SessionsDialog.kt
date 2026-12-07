package com.joebuildsthings.gamedeck.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.joebuildsthings.gamedeck.core.detect.PlayTime
import com.joebuildsthings.gamedeck.core.sessions.SessionRecord
import com.joebuildsthings.gamedeck.core.sessions.SessionStore
import com.joebuildsthings.gamedeck.ui.components.LineChart
import com.joebuildsthings.gamedeck.ui.components.Text
import com.joebuildsthings.gamedeck.ui.components.glowBorder
import com.joebuildsthings.gamedeck.ui.components.rememberCutCorner
import com.joebuildsthings.gamedeck.ui.theme.BlueTint
import com.joebuildsthings.gamedeck.ui.theme.Carbon700
import com.joebuildsthings.gamedeck.ui.theme.Carbon800
import com.joebuildsthings.gamedeck.ui.theme.GameDeckTheme
import com.joebuildsthings.gamedeck.ui.theme.NumStyle
import com.joebuildsthings.gamedeck.ui.theme.Signature
import com.joebuildsthings.gamedeck.ui.theme.TextHigh
import com.joebuildsthings.gamedeck.ui.theme.TextLow
import com.joebuildsthings.gamedeck.ui.theme.TextMid
import com.joebuildsthings.gamedeck.ui.theme.Warn
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Session history: every game session with temperature, drain, throttling and FPS. */
@Composable
fun SessionsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var sessions by remember { mutableStateOf<List<SessionRecord>?>(null) }
    var selected by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { sessions = SessionStore.all(context) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val shape = rememberCutCorner(18.dp)
        Column(
            Modifier
                .fillMaxWidth(0.9f)
                .fillMaxHeight(0.9f)
                .glowBorder(Signature, shape, glow = 12.dp, intensity = 0.7f)
                .clip(shape)
                .background(Carbon800)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row {
                Text("Sessions", style = GameDeckTheme.type.titleLarge, color = TextHigh, modifier = Modifier.weight(1f))
                Text("Close", style = GameDeckTheme.type.labelLarge, color = TextMid, modifier = Modifier.clickable(onClick = onDismiss).padding(6.dp))
            }
            val list = sessions
            when {
                list == null -> Unit
                list.isEmpty() -> Text("Play a game to record your first session", style = GameDeckTheme.type.bodyMedium, color = TextMid)
                else -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    LazyColumn(Modifier.width(260.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp), contentPadding = PaddingValues(4.dp)) {
                        items(list.size) { index ->
                            val r = list[index]
                            val on = index == selected
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(rememberCutCorner(6.dp))
                                    .background(if (on) BlueTint else Carbon700)
                                    .clickable { selected = index }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(r.label, style = GameDeckTheme.type.labelLarge, color = TextHigh, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${dateOf(r.startMs)} · ${PlayTime.format(r.durationMs)}", style = GameDeckTheme.type.labelSmall, color = TextLow)
                            }
                        }
                    }
                    list.getOrNull(selected)?.let { Detail(it, Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun Detail(r: SessionRecord, modifier: Modifier) {
    Column(modifier.fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(r.label, style = GameDeckTheme.type.titleMedium, color = TextHigh, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Stat(PlayTime.format(r.durationMs), "Played")
            Stat("%.1f°".format(Locale.US, r.avgTempC), "Avg temp")
            Stat("%.1f°".format(Locale.US, r.peakTempC), "Peak temp")
            Stat(r.drainPerHour?.let { "${it.toInt()}%/h" } ?: "N/A", "Drain")
            Stat(r.reportedAvgFps?.let { "${it.toInt()}" } ?: "N/A", "Avg FPS")
            Stat(PlayTime.format(r.throttledMs), "Throttled", if (r.throttledMs > 60_000) Warn else TextHigh)
        }
        Text("Battery temperature", style = GameDeckTheme.type.labelMedium, color = TextLow)
        Box(Modifier.fillMaxWidth().weight(1f)) {
            LineChart(r.temps, Modifier.fillMaxSize(), color = Signature)
        }
    }
}

@Composable
private fun Stat(value: String, label: String, color: androidx.compose.ui.graphics.Color = TextHigh) {
    Column {
        Text(value, style = NumStyle.Medium, color = color)
        Text(label, style = GameDeckTheme.type.labelSmall, color = TextLow)
    }
}

private fun dateOf(ms: Long): String = SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(ms))
