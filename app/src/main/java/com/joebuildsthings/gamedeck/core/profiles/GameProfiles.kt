package com.joebuildsthings.gamedeck.core.profiles

import android.content.Context
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs

/** What GameDeck turns on automatically when this game opens. */
data class GameProfile(
    val focus: Boolean = false,
    val boost: Boolean = false,
    val brightnessLock: Boolean = false,
    val reticle: Boolean = false
) {
    /** Compact storage form, e.g. "1010". Pure, unit tested. */
    fun encode(): String = listOf(focus, boost, brightnessLock, reticle).joinToString("") { if (it) "1" else "0" }

    companion object {
        fun decode(raw: String?): GameProfile {
            val c = raw.orEmpty().padEnd(4, '0')
            return GameProfile(c[0] == '1', c[1] == '1', c[2] == '1', c[3] == '1')
        }
    }
}

object GameProfiles {
    fun get(context: Context, packageName: String): GameProfile =
        GameProfile.decode(GameDeckPrefs.gameProfile(context, packageName))

    fun save(context: Context, packageName: String, profile: GameProfile) {
        GameDeckPrefs.saveGameProfile(context, packageName, profile.encode())
    }

    fun update(context: Context, packageName: String, change: (GameProfile) -> GameProfile): GameProfile {
        val next = change(get(context, packageName))
        save(context, packageName, next)
        return next
    }
}
