package com.joebuildsthings.gamedeck.screens

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joebuildsthings.gamedeck.core.games.AppEntry
import com.joebuildsthings.gamedeck.core.games.GameLibrary
import com.joebuildsthings.gamedeck.core.profiles.GameProfile
import com.joebuildsthings.gamedeck.ui.components.AppIcon
import com.joebuildsthings.gamedeck.ui.components.Bay
import com.joebuildsthings.gamedeck.ui.components.HexButton
import com.joebuildsthings.gamedeck.ui.components.HexToggle
import com.joebuildsthings.gamedeck.ui.components.StartButton
import com.joebuildsthings.gamedeck.ui.components.Text
import com.joebuildsthings.gamedeck.ui.icons.Icon
import com.joebuildsthings.gamedeck.ui.theme.GameDeckTheme
import com.joebuildsthings.gamedeck.ui.theme.LocalTint
import com.joebuildsthings.gamedeck.ui.theme.Motion
import com.joebuildsthings.gamedeck.ui.theme.TextHigh
import com.joebuildsthings.gamedeck.ui.theme.TextMid

/** The switches under Start. Each is stored for the chosen game and used whenever it opens. */
enum class Function(val icon: Icon, val label: String) {
    Boost(Icon.BOLT, "Boost"),
    Focus(Icon.MOON, "DND"),
    Brightness(Icon.SUN, "Brightness"),
    Crosshair(Icon.CROSSHAIR, "Crosshair");

    fun isOn(profile: GameProfile): Boolean = when (this) {
        Boost -> profile.boost
        Focus -> profile.focus
        Brightness -> profile.brightnessLock
        Crosshair -> profile.reticle
    }

    fun set(profile: GameProfile, on: Boolean): GameProfile = when (this) {
        Boost -> profile.copy(boost = on)
        Focus -> profile.copy(focus = on)
        Brightness -> profile.copy(brightnessLock = on)
        Crosshair -> profile.copy(reticle = on)
    }
}

/** The machine in the colour of the chosen game. Fills whatever holds it. */
@Composable
fun Machine(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val tint = LocalTint.current
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(tint) { picture = Bay.paint(context, tint.argb) }
    Crossfade(picture, modifier, Motion.medium(), label = "machine") { image ->
        if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
    // Darkness for the words on both sides.
    Spacer(
        modifier.drawBehind {
            drawRect(Brush.horizontalGradient(0f to Color(0xF0000000), 0.20f to Color(0xCC000000), 0.36f to Color.Transparent))
            drawRect(Brush.horizontalGradient(0.62f to Color.Transparent, 0.76f to Color(0x9E000000), 1f to Color(0xDB000000)))
        }
    )
}

@Composable
fun BoxScope.LobbyScreen(
    games: List<AppEntry>,
    selected: AppEntry,
    playTime: (String) -> String?,
    profile: GameProfile,
    onSelect: (AppEntry) -> Unit,
    onToggle: (Function) -> Unit,
    onStart: () -> Unit,
    onTune: () -> Unit
) {
    val context = LocalContext.current
    val large by produceState<Pair<String, Bitmap?>?>(null, selected.packageName) {
        value = selected.packageName to GameLibrary.largeIcon(context, selected.packageName)
    }
    val ready = large?.first == selected.packageName
    val shown by animateFloatAsState(if (ready) 1f else 0f, Motion.medium(), label = "icon")
    AppIcon(
        large?.second.takeIf { ready }, 112.dp,
        Modifier.align(Alignment.Center).alpha(shown).border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(26.dp))
    )

    LazyColumn(Modifier.width(232.dp).fillMaxSize(), contentPadding = PaddingValues(top = 54.dp, bottom = 16.dp, start = 18.dp)) {
        items(games, key = { it.packageName }) { game -> GameRow(game, game.packageName == selected.packageName, playTime(game.packageName)) { onSelect(game) } }
    }

    Column(Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 10.dp), horizontalAlignment = Alignment.End) {
        Text(
            selected.label,
            style = GameDeckTheme.type.hero,
            fontSize = if (selected.label.length > 14) 30.sp else 40.sp,
            textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 260.dp)
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StartButton("Start", onStart, Modifier.width(140.dp).height(46.dp))
            HexButton(Icon.SLIDERS, "Tuning", onTune)
        }
        Spacer(Modifier.height(10.dp))
        Row { Function.entries.forEach { f -> HexToggle(f.icon, f.label, f.isOn(profile), { onToggle(f) }) } }
    }
}

@Composable
private fun GameRow(game: AppEntry, on: Boolean, time: String?, onClick: () -> Unit) {
    val tint = LocalTint.current
    val level by animateFloatAsState(if (on) 1f else 0f, Motion.short(), label = "row")
    Row(
        Modifier.fillMaxWidth().height(58.dp).selectable(on, role = Role.Tab, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(58.dp).drawBehind {
                if (level > 0f) drawCircle(Brush.radialGradient(listOf(tint.base.copy(alpha = 0.75f * level), Color.Transparent), radius = size.width * 0.62f), size.width * 0.62f, Offset(size.width / 2, size.height / 2))
            },
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.border(2.dp, tint.light.copy(alpha = level), RoundedCornerShape(14.dp)).padding(4.dp)) {
                AppIcon(game.icon, 44.dp, Modifier.alpha(0.78f + 0.22f * level))
            }
        }
        Spacer(Modifier.width(6.dp))
        Column {
            Text(game.label, style = GameDeckTheme.type.row, color = if (on) TextHigh else TextMid, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (on && time != null) Text(time, style = GameDeckTheme.type.small, color = TextMid, maxLines = 1)
        }
    }
}
