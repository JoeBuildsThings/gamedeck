package com.joebuildsthings.gamedeck.screens

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.joebuildsthings.gamedeck.core.games.AppEntry
import com.joebuildsthings.gamedeck.core.games.GameLibrary
import com.joebuildsthings.gamedeck.ui.components.AppIcon
import com.joebuildsthings.gamedeck.ui.components.ChevronButton
import com.joebuildsthings.gamedeck.ui.components.Glyph
import com.joebuildsthings.gamedeck.ui.components.GlyphIcon
import com.joebuildsthings.gamedeck.ui.components.Text
import com.joebuildsthings.gamedeck.ui.components.glowBorder
import com.joebuildsthings.gamedeck.ui.components.rememberCutCorner
import com.joebuildsthings.gamedeck.ui.theme.BlueTint
import com.joebuildsthings.gamedeck.ui.theme.Carbon700
import com.joebuildsthings.gamedeck.ui.theme.Carbon800
import com.joebuildsthings.gamedeck.ui.theme.Cyan
import com.joebuildsthings.gamedeck.ui.theme.GameDeckTheme
import com.joebuildsthings.gamedeck.ui.theme.Signature
import com.joebuildsthings.gamedeck.ui.theme.TextHigh
import com.joebuildsthings.gamedeck.ui.theme.TextLow
import com.joebuildsthings.gamedeck.ui.theme.TextMid

/** Picker for apps that are not in the lobby yet. Games come first, then everything else. */
@Composable
fun AddGamesDialog(onDismiss: () -> Unit, onConfirm: (List<String>) -> Unit) {
    val context = LocalContext.current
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

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val shape = rememberCutCorner(18.dp)
        Column(
            Modifier
                .fillMaxWidth(0.86f)
                .fillMaxHeight(0.9f)
                .glowBorder(Signature, shape, glow = 12.dp, intensity = 0.7f)
                .clip(shape)
                .background(Carbon800)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Add games", style = GameDeckTheme.type.titleLarge, color = TextHigh, modifier = Modifier.weight(1f))
                Box(
                    Modifier
                        .width(220.dp)
                        .clip(rememberCutCorner(6.dp))
                        .background(Carbon700)
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    if (query.isEmpty()) {
                        Text("Search", style = GameDeckTheme.type.bodyMedium, color = TextLow)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = GameDeckTheme.type.bodyMedium.copy(color = TextHigh),
                        cursorBrush = SolidColor(Cyan),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            val list = apps
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    list == null -> Text("Loading apps", style = GameDeckTheme.type.bodyMedium, color = TextMid)
                    list.isEmpty() -> Text("Every app is already in the lobby", style = GameDeckTheme.type.bodyMedium, color = TextMid)
                    else -> {
                        val shown = if (query.isBlank()) list else list.filter { it.label.contains(query.trim(), ignoreCase = true) }
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(150.dp),
                            contentPadding = PaddingValues(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(shown, key = { it.packageName }) { app ->
                                val on = app.packageName in picked
                                val tileShape = rememberCutCorner(8.dp)
                                Row(
                                    Modifier
                                        .glowBorder(Signature, tileShape, glow = 6.dp, intensity = if (on) 0.9f else 0f)
                                        .clip(tileShape)
                                        .background(if (on) BlueTint else Carbon700)
                                        .clickable { if (on) picked.remove(app.packageName) else picked.add(app.packageName) }
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AppIcon(app.icon, 36.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(app.label, style = GameDeckTheme.type.labelMedium, color = TextHigh, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (app.isGame) Text("Game", style = GameDeckTheme.type.labelSmall, color = Cyan)
                                    }
                                    if (on) GlyphIcon(Glyph.Check, Cyan, size = 18.dp)
                                }
                            }
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Cancel",
                    style = GameDeckTheme.type.labelLarge,
                    color = TextMid,
                    modifier = Modifier.clickable(onClick = onDismiss).padding(12.dp)
                )
                Spacer(Modifier.weight(1f))
                ChevronButton(
                    text = if (picked.isEmpty()) "Add" else "Add ${picked.size}",
                    onClick = { onConfirm(picked.toList()) },
                    enabled = picked.isNotEmpty()
                )
            }
        }
    }
}
