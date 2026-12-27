package com.joebuildsthings.gamedeck.screens

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joebuildsthings.gamedeck.core.detect.PlayTime
import com.joebuildsthings.gamedeck.core.games.AppEntry
import com.joebuildsthings.gamedeck.core.games.GameLibrary
import com.joebuildsthings.gamedeck.core.profiles.GameProfile
import com.joebuildsthings.gamedeck.core.sessions.SessionRecord
import com.joebuildsthings.gamedeck.core.tune.GameTune
import com.joebuildsthings.gamedeck.core.tune.TuneResult
import com.joebuildsthings.gamedeck.core.tune.Tuner
import com.joebuildsthings.gamedeck.overlay.panel.PanelRules
import com.joebuildsthings.gamedeck.ui.components.AppIcon
import com.joebuildsthings.gamedeck.ui.components.Choices
import com.joebuildsthings.gamedeck.ui.components.CutShape
import com.joebuildsthings.gamedeck.ui.components.IconButton
import com.joebuildsthings.gamedeck.ui.components.Mark
import com.joebuildsthings.gamedeck.ui.components.SmallButton
import com.joebuildsthings.gamedeck.ui.components.SwitchRow
import com.joebuildsthings.gamedeck.ui.components.TempChart
import com.joebuildsthings.gamedeck.ui.components.Text
import com.joebuildsthings.gamedeck.ui.icons.Icon
import com.joebuildsthings.gamedeck.ui.theme.Danger
import com.joebuildsthings.gamedeck.ui.theme.GameDeckTheme
import com.joebuildsthings.gamedeck.ui.theme.Line
import com.joebuildsthings.gamedeck.ui.theme.LocalTint
import com.joebuildsthings.gamedeck.ui.theme.NumStyle
import com.joebuildsthings.gamedeck.ui.theme.Raised
import com.joebuildsthings.gamedeck.ui.theme.Surface
import com.joebuildsthings.gamedeck.ui.theme.TextHigh
import com.joebuildsthings.gamedeck.ui.theme.TextLow
import com.joebuildsthings.gamedeck.ui.theme.TextMid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Every page outside the lobby: a way back, a title, and whatever the page adds on the right. */
@Composable
fun Page(title: String, onBack: () -> Unit, detail: String = "", end: @Composable RowScope.() -> Unit = {}, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(52.dp).padding(start = 8.dp, end = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icon.BACK, "Back", onBack, iconSize = 20.dp)
            Spacer(Modifier.width(4.dp))
            Text(title, style = GameDeckTheme.type.title, maxLines = 1)
            Spacer(Modifier.width(12.dp))
            Text(detail, color = TextLow, modifier = Modifier.weight(1f), maxLines = 1)
            end()
        }
        content()
    }
}

/** Everything GameDeck does for one game. */
@Composable
fun TuningPage(
    game: AppEntry,
    playTime: String?,
    profile: GameProfile,
    onToggle: (Function) -> Unit,
    onNeedShizuku: () -> Unit,
    onAppInfo: () -> Unit,
    onRemove: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tune by remember(game.packageName) { mutableStateOf(Tuner.saved(context, game.packageName)) }
    var note by remember(game.packageName) { mutableStateOf("") }
    /** The note belongs to the row that was touched. */
    var aboutFps by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val open = Tuner.isSupported && game.isGame

    fun change(next: GameTune) {
        if (busy || next == tune) return
        busy = true
        note = "Applying"
        aboutFps = next.frameCap != tune.frameCap
        scope.launch {
            val result = withContext(Dispatchers.IO) { Tuner.apply(context, game.packageName, next) }
            note = when (result) {
                TuneResult.Applied -> if (next.resolution != tune.resolution) "Restart the game" else ""
                TuneResult.NotAGame, TuneResult.Refused -> "Not supported"
                TuneResult.NeedsShizuku -> "Needs Shizuku"
                TuneResult.Failed -> "No answer from Shizuku"
            }
            tune = Tuner.saved(context, game.packageName)
            busy = false
            if (result == TuneResult.NeedsShizuku) onNeedShizuku()
        }
    }

    Page(game.label, onBack, "Tuning") {
        Row(Modifier.fillMaxSize().padding(start = 24.dp, end = 20.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            Column(Modifier.width(196.dp).fillMaxHeight().padding(bottom = 16.dp)) {
                AppIcon(game.icon, 88.dp)
                Spacer(Modifier.height(12.dp))
                Text(game.label, style = GameDeckTheme.type.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (playTime != null) Text(playTime, color = TextLow)
                Spacer(Modifier.weight(1f))
                SmallButton("App info", Modifier.fillMaxWidth(), onClick = onAppInfo)
                Spacer(Modifier.height(8.dp))
                SmallButton("Remove", Modifier.fillMaxWidth(), color = Danger, onClick = onRemove)
            }
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                val limit = if (!Tuner.isSupported) "Android 14" else if (!game.isGame) "Not a game" else null
                Choices(
                    "Resolution", GameTune.RESOLUTIONS.map { "$it%" }, GameTune.RESOLUTIONS.indexOf(tune.resolution),
                    { change(tune.copy(resolution = GameTune.RESOLUTIONS[it])) }, enabled = open, note = limit ?: if (aboutFps) "" else note
                )
                Spacer(Modifier.height(12.dp))
                Choices(
                    "Max FPS", GameTune.FRAME_CAPS.map { if (it == GameTune.NO_CAP) "Default" else "$it" }, GameTune.FRAME_CAPS.indexOf(tune.frameCap),
                    { change(tune.copy(frameCap = GameTune.FRAME_CAPS[it])) }, enabled = open, note = if (aboutFps) note else ""
                )
                Spacer(Modifier.height(8.dp))
                val names = mapOf(Function.Focus to "Do Not Disturb", Function.Brightness to "Lock brightness")
                for (f in Function.entries) SwitchRow(names[f] ?: f.label, f.isOn(profile)) { onToggle(f) }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
fun SessionPage(record: SessionRecord, onShare: (String) -> Unit, onBack: () -> Unit) {
    val time = remember(record.startMs) { SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(record.startMs)) }
    val stats = remember(record) {
        listOf(
            "Average FPS" to (record.reportedAvgFps?.roundToInt()?.toString() ?: "N/A"),
            "1% low" to (record.lowFps?.roundToInt()?.toString() ?: "N/A"),
            "Max temp" to "${record.peakTempC.roundToInt()}°C",
            "Battery used" to "${(record.batteryStart - record.batteryEnd).coerceAtLeast(0)}%",
            "Throttled" to if (record.throttledMs < 1_000) "0m" else PlayTime.format(record.throttledMs),
            "Played" to PlayTime.format(record.durationMs)
        )
    }
    Page(record.label, onBack, time, end = {
        SmallButton("Share", icon = Icon.SHARE) { onShare(stats.joinToString("\n", "${record.label}, $time\n") { "${it.first}: ${it.second}" }) }
    }) {
        Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 20.dp, bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                stats.forEachIndexed { i, (name, value) ->
                    Column {
                        Text(name, style = GameDeckTheme.type.small, color = TextMid)
                        Text(
                            value, style = if (i == 0) NumStyle.Huge else NumStyle.Large,
                            color = if (i == 2 && PanelRules.isHot(record.peakTempC)) Color(0xFFFF7A2E) else TextHigh
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("Battery temp", style = GameDeckTheme.type.small, color = TextMid)
            Spacer(Modifier.height(6.dp))
            TempChart(record.temps, (record.durationMs / 60_000).toInt().coerceAtLeast(1), Modifier.weight(1f).fillMaxWidth())
        }
    }
}

/** Apps that are not in the lobby yet. Games come first, then everything else. */
@Composable
fun AddGamesPage(onAdd: (List<String>) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val tint = LocalTint.current
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    var query by remember { mutableStateOf("") }
    val picked = remember { mutableStateListOf<String>() }
    LaunchedEffect(Unit) {
        apps = try {
            GameLibrary.addable(context)
        } catch (e: RuntimeException) {
            Log.w("GameDeck", "Listing installed apps failed", e)
            emptyList()
        }
    }
    Page("Add games", onBack, end = {
        Row(
            Modifier.width(200.dp).height(36.dp).background(Surface).border(1.dp, Line).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Mark(Icon.SEARCH, 15.dp, TextLow)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text("Search", color = TextLow)
                BasicTextField(
                    query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    textStyle = GameDeckTheme.type.label.copy(color = TextHigh), cursorBrush = SolidColor(tint.light)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        SmallButton(if (picked.isEmpty()) "Add" else "Add ${picked.size}", lit = picked.isNotEmpty(), color = if (picked.isEmpty()) TextLow else Color.White) {
            if (picked.isNotEmpty()) onAdd(picked.toList())
        }
    }) {
        val list = apps ?: return@Page
        if (list.isEmpty()) return@Page Text("Every app is already in the lobby", color = TextMid, modifier = Modifier.padding(24.dp))
        val shown = if (query.isBlank()) list else list.filter { it.label.contains(query.trim(), ignoreCase = true) }
        LazyVerticalGrid(
            GridCells.Adaptive(104.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(shown, key = { it.packageName }) { app ->
                val on = app.packageName in picked
                Column(
                    Modifier.clip(CutShape).background(if (on) Raised else Color.Transparent)
                        .then(if (on) Modifier.border(1.4.dp, tint.light, CutShape) else Modifier)
                        .clickable { if (on) picked.remove(app.packageName) else picked.add(app.packageName) }
                        .padding(vertical = 12.dp, horizontal = 8.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AppIcon(app.icon, 52.dp)
                    Spacer(Modifier.height(8.dp))
                    Text(app.label, color = if (on) TextHigh else TextMid, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
