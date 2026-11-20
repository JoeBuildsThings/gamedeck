package com.joebuildsthings.gamedeck.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joebuildsthings.gamedeck.core.games.InstalledGame
import com.joebuildsthings.gamedeck.core.games.InstalledGamesRepository
import com.joebuildsthings.gamedeck.core.state.GameDeckState
import com.joebuildsthings.gamedeck.ui.components.MechaFrame
import com.joebuildsthings.gamedeck.ui.theme.*

@Composable
fun GamesScreen(onLaunchOverlayAndGame: (String) -> Unit) {
    val context = LocalContext.current
    val activeAccent by GameDeckState.accent.collectAsState()
    var games by remember { mutableStateOf<List<InstalledGame>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        games = InstalledGamesRepository.loadInstalledGames(context)
        loading = false
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            MechaFrame(
                accentColor = activeAccent.accent,
                bgColor = PanelDark,
                cutDp = 10.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "GAMEDECK // INSTALLED GAMES",
                        color = activeAccent.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.5.sp
                    )
                    Text(
                        text = "Starts the floating telemetry HUD and opens the selected game.",
                        color = MutedGrey,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        if (loading) {
            item {
                Text(
                    text = "Scanning installed games...",
                    color = MutedGrey,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        } else if (games.isEmpty()) {
            item {
                MechaFrame(
                    accentColor = LineDark,
                    bgColor = PanelDark,
                    cutDp = 10.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No apps categorized as games were found on this device.",
                        color = MutedGrey,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(games, key = { it.packageName }) { game ->
                MechaFrame(
                    accentColor = activeAccent.accent,
                    bgColor = PanelDark,
                    cutDp = 10.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = game.label,
                                color = InkLight,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = game.packageName,
                                color = MutedGrey,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        Box(
                            modifier = Modifier
                                .background(activeAccent.dimBg)
                                .border(1.dp, activeAccent.accent)
                                .clickable { onLaunchOverlayAndGame(game.packageName) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "LAUNCH",
                                color = activeAccent.accent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 1.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
