package com.liro.player

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.os.bundleOf
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.liro.model.Song
import com.liro.model.SongDetails
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/** Lo que la UI necesita saber del reproductor del servicio. */
data class PlaybackState(
    val song: Song? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    /** -1 si se desconoce. */
    val durationMs: Long = -1,
    val mode: PlaybackMode = PlaybackMode.ONCE,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    /** La canción está en una lista (búsqueda, en el futuro biblioteca o playlist): hay a dónde avanzar. */
    val hasQueue: Boolean = false,
    val hasError: Boolean = false,
)

/**
 * La UI habla con [PlaybackService] a través de un MediaController y recibe su estado como StateFlow.
 * Mientras está conectada mantiene vivo el servicio: quien la crea la libera con [release].
 * Usar solo desde el hilo principal.
 */
class PlayerConnection @Inject constructor(
    @ApplicationContext context: Context,
    analyzer: SpectrumAnalyzer,
    resolver: StreamResolver,
) {
    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    /** Nivel (0–1) de cada banda de frecuencia del audio que suena, graves primero. */
    val levels: StateFlow<List<Float>> = analyzer.levels

    /** Likes y vistas por URL de canción, llegan al resolver el audio. */
    val details: StateFlow<Map<String, SongDetails>> = resolver.details

    private var controller: MediaController? = null
    /** Lo pedido antes de conectar (al abrir la app) se hace al conectar. */
    private val pending = mutableListOf<(MediaController) -> Unit>()

    private val future = MediaController.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java)))
        .setListener(object : MediaController.Listener {
            override fun onExtrasChanged(controller: MediaController, extras: Bundle) = publish()
        })
        .buildAsync()
        .apply {
            addListener({
                val connected = runCatching { get() }.getOrNull() ?: return@addListener
                controller = connected
                connected.addListener(object : Player.Listener {
                    override fun onEvents(player: Player, events: Player.Events) = publish()
                })
                publish()
                pending.forEach { it(connected) }
                pending.clear()
            }, ContextCompat.getMainExecutor(context))
        }

    val positionMs: Long get() = controller?.currentPosition ?: 0

    /** Empieza [song] con [queue] como cola (si la canción no está en ella, suena sola). */
    fun play(song: Song, queue: List<Song>) = withController { c ->
        val list = queue.takeIf { song in it } ?: listOf(song)
        c.setMediaItems(list.map { it.toMediaItem() }, list.indexOf(song), 0)
        c.prepare()
        c.play()
    }

    /**
     * La cola pasa a ser [queue] sin cortar la canción que suena. Si la canción no está en [queue] (lista borrada,
     * cambiada o app cerrada) queda sola: Anterior, Siguiente y Avance automático se deshabilitan.
     */
    fun syncQueue(queue: List<Song>) = withController { c ->
        val current = c.currentMediaItem ?: return@withController
        val index = queue.indexOfFirst { it.url == current.mediaId }
        val target = if (index >= 0) queue.map { it.toMediaItem() } else listOf(current)
        val targetIndex = index.coerceAtLeast(0)
        if (target.map { it.mediaId } == List(c.mediaItemCount) { c.getMediaItemAt(it).mediaId }) return@withController
        // Primero lo de después: cambiar lo de antes mueve el índice de la actual.
        val currentIndex = c.currentMediaItemIndex
        c.replaceMediaItems(currentIndex + 1, c.mediaItemCount, target.drop(targetIndex + 1))
        c.replaceMediaItems(0, currentIndex, target.take(targetIndex))
    }

    fun playPause() = withController { c ->
        when {
            c.isPlaying -> c.pause()
            else -> {
                if (c.playbackState == Player.STATE_IDLE) c.prepare()
                if (c.playbackState == Player.STATE_ENDED) c.seekTo(0)
                c.play()
            }
        }
    }

    fun seekTo(positionMs: Long) = withController { it.seekTo(positionMs) }

    fun previous() = withController { it.seekToPreviousMediaItem() }

    fun next() = withController { it.seekToNextMediaItem() }

    fun setMode(mode: PlaybackMode) = withController {
        it.sendCustomCommand(SessionCommand(PlaybackService.ACTION_MODE, Bundle.EMPTY), bundleOf(PlaybackService.KEY_MODE to mode.name))
    }

    /** Tras un error: vuelve a preparar en el mismo punto (el audio se resuelve otra vez si hace falta). */
    fun retry() = withController {
        it.prepare()
        it.play()
    }

    /** La música para y la notificación desaparece. */
    fun close() = withController { it.stop() }

    fun release() {
        pending.clear()
        MediaController.releaseFuture(future)
        controller = null
    }

    private fun withController(action: (MediaController) -> Unit) {
        controller?.let(action) ?: pending.add(action)
    }

    private fun publish() {
        val c = controller ?: return
        val song = c.currentMediaItem?.toSong()
        _state.value = PlaybackState(
            song = song,
            isPlaying = c.isPlaying,
            isBuffering = c.playbackState == Player.STATE_BUFFERING,
            durationMs = c.duration.takeIf { it > 0 } ?: -1,
            mode = c.sessionExtras.getString(PlaybackService.KEY_MODE)?.let(PlaybackMode::valueOf) ?: PlaybackMode.ONCE,
            hasPrevious = c.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS),
            hasNext = c.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT),
            hasQueue = c.mediaItemCount > 1,
            hasError = c.playerError != null,
        )
    }
}

private const val KEY_DURATION = "liro.duration"
private const val KEY_THUMBNAIL = "liro.thumbnail"
private const val KEY_VIEWS = "liro.views"
private const val KEY_ARTWORK = "liro.artwork"
private const val KEY_LOCAL_ARTWORK = "liro.localArtwork"

/** El id es la URL de la canción; lo demás viaja en los metadatos para reconstruir la [Song] al volver a la app. */
internal fun Song.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(url)
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setArtworkUri(shownArtwork?.toUri())
            .setExtras(
                bundleOf(
                    KEY_DURATION to durationSeconds,
                    KEY_THUMBNAIL to thumbnailUrl,
                    KEY_VIEWS to viewCount,
                    KEY_ARTWORK to artworkUrl,
                    KEY_LOCAL_ARTWORK to localArtwork,
                ),
            )
            .build(),
    )
    .build()

internal fun MediaItem.toSong(): Song {
    val extras = mediaMetadata.extras
    return Song(
        url = mediaId,
        title = mediaMetadata.title?.toString().orEmpty(),
        artist = mediaMetadata.artist?.toString().orEmpty(),
        durationSeconds = extras?.getLong(KEY_DURATION, -1) ?: -1,
        thumbnailUrl = extras?.getString(KEY_THUMBNAIL),
        viewCount = extras?.getLong(KEY_VIEWS, -1) ?: -1,
        artworkUrl = extras?.getString(KEY_ARTWORK),
        localArtwork = extras?.getString(KEY_LOCAL_ARTWORK),
    )
}
