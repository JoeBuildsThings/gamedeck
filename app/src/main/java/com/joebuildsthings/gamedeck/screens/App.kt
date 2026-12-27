package com.joebuildsthings.gamedeck.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.joebuildsthings.gamedeck.BuildConfig
import com.joebuildsthings.gamedeck.CrashLog
import com.joebuildsthings.gamedeck.MainActivity
import com.joebuildsthings.gamedeck.core.detect.PlayTime
import com.joebuildsthings.gamedeck.core.games.GameLibrary
import com.joebuildsthings.gamedeck.core.profiles.GameProfile
import com.joebuildsthings.gamedeck.core.profiles.GameProfiles
import com.joebuildsthings.gamedeck.core.sessions.SessionRecord
import com.joebuildsthings.gamedeck.core.sessions.SessionStore
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs
import com.joebuildsthings.gamedeck.shell.ShellStatus
import com.joebuildsthings.gamedeck.ui.components.IconButton
import com.joebuildsthings.gamedeck.ui.components.Mark
import com.joebuildsthings.gamedeck.ui.components.PlateTabs
import com.joebuildsthings.gamedeck.ui.components.SmallButton
import com.joebuildsthings.gamedeck.ui.components.Text
import com.joebuildsthings.gamedeck.ui.icons.Icon
import com.joebuildsthings.gamedeck.ui.theme.Black
import com.joebuildsthings.gamedeck.ui.theme.GameDeckTheme
import com.joebuildsthings.gamedeck.ui.theme.LocalTint
import com.joebuildsthings.gamedeck.ui.theme.NumStyle
import com.joebuildsthings.gamedeck.ui.theme.TextMid
import com.joebuildsthings.gamedeck.ui.theme.Tint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Where the player is. Lobby and Console share the machine; everything else is a page on black. */
sealed interface Place {
    data object Lobby : Place
    data object Console : Place
    data class Settings(val section: Section = Section.Permissions) : Place
    data class Tuning(val packageName: String) : Place
    data class Session(val record: SessionRecord) : Place
    data object AddGames : Place
}

@Composable
fun GameDeckApp(host: MainActivity) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val games by GameLibrary.games.collectAsState()
    val loading by GameLibrary.loading.collectAsState()
    val detecting by host.autoDetect.collectAsState()
    val requested by host.requested.collectAsState()
    val shell by ShellStatus.state.collectAsState()
    val errors by CrashLog.count.collectAsState()

    var place by remember { mutableStateOf<Place>(Place.Lobby) }
    var chosen by remember { mutableStateOf(GameDeckPrefs.lastGame(context)) }
    var panelLeft by remember { mutableStateOf(GameDeckPrefs.isHandleLeft(context)) }
    var resumes by remember { mutableIntStateOf(0) }
    var profiles by remember { mutableIntStateOf(0) }
    var skipWelcome by remember { mutableStateOf(false) }
    var played by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var sessions by remember { mutableStateOf<List<SessionRecord>>(emptyList()) }

    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) resumes++ }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(requested) {
        requested?.let {
            place = it
            skipWelcome = true
            host.requested.value = null
        }
    }
    LaunchedEffect(resumes) {
        GameLibrary.refresh(context)
        played = withContext(Dispatchers.IO) { PlayTime.lastWeek(context) }
        sessions = SessionStore.all(context)
    }

    // Access checks are calls into Android; they run on resume and on real changes only.
    val granting by host.granting.collectAsState()
    val access = remember(resumes, shell, granting) { host.access(shell).copy(granting = granting) }
    LaunchedEffect(access) { if (host.applyPending(access)) profiles++ }

    val selected = games.firstOrNull { it.packageName == chosen } ?: games.firstOrNull()
    val profile = remember(selected?.packageName, profiles, access) {
        selected?.let { host.effective(GameProfiles.get(context, it.packageName), access) } ?: GameProfile()
    }
    fun timeOf(pkg: String) = played[pkg]?.takeIf { it >= 60_000 }?.let { "${PlayTime.format(it)} this week" }
    fun toggle(pkg: String, function: Function, now: GameProfile) {
        val on = !function.isOn(now)
        // A function the player has not allowed yet asks first, and switches on once it is allowed.
        if (on && !host.askFor(function, pkg, access)) return
        GameProfiles.update(context, pkg) { function.set(it, on) }
        profiles++
    }

    BackHandler(enabled = place != Place.Lobby) { place = if (place is Place.Session) Place.Console else Place.Lobby }

    CompositionLocalProvider(LocalTint provides (selected?.let { Tint(it.tint) } ?: Tint.Default)) {
        Box(Modifier.fillMaxSize().background(Black)) {
            val onStage = place == Place.Lobby || place == Place.Console
            val welcome = !access.ready && !skipWelcome
            if (onStage && !welcome) Machine(Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout)) {
                if (welcome) {
                    WelcomePage(access, host.accessActions()) { skipWelcome = true }
                    return@Box
                }
                when (val here = place) {
                    Place.Lobby -> when {
                        selected != null -> LobbyScreen(
                            games, selected, ::timeOf, profile,
                            onSelect = { chosen = it.packageName },
                            onToggle = { toggle(selected.packageName, it, profile) },
                            onStart = { if (access.overlay) host.startGame(selected.packageName) else host.openSettings(host.overlayIntent()) },
                            onTune = { place = Place.Tuning(selected.packageName) }
                        )
                        !loading -> EmptyLobby(Modifier.align(Alignment.Center)) { place = Place.AddGames }
                    }
                    Place.Console -> {
                        val device by host.console.collectAsState()
                        LaunchedEffect(Unit) { host.watchConsole() }
                        ConsoleScreen(device, sessions) { place = Place.Session(it) }
                    }
                    is Place.Settings -> SettingsPage(
                        here.section, { place = Place.Settings(it) }, access, host.accessActions(),
                        detecting, host::toggleAutoDetect, panelLeft,
                        {
                            GameDeckPrefs.setHandleLeft(context, it)
                            panelLeft = it
                        },
                        errors, BuildConfig.VERSION_NAME, host::openSource, { place = Place.Lobby }
                    )
                    is Place.Tuning -> {
                        val game = games.firstOrNull { it.packageName == here.packageName }
                        if (game == null) {
                            LaunchedEffect(Unit) { place = Place.Lobby }
                        } else {
                            val own = remember(here.packageName, profiles, access) { host.effective(GameProfiles.get(context, here.packageName), access) }
                            TuningPage(
                                game, timeOf(game.packageName), own,
                                onToggle = { toggle(game.packageName, it, own) },
                                onNeedShizuku = host::setupShizuku,
                                onAppInfo = { host.openSettings(host.appDetailsIntent(game.packageName)) },
                                onRemove = {
                                    place = Place.Lobby
                                    scope.launch { GameLibrary.remove(context, game.packageName) }
                                },
                                onBack = { place = Place.Lobby }
                            )
                        }
                    }
                    is Place.Session -> SessionPage(here.record, host::share) { place = Place.Console }
                    Place.AddGames -> AddGamesPage(
                        onAdd = {
                            place = Place.Lobby
                            scope.launch { GameLibrary.add(context, it) }
                        },
                        onBack = { place = Place.Lobby }
                    )
                }
                if (onStage) {
                    TopBar(host.battery, detecting && access.ready, host::toggleAutoDetect, { place = Place.AddGames }, { place = Place.Settings() })
                    PlateTabs(
                        listOf(Icon.HOME to "Lobby", Icon.GAUGE to "Console"), if (place == Place.Lobby) 0 else 1,
                        { place = if (it == 0) Place.Lobby else Place.Console }, Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyLobby(modifier: Modifier, onAdd: () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("No games yet", style = GameDeckTheme.type.title)
        Spacer(Modifier.height(16.dp))
        SmallButton("Add games", lit = true, onClick = onAdd)
    }
}

@Composable
private fun TopBar(battery: StateFlow<Int>, detecting: Boolean, onDetect: () -> Unit, onAdd: () -> Unit, onSettings: () -> Unit) {
    val percent by battery.collectAsState()
    val clock by produceState(now()) {
        while (true) {
            delay(60_000L - System.currentTimeMillis() % 60_000L)
            value = now()
        }
    }
    Row(Modifier.fillMaxWidth().height(50.dp).padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("GAMEDECK", style = NumStyle.Large, fontSize = 22.sp, letterSpacing = 1.2.sp)
        Spacer(Modifier.width(14.dp))
        Text(clock, style = NumStyle.Medium)
        Spacer(Modifier.width(12.dp))
        Mark(Icon.BATTERY, 17.dp, TextMid)
        Spacer(Modifier.width(4.dp))
        Text("$percent%", color = TextMid)
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!detecting) SmallButton("Turn on", icon = Icon.BOLT, onClick = onDetect)
            IconButton(Icon.PLUS, "Add games", onAdd, iconSize = 20.dp)
            IconButton(Icon.GEAR, "Settings", onSettings)
        }
    }
}

private fun now(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
