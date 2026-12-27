package com.joebuildsthings.gamedeck.shell

import android.content.Context
import android.content.pm.PackageManager
import android.os.RemoteException
import android.os.SystemClock
import android.util.Log
import com.joebuildsthings.gamedeck.CrashLog
import com.joebuildsthings.gamedeck.core.tune.GameTune
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuProvider
import rikka.sui.Sui

enum class ShellState { NotInstalled, NotRunning, NeedsPermission, Ready }

/**
 * GameDeck's way to Shizuku, which gives an app the same access as `adb shell` without root.
 *
 * Commands run in Shizuku's own running service. Its other way, a "user service", starts a helper
 * process for the app, and with Shizuku 13.6 that helper dies at once on Infinix, Tecno, itel and
 * many MediaTek phones without ever answering (RikkaApps/Shizuku issues 1198 and 2048).
 *
 * Works in both processes and uses no coroutines, so the overlay stays small. Everything that runs a
 * command blocks: never call it on the main thread. Every command is built by [ShellPolicy].
 */
object Shell {
    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val TAG = "GameDeckShell"
    private const val REQUEST_CODE = 4210
    private const val ROOT_UID = 0
    private const val POLL_MS = 100L

    /**
     * Call before anything else in both processes. Shizuku hands its connection to an app only once,
     * so the overlay process receives it: that one lives as long as the game, while Android may clear
     * the lobby at any time.
     */
    fun shareBetweenProcesses(isOverlay: Boolean) = ShizukuProvider.enableMultiProcessSupport(isOverlay)

    fun state(context: Context): ShellState = try {
        when {
            !Shizuku.pingBinder() || Shizuku.isPreV11() -> if (isInstalled(context)) ShellState.NotRunning else ShellState.NotInstalled
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> ShellState.Ready
            else -> ShellState.NeedsPermission
        }
    } catch (e: RuntimeException) {
        // The connection can die between the ping and the permission check.
        Log.w(TAG, "Shizuku state check failed", e)
        if (isInstalled(context)) ShellState.NotRunning else ShellState.NotInstalled
    }

    /** Gives a process that has just started a moment to receive the connection. Blocks. */
    fun awaitReady(context: Context, timeoutMs: Long): Boolean {
        val end = SystemClock.elapsedRealtime() + timeoutMs
        while (state(context) != ShellState.Ready) {
            if (SystemClock.elapsedRealtime() >= end) return false
            SystemClock.sleep(POLL_MS)
        }
        return true
    }

    fun requestPermission() {
        try {
            if (Shizuku.pingBinder() && !Shizuku.isPreV11()) Shizuku.requestPermission(REQUEST_CODE)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Shizuku permission request failed", e)
        }
    }

    /** True when the player started Shizuku with root. */
    fun isRoot(context: Context): Boolean = try {
        state(context) == ShellState.Ready && Shizuku.getUid() == ROOT_UID
    } catch (e: RuntimeException) {
        Log.w(TAG, "Shizuku uid check failed", e)
        false
    }

    /** Lets GameDeck itself read frame times and hold battery saver off. Survives reboots. */
    fun grantAccess(context: Context): Boolean =
        ShellPolicy.GRANTS.map { checked(context, "Live FPS and battery saver", ShellPolicy.grant(context.packageName, it)) }.all { it }

    fun liftBatteryLimits(context: Context): Boolean =
        checked(context, "Unrestricted battery", ShellPolicy.liftBatteryLimits(context.packageName))

    fun closeSpareApps(context: Context): Boolean = checked(context, "Boost", ShellPolicy.closeSpareApps())

    /** What the core groups use now, or null when there is nothing to raise. Rooted phones only. */
    fun cpuSnapshot(context: Context): String? =
        if (isRoot(context)) governor(context).snapshot().ifEmpty { null } else null

    fun holdCpuAtTop(context: Context, snapshot: String): Boolean = isRoot(context) && governor(context).holdAtTop(snapshot)

    fun restoreCpu(context: Context, before: String): Boolean = isRoot(context) && governor(context).restore(before)

    /**
     * What Android reports for the game afterwards, or null when Shizuku did not answer. Always
     * starts from a clean slate, so the report is exactly this request.
     */
    fun setGameTune(context: Context, packageName: String, tune: GameTune): String? {
        resetGameMode(context, packageName)
        if (!tune.isDefault) checked(context, "Game tuning", ShellPolicy.setGame(packageName, tune.resolution, tune.frameCap))
        return run(context, ShellPolicy.readGame(packageName))?.takeIf { it.ok }?.output
    }

    fun resetGameMode(context: Context, packageName: String): Boolean {
        // Android 12 knows no reset; there the mode alone is what GameDeck had changed.
        run(context, ShellPolicy.resetGame(packageName))
        return run(context, ShellPolicy.standardGameMode(packageName))?.ok == true
    }

    fun putSystemSetting(context: Context, key: String, value: String): Boolean =
        run(context, ShellPolicy.putSetting(key, value))?.ok == true

    fun deleteSystemSetting(context: Context, key: String): Boolean =
        run(context, ShellPolicy.deleteSetting(key))?.ok == true

    private fun governor(context: Context) =
        CpuGovernor { argv, input -> run(context, argv, input)?.takeIf { it.ok }?.output }

    /** A command the player asked for. When the phone refuses it, the phone's own reason goes to Logs. */
    private fun checked(context: Context, what: String, argv: List<String>): Boolean {
        val result = run(context, argv) ?: return false
        if (!result.ok) {
            val reason = result.output.trim().ifEmpty { "No answer in ${ShellPolicy.TIMEOUT_SECONDS} seconds" }
            CrashLog.recordNote(context, System.currentTimeMillis(), what, "${argv.drop(1).joinToString(" ")}\nExit code ${result.exitCode}\n$reason")
        }
        return result.ok
    }

    /** Null when Shizuku is not ready. */
    @Synchronized
    private fun run(context: Context, argv: List<String>, input: String? = null): CommandResult? {
        if (state(context) != ShellState.Ready) return null
        return try {
            val server = IShizukuService.Stub.asInterface(Shizuku.getBinder())
            RemoteCommand.finish(server.newProcess(argv.toTypedArray(), null, null), input)
        } catch (e: RemoteException) {
            failed(argv, e)
        } catch (e: RuntimeException) {
            failed(argv, e)
        } catch (e: java.io.IOException) {
            failed(argv, e)
        }
    }

    private fun failed(argv: List<String>, e: Exception): CommandResult {
        Log.w(TAG, "${argv[1]} failed", e)
        return CommandResult(-1, e.toString())
    }

    private fun isInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }
}

/** What the lobby's screens show about Shizuku. Lobby process only. */
object ShellStatus {
    private val _state = MutableStateFlow(ShellState.NotInstalled)
    val state: StateFlow<ShellState> = _state.asStateFlow()

    fun init(context: Context) {
        val app = context.applicationContext
        Shizuku.addBinderReceivedListenerSticky { refresh(app) }
        Shizuku.addBinderDeadListener { refresh(app) }
        Shizuku.addRequestPermissionResultListener { _, _ -> refresh(app) }
        refresh(app)
    }

    fun refresh(context: Context) {
        _state.value = Shell.state(context)
    }

    private var asked = false

    /** Fetches the connection from the overlay process, starting it if needed. Blocks. */
    @Synchronized
    fun connect(context: Context) {
        if (asked) return
        asked = true
        // Sui, the Magisk version, answers every process by itself.
        if (!Sui.init(context.packageName)) ShizukuProvider.requestBinderForNonProviderProcess(context.applicationContext)
    }
}
