package com.liro.player

import android.content.Context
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
    /** Ancho / alto de la imagen, desde que hay un fotograma pintado; null: aún no hay nada que enseñar. */
    val aspect: StateFlow<Float?> = _aspect.asStateFlow()

    private var player: ExoPlayer? = null
    private var view: TextureView? = null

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

    /** Reproduce [file] a la par de la música hasta que se cancela. Lanza [PlaybackException] si no se puede reproducir. */
    suspend fun follow(file: File, isPlaying: () -> Boolean, positionMs: () -> Long): Nothing {
        val p = player ?: build().also { player = it }
        try {
            p.setMediaItem(MediaItem.fromUri(file.toUri()), positionMs())
            p.prepare()
            while (true) {
                p.playerError?.let { throw it }
                p.playWhenReady = isPlaying()
                // Mientras busca, el desfase no dice nada.
                if (p.playbackState != Player.STATE_BUFFERING) align(p, positionMs())
                delay(SYNC_MS)
            }
        } finally {
            _aspect.value = null
            p.stop() // suelta el decodificador
            p.clearMediaItems()
        }
    }

    private fun align(p: ExoPlayer, musicMs: Long) {
        val target = if (p.duration != C.TIME_UNSET) minOf(musicMs, p.duration) else musicMs
        val correction = clipCorrection(target - p.currentPosition, p.playWhenReady)
        if (correction.seek) p.seekTo(target)
        if (p.playbackParameters.speed != correction.speed) p.playbackParameters = PlaybackParameters(correction.speed)
    }

    private fun build() = ExoPlayer.Builder(context).build().apply {
        trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
        addListener(object : Player.Listener {
            private var size = VideoSize.UNKNOWN

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                size = videoSize
            }

            override fun onRenderedFirstFrame() {
                _aspect.value = if (size.height > 0) size.width * size.pixelWidthHeightRatio / size.height else 16f / 9f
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
    }
}

internal data class ClipCorrection(val speed: Float = 1f, val seek: Boolean = false)

/** [offsetMs]: cuánto va la música por delante del video. Poco se recupera corriendo un 5 %, sin que se note; mucho, saltando. */
internal fun clipCorrection(offsetMs: Long, playing: Boolean): ClipCorrection = when {
    abs(offsetMs) < IN_SYNC_MS -> ClipCorrection()
    !playing || abs(offsetMs) > MAX_NUDGE_MS -> ClipCorrection(seek = true)
    else -> ClipCorrection(speed = if (offsetMs > 0) 1.05f else 0.95f)
}

private const val IN_SYNC_MS = 40L
private const val MAX_NUDGE_MS = 250L
