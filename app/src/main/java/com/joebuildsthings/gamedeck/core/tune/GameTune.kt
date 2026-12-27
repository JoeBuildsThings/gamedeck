package com.joebuildsthings.gamedeck.core.tune

/**
 * What GameDeck asks Android to do for one game: draw fewer pixels, or hold a frame rate.
 * Pure, unit tested.
 */
data class GameTune(
    /** Share of the full resolution on each side, in percent. 100 leaves the game alone. */
    val resolution: Int = FULL,
    /** Frames per second the game may not pass. 0 leaves the game alone. */
    val frameCap: Int = NO_CAP
) {
    val isDefault: Boolean get() = resolution == FULL && frameCap == NO_CAP

    /** The form Android expects: "0.7", or "0.55". */
    val ratio: String get() = if (resolution % 10 == 0) "0.${resolution / 10}" else "0.$resolution"

    /** Compact storage form, such as "70/60". */
    fun encode(): String = "$resolution/$frameCap"

    companion object {
        const val FULL = 100
        const val NO_CAP = 0
        val RESOLUTIONS = listOf(100, 85, 70, 55)
        val FRAME_CAPS = listOf(NO_CAP, 30, 45, 60)

        /** Unknown or damaged values fall back to leaving the game alone. */
        fun decode(raw: String?): GameTune {
            val parts = raw.orEmpty().split('/')
            return GameTune(
                resolution = parts.getOrNull(0)?.toIntOrNull()?.takeIf { it in RESOLUTIONS } ?: FULL,
                frameCap = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in FRAME_CAPS } ?: NO_CAP
            )
        }
    }
}
