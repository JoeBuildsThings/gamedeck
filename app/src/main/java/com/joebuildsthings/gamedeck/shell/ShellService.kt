package com.joebuildsthings.gamedeck.shell

import android.content.Context
import android.os.Binder
import android.util.Log
import com.joebuildsthings.gamedeck.BuildConfig
import com.joebuildsthings.gamedeck.core.tune.GameTune
import kotlin.system.exitProcess

/**
 * Shizuku starts this class in its own process with shell (uid 2000) privileges, the same
 * access as `adb shell`. It is never declared in the manifest and never runs in the app process.
 *
 * Trust boundary: only GameDeck's own uid may call it, every argument is validated by
 * [ShellPolicy], and each method runs one fixed native command without a shell.
 */
class ShellService private constructor(private val callerUid: Int, private val ownPackage: String) : IShellService.Stub() {

    /** Shizuku 13 and newer pass GameDeck's package context, which carries its uid. */
    constructor(context: Context) : this(context.applicationInfo.uid, BuildConfig.APPLICATION_ID)

    /** Older Shizuku servers pass no context; without a known caller every call is refused. */
    constructor() : this(UNKNOWN_UID, BuildConfig.APPLICATION_ID)

    override fun destroy() {
        exitProcess(0)
    }

    override fun grantFrameAccess(): Boolean = execute(ShellPolicy.grantFrameAccess(ownPackage)).ok

    /** Always starts from a clean slate, so what Android reports afterwards is exactly this request. */
    override fun setGameTune(packageName: String?, resolution: Int, frameCap: Int): String {
        val set = if (resolution == GameTune.FULL && frameCap == GameTune.NO_CAP) null else ShellPolicy.setGame(packageName, resolution, frameCap)
        resetGameMode(packageName)
        if (set != null) execute(set)
        return execute(ShellPolicy.readGame(packageName)).output
    }

    override fun resetGameMode(packageName: String?): Boolean {
        // Android 12 knows no reset; there the mode alone is what GameDeck had changed.
        execute(ShellPolicy.resetGame(packageName))
        return execute(ShellPolicy.standardGameMode(packageName)).ok
    }

    override fun putSystemSetting(key: String?, value: String?): Boolean =
        execute(ShellPolicy.putSetting(key, value)).ok

    override fun deleteSystemSetting(key: String?): Boolean =
        execute(ShellPolicy.deleteSetting(key)).ok

    /** [argv] is built, and so validated, by ShellPolicy before this runs. */
    private fun execute(argv: List<String>): ProcessResult {
        val caller = Binder.getCallingUid()
        if (callerUid == UNKNOWN_UID || caller != callerUid) {
            throw SecurityException("Caller $caller is not allowed")
        }
        val result = ProcessRunner.run(argv)
        if (!result.ok) Log.w(TAG, "${argv[1]} exited with ${result.exitCode}")
        if (result.truncated) Log.w(TAG, "${argv[1]} output truncated at ${ShellPolicy.MAX_OUTPUT_BYTES} bytes")
        return result
    }

    private companion object {
        const val TAG = "GameDeckShell"
        const val UNKNOWN_UID = -1
    }
}
