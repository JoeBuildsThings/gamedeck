package com.joebuildsthings.gamedeck.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.joebuildsthings.gamedeck.BuildConfig
import com.joebuildsthings.gamedeck.CrashLog
import com.joebuildsthings.gamedeck.MainActivity
import com.joebuildsthings.gamedeck.core.update.UpdateChecker
import com.joebuildsthings.gamedeck.ui.components.PlateShape
import com.joebuildsthings.gamedeck.ui.components.SmallButton
import com.joebuildsthings.gamedeck.ui.components.Text
import com.joebuildsthings.gamedeck.ui.theme.GameDeckTheme
import com.joebuildsthings.gamedeck.ui.theme.Line
import com.joebuildsthings.gamedeck.ui.theme.Surface
import com.joebuildsthings.gamedeck.ui.theme.TextLow
import com.joebuildsthings.gamedeck.ui.theme.TextMid

@Composable
private fun Plate(title: String, onDismiss: () -> Unit, buttons: @Composable RowScope.() -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth(0.7f).clip(PlateShape).background(Surface).border(1.dp, Line, PlateShape).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(title, style = GameDeckTheme.type.title)
            content()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), content = buttons)
        }
    }
}

/** Shown on the launch after a crash, with the report ready to copy. */
@Composable
fun CrashDialog(host: MainActivity) {
    val crash by CrashLog.latestCrash.collectAsState()
    val text = crash ?: return
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var copied by remember(text) { mutableStateOf(false) }
    // Logcat makes the dialog heavy; it stays in the logs and in Copy.
    val shown = remember(text) { CrashLog.withoutLogcat(text) }
    Plate("Crash report", {}, {
        SmallButton("Close") { CrashLog.markRead(context) }
        SmallButton("View logs") {
            CrashLog.markRead(context)
            host.openLogs()
        }
        SmallButton(if (copied) "Copied" else "Copy", lit = true) {
            clipboard.setText(AnnotatedString(text))
            copied = true
        }
    }) {
        Box(Modifier.fillMaxWidth().heightIn(max = 180.dp).verticalScroll(rememberScrollState())) {
            SelectionContainer { Text(shown, style = GameDeckTheme.type.log, color = TextLow) }
        }
    }
}

/** Offers a newer release. Waits for the crash report to be closed first. */
@Composable
fun UpdateDialog(host: MainActivity) {
    val crash by CrashLog.latestCrash.collectAsState()
    val release by UpdateChecker.available.collectAsState()
    var hiddenTag by remember { mutableStateOf<String?>(null) }
    val info = release ?: return
    if (crash != null || hiddenTag == info.tag) return
    val context = LocalContext.current
    val notes = info.notes.trim().take(600)
    Plate("Version ${info.tag.removePrefix("v").removePrefix("V")} is out", { hiddenTag = info.tag }, {
        SmallButton("Skip", color = TextMid) { UpdateChecker.dismiss(context) }
        SmallButton("Later") { hiddenTag = info.tag }
        SmallButton("Download", lit = true) {
            host.openUpdate(info)
            UpdateChecker.dismiss(context)
        }
    }) {
        Text("You have ${BuildConfig.VERSION_NAME}", color = TextLow)
        if (notes.isNotBlank()) {
            Box(Modifier.fillMaxWidth().heightIn(max = 140.dp).verticalScroll(rememberScrollState())) { Text(notes, color = TextMid) }
        }
    }
}
