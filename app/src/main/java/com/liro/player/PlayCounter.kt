package com.liro.player

/**
 * Tiempo que lleva sonando la canción actual, sin contar pausas. Una canción cuenta como escuchada al llegar a
 * [thresholdMs], una sola vez hasta [reset] (cambio de canción o repetición).
 */
class PlayCounter(private val thresholdMs: Long = 30_000) {
    private var playedMs = 0L
    private var playingSince: Long? = null
    var counted = false
        private set

    fun onPlaying(now: Long) {
        if (playingSince == null) playingSince = now
    }

    fun onPaused(now: Long) {
        playingSince?.let { playedMs += now - it }
        playingSince = null
    }

    /** Lo que falta para contar, a [now]. */
    fun remainingMs(now: Long): Long = (thresholdMs - playedMs - (playingSince?.let { now - it } ?: 0)).coerceAtLeast(0)

    /** true solo la primera vez que se llega al umbral. */
    fun tryCount(now: Long): Boolean {
        if (counted || remainingMs(now) > 0) return false
        counted = true
        return true
    }

    /** Nueva canción (o la misma otra vez): empieza de cero; si ya sonaba, sigue midiendo desde [now]. */
    fun reset(now: Long, isPlaying: Boolean) {
        playedMs = 0
        counted = false
        playingSince = if (isPlaying) now else null
    }
}
