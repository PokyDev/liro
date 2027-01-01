package com.liro.player

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Por dónde va de verdad la música. Con solo audio, ExoPlayer refresca su posición cada ~300 ms, y el MediaController estima a partir
 * de alguna de esas y se corrige a golpes de hasta medio segundo: a la barra le da igual, al videoclip lo hacía saltar. Aquí se suma
 * lo que ha pasado desde que se leyó. El servicio vive en el mismo proceso y deja su reproductor en [player].
 */
@Singleton
class PlaybackClock @Inject constructor() {
    internal var player: Player? = null
    /** `SystemClock.elapsedRealtime()` de la última lectura; la escribe el hilo del reproductor. */
    @Volatile private var readAt = 0L

    /** null: el servicio aún no está. Solo desde el hilo principal. */
    val positionMs: Long? get() = player?.run { currentPosition + if (isPlaying) staleness(SystemClock.elapsedRealtime() - readAt) else 0 }

    /** El audio que pasa por [sink] marca cuándo se lee la posición. */
    @OptIn(UnstableApi::class)
    internal fun watch(sink: AudioSink): AudioSink = object : ForwardingAudioSink(sink) {
        override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
            readAt = SystemClock.elapsedRealtime()
            return super.getCurrentPositionUs(sourceEnded)
        }
    }
}

/** Recién reanudada, la última lectura es de antes de la pausa: no cuenta. */
internal fun staleness(ageMs: Long): Long = if (ageMs in 0..MAX_STALE_MS) ageMs else 0

private const val MAX_STALE_MS = 1_000L
