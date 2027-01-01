package com.liro.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.liro.MainActivity
import com.liro.R
import com.liro.data.repository.ClipRepository
import com.liro.data.repository.ListeningRepository
import com.liro.data.repository.MixRepository
import com.liro.data.repository.SettingsRepository
import com.liro.data.repository.SongKindRepository
import com.liro.model.PlaybackIssue
import com.liro.model.RETRY_DELAY_MS
import com.liro.model.RecoveryStep
import com.liro.model.SongUnavailableException
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.inject.Inject

/**
 * Dueño del reproductor: la música sigue con la app cerrada y se controla desde la notificación, la pantalla de bloqueo
 * y los auriculares. La cola es la playlist de ExoPlayer: el mix de la canción que se tocó (lo arma PlayerViewModel) o una
 * lista de la Biblioteca o de Favoritos en su orden, a la que [extendList] añade el mix de la última.
 * Notificación: ⏮ ⏯ ⏭ + Modo y Cerrar. Sin lista, Anterior/Siguiente desaparecen dejando su hueco.
 */
@OptIn(UnstableApi::class)
@AndroidEntryPoint
class PlaybackService : MediaSessionService() {

    @Inject lateinit var analyzer: SpectrumAnalyzer
    @Inject lateinit var resolver: StreamResolver
    @Inject lateinit var listening: ListeningRepository
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var kinds: SongKindRepository
    @Inject lateinit var clips: ClipRepository
    @Inject lateinit var clock: PlaybackClock
    @Inject lateinit var mixes: MixRepository

    private lateinit var exoPlayer: ExoPlayer
    private val handler = Handler(Looper.getMainLooper())
    private val counter = PlayCounter()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var session: MediaSession? = null
    private var mode = PlaybackMode.ONCE
    /** Ajustes › Avanzar siempre: "Sin modo" pasa a ser Avance automático. */
    private var alwaysAutoNext = false
    /** La canción terminó sin modo y espera en 0:00: activar Avance automático la da por escuchada. */
    private var ended = false
    /** Canción que ya se volvió a resolver tras un 403: solo se reintenta una vez. */
    private var retried403: String? = null
    /** La canción que no suena y en qué paso va su recuperación; null si todo suena. */
    private var recovery: Recovery? = null
    /** Canción cuyo videoclip ya se preparó. */
    private var clipFor: String? = null
    private var clipJob: Job? = null
    /** La última descargada cuyo mix ya se pidió (aunque fallara): se vuelve a pedir cuando deja de ser la que suena. */
    private var mixFor: String? = null
    private var mixJob: Job? = null
    private var mixLoading = false

    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelName(R.string.notification_channel)
                .build()
                .apply { setSmallIcon(R.drawable.ic_notification) },
        )
        exoPlayer = buildExoPlayer().apply { addListener(PlayerEvents()) }
        clock.player = exoPlayer
        // Tocar la notificación abre la app con el detalle de la canción, como tocar el mini-player.
        val openPlayer = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_PLAYER, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, QueuePlayer(exoPlayer))
            .setCallback(SessionCallback())
            .setSessionActivity(openPlayer)
            .build()
        applyMode(PlaybackMode.ONCE)
        scope.launch(Dispatchers.Main) {
            settings.alwaysAutoNext.collect {
                alwaysAutoNext = it
                applyMode(mode)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        handler.removeCallbacks(countPlay)
        handler.removeCallbacks(retry)
        clearClip()
        scope.cancel()
        clock.player = null
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private fun buildExoPlayer(): ExoPlayer {
        // El "oído" de las ondas: analiza el audio decodificado que suena.
        val renderers = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
                clock.watch(DefaultAudioSink.Builder(context).setAudioProcessors(arrayOf(TeeAudioProcessor(analyzer))).build())
        }
        return ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(resolver.dataSourceFactory).setLoadErrorHandlingPolicy(StreamLoadErrorPolicy()))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true) // pausa al desconectar los auriculares
            // Empieza a sonar con 1 s de audio (2,5 s por defecto): en audio progresivo eso llega casi al instante.
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(
                        DefaultLoadControl.DEFAULT_MIN_BUFFER_MS,
                        DefaultLoadControl.DEFAULT_MAX_BUFFER_MS,
                        /* bufferForPlaybackMs = */ 1_000,
                        /* bufferForPlaybackAfterRebufferMs = */ 2_000,
                    )
                    .build(),
            )
            .build()
    }

    /** Repetir y Avance automático se excluyen, por eso son un solo modo. Se publica a la UI en las extras de la sesión. */
    private fun applyMode(requested: PlaybackMode) {
        val newMode = if (requested == PlaybackMode.ONCE && alwaysAutoNext) PlaybackMode.AUTO_NEXT else requested
        mode = newMode
        if (newMode == PlaybackMode.AUTO_NEXT && ended && exoPlayer.currentPosition == 0L && exoPlayer.hasNextMediaItem()) {
            exoPlayer.seekToNextMediaItem()
            exoPlayer.play()
        }
        exoPlayer.repeatMode = if (newMode == PlaybackMode.REPEAT) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        exoPlayer.pauseAtEndOfMediaItems = newMode == PlaybackMode.ONCE
        publishExtras()
        session?.setMediaButtonPreferences(listOf(modeButton(newMode), closeButton()))
    }

    /** El modo y la recuperación viajan a la UI en las extras de la sesión. */
    private fun publishExtras() {
        val session = session ?: return
        session.setSessionExtras(
            Bundle().apply {
                // Sin anterior/siguiente su hueco queda vacío: los demás botones no cambian de sitio.
                putBoolean(MediaConstants.EXTRAS_KEY_SLOT_RESERVATION_SEEK_TO_PREV, true)
                putBoolean(MediaConstants.EXTRAS_KEY_SLOT_RESERVATION_SEEK_TO_NEXT, true)
                putString(KEY_MODE, mode.name)
                putBoolean(KEY_MIX_LOADING, mixLoading)
                recovery?.let {
                    putString(KEY_ISSUE, it.issue.name)
                    putString(KEY_RECOVERY, it.step.name)
                    putLong(KEY_RETRY_AT, it.retryAt)
                }
            },
        )
    }

    private fun setRecovery(value: Recovery?) {
        if (value == recovery) return
        if (value?.step != RecoveryStep.WAITING) handler.removeCallbacks(retry)
        recovery = value
        publishExtras()
    }

    /** Fin de la cuenta atrás: la misma canción otra vez, con la URL resuelta de nuevo. Suena si no se pausó. */
    private val retry = Runnable {
        val current = recovery?.takeIf { it.step == RecoveryStep.WAITING } ?: return@Runnable
        setRecovery(current.copy(step = RecoveryStep.RETRYING, retryAt = 0))
        resolver.invalidate(current.url)
        exoPlayer.prepare()
    }

    /**
     * No suena: aviso con el motivo y 3 s → un reintento → otra subida del mismo tema → la siguiente de la cola.
     * Sin conexión no se salta (la siguiente tampoco sonaría): se reintenta cada 3 s hasta que vuelva la red.
     * Si YouTube bloqueó la conexión se para a la primera: insistir o saltar solo alarga el bloqueo.
     */
    private fun recover(item: MediaItem, issue: PlaybackIssue) {
        val current = recovery?.takeIf { it.url == item.mediaId }
        val offlineAgain = issue == PlaybackIssue.OFFLINE && current?.step == RecoveryStep.RETRYING
        when {
            issue == PlaybackIssue.BLOCKED && resolver.blocked -> setRecovery(Recovery(item.mediaId, issue, RecoveryStep.FAILED))
            current == null || current.step == RecoveryStep.FAILED || offlineAgain -> {
                setRecovery(Recovery(item.mediaId, issue, RecoveryStep.WAITING, SystemClock.elapsedRealtime() + RETRY_DELAY_MS))
                handler.removeCallbacks(retry)
                handler.postDelayed(retry, RETRY_DELAY_MS)
            }
            current.step == RecoveryStep.RETRYING -> {
                setRecovery(current.copy(issue = issue, step = RecoveryStep.ALTERNATIVE))
                resolver.useAlternative(item.toSong(), issue)
                exoPlayer.prepare()
            }
            current.step == RecoveryStep.ALTERNATIVE && exoPlayer.hasNextMediaItem() -> {
                exoPlayer.seekToNextMediaItem() // la transición limpia la recuperación
                exoPlayer.prepare()
            }
            // Sin siguiente: queda parada con el motivo y el botón Reintentar.
            current.step == RecoveryStep.ALTERNATIVE -> setRecovery(current.copy(step = RecoveryStep.FAILED))
            else -> Unit // WAITING: la cuenta atrás ya está en marcha
        }
    }

    private fun modeButton(mode: PlaybackMode): CommandButton {
        val (icon, label) = when (mode) {
            PlaybackMode.ONCE -> R.drawable.ic_mode_once to R.string.player_mode_once
            PlaybackMode.REPEAT -> R.drawable.ic_repeat to R.string.player_mode_repeat
            PlaybackMode.AUTO_NEXT -> R.drawable.ic_auto_next to R.string.player_mode_auto_next
        }
        return CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setCustomIconResId(icon)
            .setDisplayName(getString(label))
            .setSessionCommand(SessionCommand(ACTION_MODE, Bundle.EMPTY))
            .build()
    }

    private fun closeButton() = CommandButton.Builder(CommandButton.ICON_UNDEFINED)
        .setCustomIconResId(R.drawable.ic_close)
        .setDisplayName(getString(R.string.player_close))
        .setSessionCommand(SessionCommand(ACTION_CLOSE, Bundle.EMPTY))
        .build()

    private inner class SessionCallback : MediaSession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult =
            MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                        .add(SessionCommand(ACTION_MODE, Bundle.EMPTY))
                        .add(SessionCommand(ACTION_CLOSE, Bundle.EMPTY))
                        .build(),
                )
                .build()

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                // La UI elige el modo; el botón de la notificación (sin argumentos) pasa al siguiente.
                ACTION_MODE -> applyMode(
                    args.getString(KEY_MODE)?.let(PlaybackMode::valueOf)
                        ?: mode.next(hasQueue = exoPlayer.mediaItemCount > 1, locked = alwaysAutoNext),
                )
                ACTION_CLOSE -> session.player.stop()
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        // Los MediaItem llegan de la UI con la URL de la canción como id; StreamResolver la cambia por la de audio al abrirla.
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> =
            Futures.immediateFuture(mediaItems.map { it.playable() }.toMutableList())
    }

    private fun MediaItem.playable() = buildUpon().setUri(mediaId).build()

    /** Suena la última de una lista (Biblioteca o Favoritos) y detrás no hay nada: ella. Si no, null. */
    private fun listEnd(): MediaItem? {
        val info = QueueInfo.of(exoPlayer.playlistMetadata)
        val atEnd = info.source != null && exoPlayer.mediaItemCount == info.localCount &&
            exoPlayer.currentMediaItemIndex == info.localCount - 1
        return if (atEnd) exoPlayer.currentMediaItem else null
    }

    /**
     * Empieza la última de la lista: su mix se busca ya, para que la música siga sin pausa. Aquí y no en la UI: así no se para
     * con la app cerrada.
     */
    private fun extendList() {
        val last = listEnd()
        if (last?.mediaId == mixFor) return
        mixJob?.cancel()
        mixFor = last?.mediaId
        setMixLoading(last != null)
        if (last == null) return
        mixJob = scope.launch(Dispatchers.Main) {
            val seed = last.toSong()
            val queue = List(exoPlayer.mediaItemCount) { exoPlayer.getMediaItemAt(it).toSong() }
            val songs = try {
                mixes.resume(seed, queue).songs
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            if (listEnd()?.mediaId != last.mediaId) return@launch
            if (songs.isNotEmpty()) {
                exoPlayer.playlistMetadata =
                    QueueInfo.of(exoPlayer.playlistMetadata).copy(seedTitle = seed.title, seedUrl = seed.url).toMetadata()
                exoPlayer.addMediaItems(songs.map { it.toMediaItem().playable() })
                // Terminó antes de que llegara el mix: sigue donde se quedó esperando.
                if (exoPlayer.playbackState == Player.STATE_ENDED && mode == PlaybackMode.AUTO_NEXT) exoPlayer.seekToNextMediaItem()
            }
            setMixLoading(false)
        }
    }

    private fun setMixLoading(loading: Boolean) {
        if (loading == mixLoading) return
        mixLoading = loading
        publishExtras()
    }

    /**
     * El videoclip baja cuando el audio ya suena, para no quitarle red. Aquí y no en la UI: así está listo al abrir el
     * detalle aunque la app estuviera cerrada. Solo canciones Video (las de tipo Música no
     * tienen, por decisión), y nunca el de otra subida.
     */
    private fun prepareClip() {
        val url = exoPlayer.currentMediaItem?.mediaId ?: return
        val details = resolver.details.value[url]
        if (details?.alternative == true) return clearClip()
        if (clipFor == url) return
        clearClip()
        clipFor = url
        clipJob = scope.launch(Dispatchers.Main) {
            kinds.resolve(listOf(url))
            kinds.videoUrls.first { url in it } // sin red puede saberse más tarde
            clips.prepare(url, details?.videoUrl, downloaded = details?.audioUrl?.startsWith("file:") == true)
        }
    }

    private fun clearClip() {
        clipJob?.cancel()
        clipFor = null
        clips.clear()
    }

    /** Las escuchas ("Escuchadas últimamente") se cuentan aquí, no en la UI: así valen también con la app cerrada. */
    private fun scheduleCount() {
        handler.removeCallbacks(countPlay)
        if (exoPlayer.isPlaying && !counter.counted) handler.postDelayed(countPlay, counter.remainingMs(SystemClock.elapsedRealtime()))
    }

    private val countPlay = Runnable {
        val item = exoPlayer.currentMediaItem ?: return@Runnable
        when {
            !counter.tryCount(SystemClock.elapsedRealtime()) -> scheduleCount() // aún falta: vuelve a esperar
            else -> item.toSong().let { song -> scope.launch { listening.record(song) } }
        }
    }

    private fun restartCount() {
        counter.reset(SystemClock.elapsedRealtime(), exoPlayer.isPlaying)
        scheduleCount()
    }

    private inner class PlayerEvents : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.containsAny(
                    Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_PLAYLIST_METADATA_CHANGED,
                )
            ) {
                extendList()
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            // Sin modo, la canción para al terminar y vuelve al principio: Play la repite, no salta a la siguiente.
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                exoPlayer.seekTo(exoPlayer.currentMediaItemIndex, 0)
                ended = true
                restartCount() // volver a ponerla es otra escucha
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) ended = false
            val now = SystemClock.elapsedRealtime()
            if (isPlaying) counter.onPlaying(now) else counter.onPaused(now)
            scheduleCount()
        }

        // También con Repetir: cada vuelta es otra escucha.
        // Cargó (aunque esté en pausa): la recuperación terminó bien.
        override fun onPlaybackStateChanged(playbackState: Int) {
            val current = recovery
            // Reintentar tras un bloqueo: que se vea que lo intenta.
            if (playbackState == Player.STATE_BUFFERING && current?.step == RecoveryStep.FAILED && current.issue == PlaybackIssue.BLOCKED) {
                setRecovery(current.copy(step = RecoveryStep.RETRYING))
            }
            if (playbackState != Player.STATE_READY) return
            setRecovery(null)
            prepareClip()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            ended = false
            val failed = recovery != null
            setRecovery(null)
            // El error dejó el reproductor parado: sin prepararlo, la canción a la que se pasa no sonaría.
            if (failed && mediaItem != null && exoPlayer.playbackState == Player.STATE_IDLE) exoPlayer.prepare()
            restartCount()
            if (mediaItem?.mediaId != clipFor) clearClip()
            if (exoPlayer.playbackState == Player.STATE_READY) prepareClip() // sin pausa entre canciones no hay otro aviso
        }

        /**
         * Un 403 suele ser una URL caducada o rechazada: se resuelve otra vez y se sigue en el mismo punto (una vez por
         * canción, sin aviso). Cualquier otro error, o un 403 que persiste, pasa por [recover].
         */
        override fun onPlayerError(error: PlaybackException) {
            val item = exoPlayer.currentMediaItem ?: return
            val is403 = (error.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode == 403
            if (is403 && retried403 != item.mediaId) {
                retried403 = item.mediaId
                resolver.invalidate(item.mediaId)
                exoPlayer.prepare()
                return
            }
            recover(item, playbackIssueOf(error))
        }
    }

    companion object {
        const val ACTION_MODE = "liro.MODE"
        const val ACTION_CLOSE = "liro.CLOSE"
        const val KEY_MODE = "liro.mode"
        const val KEY_MIX_LOADING = "liro.mixLoading"
        const val KEY_ISSUE = "liro.issue"
        const val KEY_RECOVERY = "liro.recovery"
        /** `SystemClock.elapsedRealtime()` en que termina la cuenta atrás; 0 sin cuenta. */
        const val KEY_RETRY_AT = "liro.retryAt"
    }
}

private data class Recovery(val url: String, val issue: PlaybackIssue, val step: RecoveryStep, val retryAt: Long = 0)

/** Repetir la carga vuelve a pedir la canción a YouTube (3 veces, por defecto): con la conexión bloqueada, no. */
@OptIn(UnstableApi::class)
internal class StreamLoadErrorPolicy : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long =
        if ((loadErrorInfo.exception as? SongUnavailableException)?.issue == PlaybackIssue.BLOCKED) C.TIME_UNSET
        else super.getRetryDelayMsFor(loadErrorInfo)
}

/** El motivo que viene en la cadena de causas; un 403 que persiste es YouTube rechazando la conexión. */
internal fun playbackIssueOf(error: Throwable): PlaybackIssue {
    for (it in generateSequence(error) { e -> e.cause?.takeIf { cause -> cause !== e } }) {
        when {
            it is SongUnavailableException -> return it.issue
            it is HttpDataSource.InvalidResponseCodeException && it.responseCode == 403 -> return PlaybackIssue.BLOCKED
            it is UnknownHostException || it is ConnectException || it is SocketTimeoutException -> return PlaybackIssue.OFFLINE
        }
    }
    return PlaybackIssue.UNKNOWN
}

/**
 * Anterior/Siguiente van siempre a otra canción de la cola; sin una a la que ir, no están disponibles
 * (la notificación y la pantalla de bloqueo los ocultan). Parar = cerrar: también al deslizar la notificación.
 */
@OptIn(UnstableApi::class)
private class QueuePlayer(player: Player) : ForwardingPlayer(player) {
    override fun getAvailableCommands(): Player.Commands = super.getAvailableCommands().buildUpon()
        .removeIf(Player.COMMAND_SEEK_TO_PREVIOUS, !hasPreviousMediaItem())
        .removeIf(Player.COMMAND_SEEK_TO_NEXT, !hasNextMediaItem())
        .build()

    override fun isCommandAvailable(command: Int): Boolean = availableCommands.contains(command)

    override fun seekToPrevious() = seekToPreviousMediaItem()

    override fun seekToNext() = seekToNextMediaItem()

    override fun stop() {
        super.stop()
        clearMediaItems()
    }
}

/** Repetir y Avance automático se excluyen: el botón Modo de la notificación los recorre en este orden. */
enum class PlaybackMode {
    ONCE, REPEAT, AUTO_NEXT;

    /**
     * Sin cola, Avance automático no tendría a dónde ir y se salta.
     * [locked] (Ajustes › Avanzar siempre): no hay "Sin modo", el botón alterna Repetir ↔ Avance automático.
     */
    fun next(hasQueue: Boolean, locked: Boolean = false): PlaybackMode = when (this) {
        ONCE -> REPEAT
        REPEAT -> if (hasQueue || locked) AUTO_NEXT else ONCE
        AUTO_NEXT -> if (locked) REPEAT else ONCE
    }
}
