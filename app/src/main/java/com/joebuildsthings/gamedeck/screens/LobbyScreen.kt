package com.joebuildsthings.gamedeck.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joebuildsthings.gamedeck.core.detect.PlayTime
import com.joebuildsthings.gamedeck.core.games.AppEntry
import com.joebuildsthings.gamedeck.ui.components.AppIcon
import com.joebuildsthings.gamedeck.ui.components.ChevronButton
import com.joebuildsthings.gamedeck.ui.components.Emblem
import com.joebuildsthings.gamedeck.ui.components.Glyph
import com.joebuildsthings.gamedeck.ui.components.GlyphIcon
import com.joebuildsthings.gamedeck.ui.components.SquareGlyphButton
import com.joebuildsthings.gamedeck.ui.components.Text
import com.joebuildsthings.gamedeck.ui.components.glowBorder
import com.joebuildsthings.gamedeck.ui.components.rememberCutCorner
import com.joebuildsthings.gamedeck.ui.theme.Barlow
import com.joebuildsthings.gamedeck.ui.theme.BlueTint
import com.joebuildsthings.gamedeck.ui.theme.Carbon700
import com.joebuildsthings.gamedeck.ui.theme.Carbon800
import com.joebuildsthings.gamedeck.ui.theme.Cyan
import com.joebuildsthings.gamedeck.ui.theme.GameDeckTheme
import com.joebuildsthings.gamedeck.ui.theme.Motion
import com.joebuildsthings.gamedeck.ui.theme.Signature
import com.joebuildsthings.gamedeck.ui.theme.TextHigh
import com.joebuildsthings.gamedeck.ui.theme.TextLow
import com.joebuildsthings.gamedeck.ui.theme.TextMid

class LobbyActions(
    val onStart: (String) -> Unit,
    val onAdd: () -> Unit,
    val onGameSettings: (AppEntry) -> Unit
)

/**
 * Game Lobby, landscape. Game list on the left, the GameDeck emblem with HUD rings in the
 * centre, and the selected game's title with the start control on the right.
 */
@Composable
fun LobbyScreen(
    games: List<AppEntry>,
    loading: Boolean,
    playTime: Map<String, Long>,
    lastSessions: Map<String, String>,
    actions: LobbyActions
) {
    var selectedPkg by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedIndex = games.indexOfFirst { it.packageName == selectedPkg }.takeIf { it >= 0 } ?: 0
    val selected = games.getOrNull(selectedIndex)

    Row(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        GameList(
            games = games,
            loading = loading,
            selected = selected?.packageName,
            playTime = playTime,
            onSelect = { selectedPkg = it },
            onAdd = actions.onAdd,
            modifier = Modifier.width(236.dp).fillMaxHeight()
        )

        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
            Emblem(turn = selectedIndex * 36f, modifier = Modifier.fillMaxHeight(0.92f).aspectRatio(1f))
        }

        Column(
            Modifier.width(270.dp).fillMaxHeight().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.Center
        ) {
            // Keyed by name alone. With the whole entry as the target, dropping the icons of a hidden
            // lobby began an animation that could not finish, and kept the processor busy in the game.
            AnimatedContent(
                targetState = selected?.packageName,
                transitionSpec = {
                    (fadeIn(Motion.medium()) + slideInVertically(Motion.medium()) { it / 8 }).togetherWith(fadeOut(Motion.short()))
                },
                label = "title"
            ) { shown ->
                val game = games.firstOrNull { it.packageName == shown }
                Column(horizontalAlignment = Alignment.End) {
                    if (game == null) {
                        Text(
                            if (loading) "" else "Add a game",
                            fontFamily = Barlow,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 36.sp,
                            color = TextHigh
                        )
                        Spacer(Modifier.height(20.dp))
                        if (!loading) ChevronButton("Add games", onClick = actions.onAdd)
                    } else {
                        Text(
                            game.label,
                            fontFamily = Barlow,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 38.sp,
                            lineHeight = 42.sp,
                            color = TextHigh,
                            textAlign = TextAlign.End,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            playTime[game.packageName]?.let { "Played ${PlayTime.format(it)} this week" } ?: "Ready to play",
                            style = GameDeckTheme.type.labelMedium,
                            color = TextMid
                        )
                        lastSessions[game.packageName]?.let {
                            Text("Last session $it", style = GameDeckTheme.type.labelSmall, color = TextLow)
                        }
                        Spacer(Modifier.height(22.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ChevronButton("Start game", onClick = { actions.onStart(game.packageName) })
                            Spacer(Modifier.width(10.dp))
                            SquareGlyphButton(Glyph.Chevron, "${game.label} settings", onClick = { actions.onGameSettings(game) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GameList(
    games: List<AppEntry>,
    loading: Boolean,
    selected: String?,
    playTime: Map<String, Long>,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (loading && games.isEmpty()) {
            items(4) { SkeletonRow() }
        }
        items(games, key = { it.packageName }) { game ->
            val on = game.packageName == selected
            val shape = rememberCutCorner(8.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .glowBorder(Signature, shape, glow = 6.dp, intensity = if (on) 1f else 0f)
                    .clip(shape)
                    .background(if (on) BlueTint else Carbon800.copy(alpha = 0.0f))
                    .drawBehind {
                        if (on) drawRect(Signature, Offset.Zero, androidx.compose.ui.geometry.Size(3.dp.toPx(), size.height))
                    }
                    .clickable { onSelect(game.packageName) }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppIcon(game.icon, 46.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        game.label,
                        style = GameDeckTheme.type.labelLarge,
                        color = if (on) TextHigh else TextMid,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    playTime[game.packageName]?.let {
                        Text(PlayTime.format(it), style = GameDeckTheme.type.labelSmall, color = TextLow)
                    }
                }
            }
        }
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(rememberCutCorner(8.dp))
                    .clickable(onClick = onAdd)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(46.dp).clip(rememberCutCorner(8.dp)).background(Carbon700), contentAlignment = Alignment.Center) {
                    GlyphIcon(Glyph.Plus, Cyan)
                }
                Spacer(Modifier.width(12.dp))
                Text("Add", style = GameDeckTheme.type.labelLarge, color = TextHigh)
            }
        }
    }
}

@Composable
private fun SkeletonRow() {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(46.dp).clip(rememberCutCorner(8.dp)).background(Carbon700))
        Spacer(Modifier.width(12.dp))
        Box(Modifier.width(110.dp).height(12.dp).background(Carbon700))
    }
}
