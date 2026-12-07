package com.joebuildsthings.gamedeck.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.joebuildsthings.gamedeck.core.games.AppEntry
import com.joebuildsthings.gamedeck.core.profiles.GameProfile
import com.joebuildsthings.gamedeck.core.profiles.GameProfiles
import com.joebuildsthings.gamedeck.ui.components.AppIcon
import com.joebuildsthings.gamedeck.ui.components.Glyph
import com.joebuildsthings.gamedeck.ui.components.Text
import com.joebuildsthings.gamedeck.ui.components.ToolTile
import com.joebuildsthings.gamedeck.ui.components.glowBorder
import com.joebuildsthings.gamedeck.ui.components.rememberCutCorner
import com.joebuildsthings.gamedeck.ui.theme.Carbon800
import com.joebuildsthings.gamedeck.ui.theme.Danger
import com.joebuildsthings.gamedeck.ui.theme.GameDeckTheme
import com.joebuildsthings.gamedeck.ui.theme.Signature
import com.joebuildsthings.gamedeck.ui.theme.TextHigh
import com.joebuildsthings.gamedeck.ui.theme.TextLow
import com.joebuildsthings.gamedeck.ui.theme.TextMid

/** Per game profile: what turns on automatically when this game opens. */
@Composable
fun GameSettingsDialog(
    game: AppEntry,
    shellReady: Boolean,
    canWriteSettings: Boolean,
    focusAllowed: Boolean,
    onNeedShizuku: () -> Unit,
    onNeedWriteSettings: () -> Unit,
    onNeedFocusAccess: () -> Unit,
    onAppInfo: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var profile by remember(game.packageName) { mutableStateOf(GameProfiles.get(context, game.packageName)) }
    fun save(next: GameProfile) {
        profile = next
        GameProfiles.save(context, game.packageName, next)
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val shape = rememberCutCorner(16.dp)
        Column(
            Modifier
                .width(460.dp)
                .glowBorder(Signature, shape, glow = 12.dp, intensity = 0.7f)
                .clip(shape)
                .background(Carbon800)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(game.icon, 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        game.label,
                        style = GameDeckTheme.type.titleMedium,
                        color = TextHigh,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text("On when this game opens", style = GameDeckTheme.type.labelSmall, color = TextLow)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolTile(Glyph.Bolt, "Boost", profile.boost, {
                    if (!shellReady) onNeedShizuku() else save(profile.copy(boost = !profile.boost))
                }, Modifier.weight(1f), locked = !shellReady)
                ToolTile(Glyph.Moon, "Focus", profile.focus, {
                    if (!focusAllowed) onNeedFocusAccess() else save(profile.copy(focus = !profile.focus))
                }, Modifier.weight(1f), locked = !focusAllowed)
                ToolTile(Glyph.Sun, "Brightness", profile.brightnessLock, {
                    if (!canWriteSettings) onNeedWriteSettings() else save(profile.copy(brightnessLock = !profile.brightnessLock))
                }, Modifier.weight(1f), locked = !canWriteSettings)
                ToolTile(Glyph.Reticle, "Reticle", profile.reticle, {
                    save(profile.copy(reticle = !profile.reticle))
                }, Modifier.weight(1f))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "App info",
                    style = GameDeckTheme.type.labelLarge,
                    color = TextMid,
                    modifier = Modifier.clickable(onClick = onAppInfo).padding(8.dp)
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "Remove from lobby",
                    style = GameDeckTheme.type.labelLarge,
                    color = Danger,
                    modifier = Modifier.clickable(onClick = onRemove).padding(8.dp)
                )
            }
        }
    }
}
