package com.joebuildsthings.gamedeck.screens

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joebuildsthings.gamedeck.CrashEntry
import com.joebuildsthings.gamedeck.CrashLog
import com.joebuildsthings.gamedeck.ui.components.Glyph
import com.joebuildsthings.gamedeck.ui.components.GlyphIcon
import com.joebuildsthings.gamedeck.ui.components.Panel
import com.joebuildsthings.gamedeck.ui.components.SectionLabel
import com.joebuildsthings.gamedeck.ui.components.Text
import com.joebuildsthings.gamedeck.ui.components.rememberCutCorner
import com.joebuildsthings.gamedeck.ui.theme.BlueText
import com.joebuildsthings.gamedeck.ui.theme.Carbon700
import com.joebuildsthings.gamedeck.ui.theme.Carbon800
import com.joebuildsthings.gamedeck.ui.theme.Danger
import com.joebuildsthings.gamedeck.ui.theme.GameDeckTheme
import com.joebuildsthings.gamedeck.ui.theme.Mono
import com.joebuildsthings.gamedeck.ui.theme.NumStyle
import com.joebuildsthings.gamedeck.ui.theme.TextHigh
import com.joebuildsthings.gamedeck.ui.theme.TextLow
import com.joebuildsthings.gamedeck.ui.theme.TextMid
import com.joebuildsthings.gamedeck.ui.theme.Warn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "GameDeckLogs"

// Clipboard and share text cross a Binder call, which fails above about 1 MB.
private const val TRANSFER_LIMIT = 300_000

// Laying out a full 64 KB logcat in one Text is slow; Copy and Share still carry everything.
private const val RENDER_LIMIT = 20_000

/** Every saved crash and caught error, newest first, ready to copy or share. */
@Composable
fun LogsScreen() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val count by CrashLog.count.collectAsState()
    val revision by CrashLog.revision.collectAsState()
    var entries by remember { mutableStateOf<List<CrashEntry>?>(null) }
    var expanded by remember { mutableStateOf<String?>(null) }
    var copiedAll by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(count, revision) {
        entries = withContext(Dispatchers.IO) { CrashLog.all(context) }
    }
    LaunchedEffect(copiedAll) {
        if (copiedAll) {
            delay(2000L)
            copiedAll = false
        }
    }
    LaunchedEffect(confirmClear) {
        if (confirmClear) {
            delay(3000L)
            confirmClear = false
        }
    }

    val list = entries
    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(if (list.isNullOrEmpty()) "Error logs" else "Error logs (${list.size})", Modifier.weight(1f))
            if (!list.isNullOrEmpty()) {
                HeaderAction(if (copiedAll) "Copied" else "Copy all", BlueText) {
                    copyText(clipboard, joinAll(list))
                    copiedAll = true
                }
                Spacer(Modifier.width(8.dp))
                HeaderAction(if (confirmClear) "Tap again to clear" else "Clear all", if (confirmClear) Danger else TextMid) {
                    if (confirmClear) {
                        confirmClear = false
                        expanded = null
                        scope.launch { withContext(Dispatchers.IO) { CrashLog.clearAll(context) } }
                    } else {
                        confirmClear = true
                    }
                }
            }
        }
        when {
            list == null -> Unit
            list.isEmpty() -> Panel(Modifier.fillMaxWidth()) {
                Text("No errors recorded", style = GameDeckTheme.type.titleMedium, color = TextHigh)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Crashes and caught errors show up here with recent logcat",
                    style = GameDeckTheme.type.bodyMedium,
                    color = TextMid
                )
            }
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                items(list, key = { it.fileName }) { entry ->
                    EntryCard(
                        entry = entry,
                        open = expanded == entry.fileName,
                        onToggle = { expanded = if (expanded == entry.fileName) null else entry.fileName },
                        onCopy = { copyText(clipboard, entry.text) },
                        onShare = { share(context, entry.text) }
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderAction(label: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Text(
        label,
        style = GameDeckTheme.type.labelLarge,
        color = color,
        modifier = Modifier
            .clip(rememberCutCorner(6.dp))
            .background(Carbon800)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

@Composable
private fun EntryCard(entry: CrashEntry, open: Boolean, onToggle: () -> Unit, onCopy: () -> Unit, onShare: () -> Unit) {
    var copied by remember(entry.fileName) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2000L)
            copied = false
        }
    }
    val time = remember(entry.timeMs) { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(entry.timeMs)) }
    val headline = remember(entry.fileName) { entry.firstErrorLine }
    val shown = remember(entry.fileName, entry.text.length) { entry.text.take(RENDER_LIMIT) }
    val cut = entry.text.length > RENDER_LIMIT
    Panel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(time, style = NumStyle.Small, color = TextMid)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        entry.source,
                        style = GameDeckTheme.type.labelMedium,
                        color = if (entry.source.startsWith("UNCAUGHT")) Danger else Warn,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    headline,
                    style = GameDeckTheme.type.bodyMedium,
                    color = TextHigh,
                    maxLines = if (open) 4 else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(12.dp))
            GlyphIcon(Glyph.Chevron, TextMid, Modifier.rotate(if (open) 90f else 0f), size = 18.dp)
        }
        if (open) {
            Box(
                Modifier
                    .padding(horizontal = 12.dp)
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .clip(rememberCutCorner(6.dp))
                    .background(Carbon700)
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp)
            ) {
                SelectionContainer {
                    Text(shown, fontFamily = Mono, fontSize = 11.sp, lineHeight = 15.sp, color = TextLow)
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (cut) {
                    Text(
                        "Showing the first 20,000 characters. Copy for full log",
                        style = GameDeckTheme.type.labelSmall,
                        color = TextLow,
                        modifier = Modifier.weight(1f).padding(start = 12.dp)
                    )
                }
                Text(
                    if (copied) "Copied" else "Copy",
                    style = GameDeckTheme.type.labelLarge,
                    color = BlueText,
                    modifier = Modifier
                        .clickable {
                            onCopy()
                            copied = true
                        }
                        .padding(12.dp)
                )
                Text(
                    "Share",
                    style = GameDeckTheme.type.labelLarge,
                    color = BlueText,
                    modifier = Modifier.clickable(onClick = onShare).padding(12.dp)
                )
            }
        }
    }
}

private fun joinAll(list: List<CrashEntry>): String {
    val out = StringBuilder()
    for ((index, entry) in list.withIndex()) {
        val block = "Report ${index + 1} of ${list.size}\n${entry.text}\n\n"
        if (out.isNotEmpty() && out.length + block.length > TRANSFER_LIMIT) {
            out.append("Older reports left out to fit the clipboard; copy them one by one\n")
            break
        }
        out.append(block)
    }
    return out.toString()
}

private fun copyText(clipboard: ClipboardManager, text: String) {
    try {
        clipboard.setText(AnnotatedString(text.take(TRANSFER_LIMIT)))
    } catch (e: RuntimeException) {
        Log.w(TAG, "Copying the log failed", e)
    }
}

private fun share(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, "GameDeck error log")
        .putExtra(Intent.EXTRA_TEXT, text.take(TRANSFER_LIMIT))
    try {
        context.startActivity(Intent.createChooser(send, "Share log"))
    } catch (e: RuntimeException) {
        Log.w(TAG, "Sharing the log failed", e)
    }
}
