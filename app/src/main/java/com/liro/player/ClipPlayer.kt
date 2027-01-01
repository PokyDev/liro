package com.liro.player

import android.content.Context
import android.os.SystemClock
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import javax.inject.Inject
import kotlin.math.abs

/**
 * Pinta el videoclip siguiendo a la música, que suena en [PlaybackService]: es otro reproductor, mudo y sin foco de
 * audio, así que nada de lo que le pase la para. Usar solo desde el hilo principal; quien lo crea lo libera.
 */
@OptIn(UnstableApi::class)
class ClipPlayer @Inject constructor(@ApplicationContext private val context: Context) {

    private val _aspect = MutableStateFlow<Float?>(null)
    /** Ancho / alto de la imagen, desde que hay un fotograma pintado y a tiempo; null: aún no hay nada que enseñar. */
    val aspect: StateFlow<Float?> = _aspect.asStateFlow()

    private var player: ExoPlayer? = null
    private var view: TextureView? = null
    /** La proporción del fotograma ya pintado, se enseñe o no. */
    private var frameAspect: Float? = null
    /** Cuánto se salta por delante de la música: lo que tarda este teléfono, aprendido de los saltos anteriores. */
    private var lead = OPEN_LEAD_MS

    /** El video pasa a pintarse en [view]; la de antes se queda con su último fotograma. */
    fun attach(view: TextureView) {
        if (this.view === view) return
        this.view = view
        player?.setVideoTextureView(view)
    }

    /** Durante un cambio de canción conviven dos vistas: soltar la vieja no quita la nueva. */
    fun detach(view: TextureView) {
        if (this.view === view) this.view = null
        player?.clearVideoTextureView(view)
    }

    /**
     * Reproduce [file] a la par de la música hasta que se cancela. Lanza [PlaybackException] si no se puede reproducir.
     * Abrir o saltar tarda de 0,3 a 1,5 s: con la música sonando se salta por delante de ella ([lead]) y el video espera quieto a
     * que llegue. Saltando a donde iba, siempre llegaba tarde, volvía a saltar y se veía a tirones.
     */
    suspend fun follow(file: File, isPlaying: () -> Boolean, isBuffering: () -> Boolean, positionMs: () -> Long): Nothing {
        val p = player ?: build().also { player = it }
        try {
            var jumpedAt = SystemClock.elapsedRealtime()
            var framesBefore = 0
            lead = maxOf(lead, OPEN_LEAD_MS)
            var waiting = true
            fun target(): Long = (positionMs() + if (isPlaying() || isBuffering()) lead else 0).let { if (p.duration != C.TIME_UNSET) minOf(it, p.duration) else it }
            p.playWhenReady = false
            p.setMediaItem(MediaItem.fromUri(file.toUri()), target())
            p.prepare()
            while (true) {
                p.playerError?.let { throw it }
                // La música cargando (al mover la barra) no es una pausa: seguirá enseguida, y el video la espera por delante.
                val playing = isPlaying() || isBuffering()
                var pause = SYNC_MS
                // Mientras busca, el desfase no dice nada. Y "listo" no basta: al volver a la app lo dice sin tener aún dónde pintar.
                val jumping = jumpedAt > 0 && p.playbackState != Player.STATE_ENDED && p.framesShown() <= framesBefore &&
                    SystemClock.elapsedRealtime() - jumpedAt < JUMP_TIMEOUT_MS
                if (p.playbackState != Player.STATE_BUFFERING && !jumping) {
                    if (jumpedAt > 0) {
                        lead = nextLead(lead, SystemClock.elapsedRealtime() - jumpedAt)
                        jumpedAt = 0
                    }
                    val music = if (p.duration != C.TIME_UNSET) minOf(positionMs(), p.duration) else positionMs()
                    val ahead = p.currentPosition - music
                    if (waiting && playing && clipWaits(ahead)) {
                        pause = minOf(ahead, SYNC_MS)
                    } else {
                        waiting = false
                        val correction = clipCorrection(-ahead, playing)
                        if (correction.seek) {
                            waiting = playing
                            jumpedAt = SystemClock.elapsedRealtime()
                            framesBefore = p.framesShown()
                            p.seekTo(target())
                        } else {
                            showFrame()
                        }
                        if (p.playbackParameters.speed != correction.speed) p.playbackParameters = PlaybackParameters(correction.speed)
                    }
                }
                p.playWhenReady = isPlaying() && !waiting
                delay(pause)
            }
        } finally {
            _aspect.value = null
            frameAspect = null
            p.stop() // suelta el decodificador
            p.clearMediaItems()
        }
    }

    private fun ExoPlayer.framesShown(): Int = videoDecoderCounters?.run { ensureUpdated(); renderedOutputBufferCount } ?: 0

    /** El fotograma que espera a la música no se enseña al empezar: se vería congelado. */
    private fun showFrame() {
        if (_aspect.value != frameAspect) _aspect.value = frameAspect
    }

    private fun build() = ExoPlayer.Builder(context).build().apply {
        trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
        addListener(object : Player.Listener {
            private var size = VideoSize.UNKNOWN

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                size = videoSize
            }

            override fun onRenderedFirstFrame() {
                frameAspect = if (size.height > 0) size.width * size.pixelWidthHeightRatio / size.height else 16f / 9f
            }
        })
        view?.let(::setVideoTextureView)
    }

    fun release() {
        player?.release()
        player = null
    }

    private companion object {
        const val SYNC_MS = 100L
        /** Sin fotograma nuevo en este tiempo se vuelve a intentar: el video no se queda esperando para siempre. */
        const val JUMP_TIMEOUT_MS = 5_000L
    }
}

internal data class ClipCorrection(val speed: Float = 1f, val seek: Boolean = false)

/** [offsetMs]: cuánto va la música por delante del video. Poco se recupera corriendo un 5 %, sin que se note; mucho, saltando. */
internal fun clipCorrection(offsetMs: Long, playing: Boolean): ClipCorrection = when {
    abs(offsetMs) < IN_SYNC_MS -> ClipCorrection()
    !playing || abs(offsetMs) > MAX_NUDGE_MS -> ClipCorrection(seek = true)
    else -> ClipCorrection(speed = if (offsetMs > 0) 1.05f else 0.95f)
}

/** [aheadMs]: cuánto lleva el video parado por delante de la música. De más, es que la música saltó hacia atrás: no se espera. */
internal fun clipWaits(aheadMs: Long): Boolean = aheadMs in 1..MAX_LEAD_MS

/** El próximo adelanto: cubre lo que tardó este salto y, si van saliendo rápidos, baja poco a poco (depende del punto del video). */
internal fun nextLead(leadMs: Long, tookMs: Long): Long = maxOf(leadMs * 9 / 10, tookMs + LEAD_MARGIN_MS).coerceIn(MIN_LEAD_MS, MAX_LEAD_MS)

private const val LEAD_MARGIN_MS = 250L
/** Al abrir o volver a la app, con todo cargando a la vez, tarda más que en un salto normal; mientras, se ve la portada. */
private const val OPEN_LEAD_MS = 1_700L
private const val MIN_LEAD_MS = 1_200L
private const val MAX_LEAD_MS = 3_000L
private const val IN_SYNC_MS = 40L
private const val MAX_NUDGE_MS = 250L
