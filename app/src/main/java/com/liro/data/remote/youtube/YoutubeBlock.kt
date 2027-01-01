package com.liro.data.remote.youtube

import java.util.concurrent.TimeUnit

/**
 * YouTube tomó la conexión por un bot. Dura [PAUSE_MS] desde el último aviso o hasta que entregue una canción (se levantó, o
 * ahora se usa otra red).
 * shortcut: vive en memoria, así que al abrir la app no se sabe hasta la primera canción; guardarlo si eso llega a pesar.
 */
internal class YoutubeBlock(private val now: () -> Long = { System.nanoTime() / 1_000_000 }) {
    @Volatile private var markedAt: Long? = null

    val active: Boolean get() = markedAt?.let { now() - it < PAUSE_MS } == true

    fun mark() {
        markedAt = now()
    }

    fun clear() {
        markedAt = null
    }

    companion object {
        val PAUSE_MS = TimeUnit.MINUTES.toMillis(30)
    }
}
