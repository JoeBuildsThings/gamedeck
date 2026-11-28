package com.joebuildsthings.gamedeck.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joebuildsthings.gamedeck.core.games.InstalledGame
import com.joebuildsthings.gamedeck.core.games.InstalledGamesRepository
import com.joebuildsthings.gamedeck.ui.components.rememberChamfer
import com.joebuildsthings.gamedeck.ui.theme.BlueText
import com.joebuildsthings.gamedeck.ui.theme.Carbon700
import com.joebuildsthings.gamedeck.ui.theme.Carbon800
import com.joebuildsthings.gamedeck.ui.theme.TextHigh
import com.joebuildsthings.gamedeck.ui.theme.TextMid

@Composable
fun GamesScreen(onLaunch: (String) -> Unit) {
    val context = LocalContext.current
    var games by remember { mutableStateOf<List<InstalledGame>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        games = runCatching { InstalledGamesRepository.loadInstalledGames(context) }.getOrDefault(emptyList())
        loading = false
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text(
                "Games",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
            )
        }
        when {
            loading -> items(4) { SkeletonRow() }
            games.isEmpty() -> item {
                Text(
                    "No games found",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMid,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
            else -> items(games, key = { it.packageName }) { game ->
                GameRow(game, onClick = { onLaunch(game.packageName) })
            }
        }
    }
}

@Composable
private fun GameRow(game: InstalledGame, onClick: () -> Unit) {
    val icon = remember(game.packageName) { game.icon?.asImageBitmap() }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(rememberChamfer(10.dp))
            .background(Carbon800)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(44.dp))
        } else {
            Box(Modifier.size(44.dp).clip(rememberChamfer(8.dp)).background(Carbon700))
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = game.label,
            style = MaterialTheme.typography.bodyLarge,
            color = TextHigh,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(12.dp))
        Text("Play", style = MaterialTheme.typography.labelLarge, color = BlueText)
    }
}

@Composable
private fun SkeletonRow() {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(rememberChamfer(10.dp))
            .background(Carbon800)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(44.dp).clip(rememberChamfer(8.dp)).background(Carbon700))
        Spacer(Modifier.width(14.dp))
        Box(Modifier.width(140.dp).height(14.dp).background(Carbon700))
    }
}
