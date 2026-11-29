package com.joebuildsthings.gamedeck.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joebuildsthings.gamedeck.core.detect.PlayTime
import com.joebuildsthings.gamedeck.core.games.AppEntry
import com.joebuildsthings.gamedeck.ui.components.AppIcon
import com.joebuildsthings.gamedeck.ui.components.ChevronButton
import com.joebuildsthings.gamedeck.ui.components.Glyph
import com.joebuildsthings.gamedeck.ui.components.GlyphIcon
import com.joebuildsthings.gamedeck.ui.components.HudRings
import com.joebuildsthings.gamedeck.ui.components.Pedestal
import com.joebuildsthings.gamedeck.ui.components.SquareGlyphButton
import com.joebuildsthings.gamedeck.ui.components.glowBorder
import com.joebuildsthings.gamedeck.ui.components.rememberCutCorner
import com.joebuildsthings.gamedeck.ui.theme.Barlow
import com.joebuildsthings.gamedeck.ui.theme.BlueTint
import com.joebuildsthings.gamedeck.ui.theme.Carbon700
import com.joebuildsthings.gamedeck.ui.theme.Carbon800
import com.joebuildsthings.gamedeck.ui.theme.Carbon900
import com.joebuildsthings.gamedeck.ui.theme.Cyan
import com.joebuildsthings.gamedeck.ui.theme.Motion
import com.joebuildsthings.gamedeck.ui.theme.Signature
import com.joebuildsthings.gamedeck.ui.theme.TextHigh
import com.joebuildsthings.gamedeck.ui.theme.TextLow
import com.joebuildsthings.gamedeck.ui.theme.TextMid

class LobbyActions(
    val onStart: (String) -> Unit,
    val onAdd: () -> Unit,
    val onRemove: (String) -> Unit,
    val onAppInfo: (String) -> Unit
)

/**
 * Game Lobby, landscape. Game list on the left, the featured game on a lit platform in the
 * centre with HUD rings behind it, and its title with the start control on the right.
 */
@Composable
fun LobbyScreen(
    games: List<AppEntry>,
    loading: Boolean,
    playTime: Map<String, Long>,
    sidebarReady: Boolean,
    actions: LobbyActions
) {
    var selectedPkg by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = games.firstOrNull { it.packageName == selectedPkg } ?: games.firstOrNull()

    Row(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        GameList(
            games = games,
            loading = loading,
            selected = selected?.packageName,
            playTime = playTime,
            onSelect = { selectedPkg = it },
            onAdd = actions.onAdd,
            modifier = Modifier.width(228.dp).fillMaxHeight()
        )

        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
            HudRings(Modifier.fillMaxHeight(0.98f).aspectRatio(1f))
            Pedestal(
                Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = (-6).dp)
                    .width(300.dp)
                    .height(44.dp)
            )
            AnimatedContent(
                targetState = selected,
                transitionSpec = {
                    (slideInHorizontally(Motion.medium()) { it / 6 } + fadeIn(Motion.medium()) + scaleIn(Motion.medium(), initialScale = 0.94f))
                        .togetherWith(fadeOut(Motion.short()))
                },
                contentKey = { it?.packageName },
                label = "featured"
            ) { game ->
                if (game == null) {
                    EmptyCard(loading, actions.onAdd)
                } else {
                    FeaturedCard(game, playTime[game.packageName], sidebarReady)
                }
            }
        }

        Column(
            Modifier.width(250.dp).fillMaxHeight().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.Center
        ) {
            if (selected != null) {
                Text(
                    selected.label,
                    fontFamily = Barlow,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 34.sp,
                    lineHeight = 38.sp,
                    color = TextHigh,
                    textAlign = TextAlign.End,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    playTime[selected.packageName]?.let { "Played ${PlayTime.format(it)} this week" } ?: "Ready to play",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMid
                )
                Spacer(Modifier.height(22.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChevronButton("Start game", onClick = { actions.onStart(selected.packageName) })
                    Spacer(Modifier.width(10.dp))
                    SquareGlyphButton(Glyph.Info, onClick = { actions.onAppInfo(selected.packageName) })
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    "Remove from lobby",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextLow,
                    modifier = Modifier.clickable { actions.onRemove(selected.packageName) }.padding(6.dp)
                )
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
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (loading && games.isEmpty()) {
            items(4) { SkeletonRow() }
        }
        items(games, key = { it.packageName }) { game ->
            val on = game.packageName == selected
            val shape = rememberCutCorner(10.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .glowBorder(Signature, shape, glow = 8.dp, intensity = if (on) 1f else 0f)
                    .clip(shape)
                    .background(if (on) BlueTint else Carbon800.copy(alpha = 0.6f))
                    .clickable { onSelect(game.packageName) }
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppIcon(game.icon, 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        game.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (on) TextHigh else TextMid,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    playTime[game.packageName]?.let {
                        Text(PlayTime.format(it), style = MaterialTheme.typography.labelSmall, color = TextLow)
                    }
                }
            }
        }
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(rememberCutCorner(10.dp))
                    .background(Carbon800.copy(alpha = 0.6f))
                    .clickable(onClick = onAdd)
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(44.dp).clip(rememberCutCorner(8.dp)).background(Carbon700), contentAlignment = Alignment.Center) {
                    GlyphIcon(Glyph.Plus, Cyan)
                }
                Spacer(Modifier.width(12.dp))
                Text("Add games", style = MaterialTheme.typography.labelLarge, color = TextHigh)
            }
        }
    }
}

@Composable
private fun SkeletonRow() {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(rememberCutCorner(10.dp))
            .background(Carbon800.copy(alpha = 0.6f))
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(44.dp).clip(rememberCutCorner(8.dp)).background(Carbon700))
        Spacer(Modifier.width(12.dp))
        Box(Modifier.width(110.dp).height(12.dp).background(Carbon700))
    }
}

@Composable
private fun FeaturedCard(game: AppEntry, playedMs: Long?, sidebarReady: Boolean) {
    val accent = game.accent?.let { Color(it) } ?: Signature
    val shape = rememberCutCorner(18.dp)
    Column(
        Modifier
            .padding(bottom = 26.dp)
            .width(300.dp)
            .height(184.dp)
            .glowBorder(Signature, shape, glow = 14.dp)
            .clip(shape)
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.85f), Carbon900), Offset.Zero, Offset(600f, 420f)))
            .drawBehind {
                // Soft light behind the icon so artwork sits on the card instead of floating.
                drawCircle(
                    Brush.radialGradient(listOf(Color.White.copy(alpha = 0.18f), Color.Transparent), Offset(size.width * 0.72f, size.height * 0.4f), size.height * 0.6f),
                    radius = size.height * 0.6f,
                    center = Offset(size.width * 0.72f, size.height * 0.4f)
                )
            }
    ) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(16.dp)) {
            AppIcon(game.icon, 96.dp, Modifier.align(Alignment.CenterEnd))
        }
        Column(
            Modifier
                .fillMaxWidth()
                .background(Carbon900.copy(alpha = 0.72f))
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(game.label, style = MaterialTheme.typography.titleMedium, color = TextHigh, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip(playedMs?.let { PlayTime.format(it) + " this week" } ?: "Not played yet")
                Chip(if (sidebarReady) "Auto sidebar" else "Sidebar on launch")
            }
        }
    }
}

@Composable
private fun Chip(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = TextHigh,
        modifier = Modifier
            .clip(rememberCutCorner(4.dp))
            .background(Signature.copy(alpha = 0.28f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

@Composable
private fun EmptyCard(loading: Boolean, onAdd: () -> Unit) {
    val shape = rememberCutCorner(18.dp)
    Column(
        Modifier
            .padding(bottom = 26.dp)
            .width(300.dp)
            .height(184.dp)
            .glowBorder(Signature, shape, glow = 14.dp, intensity = 0.6f)
            .clip(shape)
            .background(Carbon800)
            .clickable(enabled = !loading, onClick = onAdd),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (!loading) {
            GlyphIcon(Glyph.Plus, Cyan, size = 32.dp)
            Spacer(Modifier.height(10.dp))
            Text("Add your first game", style = MaterialTheme.typography.titleMedium, color = TextHigh)
        }
    }
}
