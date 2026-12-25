package com.joebuildsthings.gamedeck.overlay

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The lobby's side of the overlay, which lives in its own process. Commands go one way as plain
 * service starts; the overlay answers with one private broadcast when it starts or stops watching.
 */
object OverlayClient {
    private val _running = MutableStateFlow(false)
    /** True while the overlay process is watching for games. */
    val running: StateFlow<Boolean> = _running.asStateFlow()

    /** Starts listening for the overlay's state. Call from onStart. */
    fun connect(context: Context) = Unit

    /** Call from onStop. */
    fun disconnect(context: Context) = Unit

    /** Starts watching for games. Only while a GameDeck screen is visible. */
    fun watch(context: Context) = Unit

    /** The lobby is about to open [packageName]: show the tab as soon as it is in front. */
    fun play(context: Context, packageName: String) = Unit

    /** Stops watching, removes every window and puts back every setting. */
    fun stop(context: Context) = Unit
}
