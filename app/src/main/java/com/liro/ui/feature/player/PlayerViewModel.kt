package com.liro.ui.feature.player

import android.os.SystemClock
import android.view.TextureView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.PlaybackException
import com.liro.data.repository.ClipRepository
import com.liro.data.repository.DownloadRepository
import com.liro.data.repository.FavoritesRepository
import com.liro.data.repository.LyricsRepository
import com.liro.data.repository.MixRepository
import com.liro.data.repository.PlaylistRepository
import com.liro.data.repository.SettingsRepository
import com.liro.model.ClipStatus
import com.liro.model.MiniPlayerLayout
import com.liro.model.Song
import com.liro.model.SongPage
import com.liro.player.ClipPlayer
import com.liro.player.PlaybackMode
import com.liro.player.PlaybackState
import com.liro.player.PlayerConnection
import com.liro.player.QueueSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * La canción que suena, vista desde la app. El reproductor vive en PlaybackService: la música sigue con la app cerrada,
 * hasta [onClose] o la X de la notificación.
 */
@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val connection: PlayerConnection,
    private val settings: SettingsRepository,
    private val mixes: MixRepository,
    private val clips: ClipRepository,
    private val clipPlayer: ClipPlayer,
    private val lyrics: LyricsRepository,
    private val downloads: DownloadRepository,
    private val favorites: FavoritesRepository,
    private val playlists: PlaylistRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    /** Armar el mix o pedir más: uno a la vez, y una canción nueva cancela lo de la anterior. */
    private var mixJob: Job? = null
    private var mixNext: (suspend () -> SongPage)? = null
    /** La semilla del mix de [mixNext]. Si la de la cola es otra (la app se cerró, o lo armó el servicio), se rehace una vez. */
    private var mixFor: String? = null
    private val mixLoading = MutableStateFlow(false)

    private val videoMode = MutableStateFlow(false)
    private val clipNotice = MutableStateFlow<ClipNotice?>(null)
    private val appVisible = MutableStateFlow(false)
    private val detailVisible = MutableStateFlow(false)
    private var lastVideoClick = 0L
    private val lyricsAttempt = MutableStateFlow(0)

    init {
        // Cerca del final del mix se piden más canciones: el mix no se acaba.
        viewModelScope.launch {
            connection.state.map { Triple(it.queueIndex to it.queue.size, it.song?.url, it.mixSeedUrl) to it }
                .distinctUntilChanged { a, b -> a.first == b.first }.map { it.second }
                .collect { if (it.queueIndex >= 0 && it.queueIndex >= it.queue.size - LOAD_AHEAD) loadMoreMix(it) }
        }
        viewModelScope.launch {
            settings.miniPlayerLayout.collect { layout -> _uiState.update { it.copy(miniPlayer = layout) } }
        }
        viewModelScope.launch {
            settings.playerImmersive.collect { immersive -> _uiState.update { it.copy(immersive = immersive) } }
        }
        viewModelScope.launch {
            combine(
                connection.state, connection.levels, connection.details, settings.alwaysAutoNext, mixLoading,
            ) { playback, levels, details, locked, loadingMix ->
                val song = playback.song
                val ready = song?.let { details[it.url] }
                _uiState.update {
                    it.copy(
                        song = song,
                        details = when {
                            playback.hasError || playback.issue != null -> DetailsState.Error
                            ready != null -> DetailsState.Ready(ready)
                            else -> DetailsState.Loading
                        },
                        isPlaying = playback.isPlaying,
                        isLoading = playback.isBuffering,
                        durationMs = playback.durationMs.takeIf { d -> d > 0 }
                            ?: song?.durationSeconds?.takeIf { s -> s > 0 }?.times(1000) ?: -1,
                        levels = levels,
                        repeat = playback.mode == PlaybackMode.REPEAT,
                        // Ajustes › Avanzar siempre: el toggle se ve activo y atenuado, sin interacción.
                        autoNext = playback.mode == PlaybackMode.AUTO_NEXT || locked,
                        hasPrevious = playback.hasPrevious,
                        hasNext = playback.hasNext,
                        canAutoNext = playback.hasQueue && !locked,
                        mix = playback.queue,
                        mixIndex = playback.queueIndex,
                        mixSeedTitle = playback.mixSeedTitle,
                        localCount = playback.localCount,
                        sourceName = playback.sourceName,
                        mixLoading = loadingMix || playback.mixLoading,
                        issue = playback.issue,
                        recoveryStep = playback.recoveryStep,
                        retryAt = playback.retryAt,
                    )
                }
            }.collect {}
        }
        // La cola es la lista de donde se tocó: lo que se ordena, añade o quita se ve también aquí.
        viewModelScope.launch {
            connection.state.map { it.source }.distinctUntilChanged().collectLatest { source ->
                if (source == null) return@collectLatest
                // Vacía (se borró o se movió todo): la cola se queda como está en vez de perderse.
                songsOf(source).collect { if (it.isNotEmpty()) connection.syncList(source, it) }
            }
        }
        observeClip()
        observeLyrics()
        // La posición se consulta solo mientras suena y la app la muestra: en pausa, sin canción o en segundo plano no se
        // mueve, y despertar el hilo principal 5 veces por segundo para nada gasta batería y frames.
        viewModelScope.launch {
            // Cada cambio (pausa, otra canción, volver a la app) la pone al día una vez aunque no se sondee.
            combine(
                _uiState.map { it.isPlaying to it.song?.url }.distinctUntilChanged(),
                _uiState.subscriptionCount.map { it > 0 }.distinctUntilChanged(),
            ) { (playing, _), watched -> playing && watched }
                .collectLatest { active ->
                    do {
                        _uiState.update { it.copy(positionMs = connection.positionMs) }
                        if (active) delay(200)
                    } while (active)
                }
        }
    }

    private fun songsOf(source: QueueSource): Flow<List<Song>> = when (source.kind) {
        QueueSource.Kind.LIBRARY -> downloads.songsIn(source.id)
        QueueSource.Kind.FAVORITES -> favorites.songs.withDownloads()
        QueueSource.Kind.PLAYLIST -> playlists.songs.map { it[source.id].orEmpty() }.withDownloads()
        QueueSource.Kind.SHUFFLE -> emptyFlow()
    }

    /** La versión descargada trae la portada local: se ve sin red. */
    private fun Flow<List<Song>>.withDownloads(): Flow<List<Song>> = combine(downloads.songs) { songs, downloaded ->
        val local = downloaded.associateBy { it.url }
        songs.map { local[it.url] ?: it }
    }

    private fun observeClip() {
        viewModelScope.launch {
            combine(clips.state, clips.online, videoMode, clipNotice, clipPlayer.aspect) { clip, online, video, notice, aspect ->
                _uiState.update {
                    it.copy(
                        clipButton = clipButtonOf(clip, online, notice != null),
                        clipProgress = (clip?.status as? ClipStatus.Loading)?.progress,
                        clipReady = clip?.status is ClipStatus.Ready,
                        clipLetterbox = (clip?.status as? ClipStatus.Ready)?.letterbox ?: 0f,
                        videoMode = video,
                        clipAspect = aspect,
                        clipNotice = notice,
                    )
                }
            }.collect {}
        }
        viewModelScope.launch {
            var song: String? = null
            clips.state.collectLatest { clip ->
                clipNotice.value = null
                // El modo Video pasa de una canción a otra; si el suyo solo baja al pedirlo, empieza en audio.
                if (clip != null && clip.songUrl != song && clip.onDemand) videoMode.value = false
                song = clip?.songUrl
                val failed = clip?.status as? ClipStatus.Failed ?: return@collectLatest
                if (!videoMode.value) return@collectLatest // falló la precarga: nadie había pedido verlo
                clipNotice.value = ClipNotice(failed.error, SystemClock.elapsedRealtime() + CLIP_NOTICE_MS)
                delay(CLIP_NOTICE_MS)
                videoMode.value = false
                clipNotice.value = null
            }
        }
        // Con el detalle a la vista el video corre siempre, aunque lo tape la portada: por eso alternar es inmediato. Con solo
        // el mini-player, únicamente en modo Video.
        viewModelScope.launch {
            combine(clips.state, appVisible, detailVisible, videoMode) { clip, app, detail, video ->
                clip?.takeIf { app && (detail || video) && it.status is ClipStatus.Ready }
            }
                .distinctUntilChanged()
                .collectLatest { clip ->
                    val file = (clip?.status as? ClipStatus.Ready)?.file ?: return@collectLatest
                    // Recién abierta la app aún no se sabe por dónde va la música: empezar en 0 serían dos saltos.
                    connection.state.first { it.song?.url == clip.songUrl }
                    try {
                        clipPlayer.follow(
                            file,
                            isPlaying = { connection.state.value.isPlaying },
                            isBuffering = { connection.state.value.isBuffering },
                            positionMs = { connection.exactPositionMs },
                        )
                    } catch (_: PlaybackException) {
                        clips.discard(clip.songUrl)
                    }
                }
        }
    }

    /**
     * Solo con la letra a la vista: buscarla para cada canción que suena haría que YouTube limitara la conexión. Una vez empezada,
     * cerrar la letra no la para (sincronizarla baja audio, y se perdería); cambiar de canción, sí. La de las descargadas la guarda
     * además LyricsWorker, de una en una.
     */
    private fun observeLyrics() {
        viewModelScope.launch {
            combine(
                _uiState.map { it.song }.distinctUntilChanged { a, b -> a?.url == b?.url },
                lyricsAttempt,
            ) { song, _ -> song }.collectLatest { song ->
                _uiState.update { it.copy(lyrics = LyricsState.Loading) }
                if (song == null) return@collectLatest
                _uiState.first { it.lyricsShown }
                delay(LYRICS_DELAY_MS) // pasando canciones deprisa no se pide la de cada una
                try {
                    lyrics.lyrics(song.withDuration()).collect { found ->
                        _uiState.update { it.copy(lyrics = found?.let(LyricsState::Ready) ?: LyricsState.Missing) }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    _uiState.update { it.copy(lyrics = LyricsState.Error) }
                }
            }
        }
    }

    /** La duración dice qué tiempos valen: si la lista no la traía, se espera a la del reproductor. */
    private suspend fun Song.withDuration(): Song {
        if (durationSeconds > 0) return this
        val ms = withTimeoutOrNull(DURATION_TIMEOUT_MS) { _uiState.first { it.song?.url == url && it.durationMs > 0 }.durationMs }
        return if (ms == null) this else copy(durationSeconds = ms / 1000)
    }

    fun onToggleLyrics() {
        val opening = !_uiState.value.lyricsShown
        if (opening && _uiState.value.lyrics == LyricsState.Error) onRetryLyrics()
        _uiState.update { it.copy(lyricsShown = opening) }
    }

    fun onRetryLyrics() = lyricsAttempt.update { it + 1 }

    /** Elige videoclip o portada; devuelve si el cambio se acepta. La primera vez en una descargada o con datos móviles, o tras un fallo, antes hay que bajarlo. */
    fun onVideoModeSelected(video: Boolean): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (video == videoMode.value || now - lastVideoClick < VIDEO_CLICK_GAP_MS) return false
        val state = _uiState.value
        // Mientras baja se puede volver a audio, pero no pedir el video.
        if (state.clipButton != ClipButtonState.AVAILABLE && (video || state.clipButton != ClipButtonState.LOADING)) return false
        lastVideoClick = now
        videoMode.value = video
        if (video && !state.clipReady) clips.load()
        return true
    }

    /** Fuera de pantalla no se decodifica video. */
    fun onAppVisible(visible: Boolean) {
        appVisible.value = visible
    }

    fun onDetailVisible(visible: Boolean) {
        detailVisible.value = visible
    }

    fun attachClip(view: TextureView) = clipPlayer.attach(view)

    fun detachClip(view: TextureView) = clipPlayer.detach(view)

    /**
     * Toca una canción: suena ya y su mix pasa a ser la cola en cuanto llega. [local] son las canciones de la sección
     * de donde se tocó, que van primero (vacío desde Buscar); con [keepOrder], en su orden. Si ya sonaba, sigue
     * con su mix.
     */
    fun load(song: Song, local: List<Song> = emptyList(), keepOrder: Boolean = false) {
        if (_uiState.value.song?.url == song.url) return
        connection.play(song)
        mixNext = null
        mixFor = song.url
        mixJob?.cancel()
        mixLoading.value = true
        mixJob = viewModelScope.launch {
            try {
                val mix = mixes.mix(song, local, keepOrder)
                connection.syncQueue(mix.songs)
                mixNext = mix.next
            } finally {
                // Cancelado por otra canción: el estado ya es de esa.
                if (currentCoroutineContext().isActive) mixLoading.value = false
            }
        }
    }

    /**
     * Toca una canción de la Biblioteca o de Favoritos: suena su lista ([songs], de [source]; [name] null = la raíz de la
     * Biblioteca) en su orden desde ella, con Avance automático. Cuando empieza la última, el servicio añade su mix.
     */
    fun loadList(song: Song, songs: List<Song>, source: QueueSource, name: String?) {
        val index = songs.indexOfFirst { it.url == song.url }
        if (index < 0) return load(song)
        val playback = connection.state.value
        val playing = playback.song?.url == song.url && playback.source == source && playback.queueIndex < playback.localCount
        if (playing && source.kind != QueueSource.Kind.SHUFFLE) return // barajar otra vez sí cambia la cola
        mixJob?.cancel()
        mixNext = null
        mixFor = null
        mixLoading.value = false
        connection.playList(songs, index, source, name)
        connection.setMode(PlaybackMode.AUTO_NEXT)
    }

    /** El orden nuevo de la lista que suena: también cambia en su pestaña, salvo si está barajada. */
    fun onReorder(urls: List<String>) {
        val playback = connection.state.value
        val source = playback.source ?: return
        val songs = playback.queue.take(playback.localCount).associateBy { it.url }
        connection.syncList(source, urls.mapNotNull { songs[it] })
        viewModelScope.launch {
            when (source.kind) {
                QueueSource.Kind.LIBRARY -> downloads.reorder(urls)
                QueueSource.Kind.FAVORITES -> favorites.reorder(urls)
                QueueSource.Kind.PLAYLIST -> playlists.reorder(source.id, urls)
                QueueSource.Kind.SHUFFLE -> Unit
            }
        }
    }

    /** Toca una canción de la lista del mix. */
    fun onMixSongClick(index: Int) = connection.skipTo(index)

    private fun loadMoreMix(playback: PlaybackState) {
        if (mixJob?.isActive == true) return
        // Sin semilla aún no hay mix: es una lista, y el suyo lo pone el servicio.
        val seedUrl = playback.mixSeedUrl ?: return
        val next = mixNext.takeIf { seedUrl == mixFor }
        if (next == null && seedUrl == mixFor) return
        mixNext = next
        mixFor = seedUrl
        mixJob = viewModelScope.launch {
            try {
                val page = next?.invoke() ?: mixes.resume(
                    playback.queue.firstOrNull { it.url == seedUrl } ?: Song(seedUrl, playback.mixSeedTitle.orEmpty(), "", -1),
                    playback.queue,
                )
                mixNext = page.next
                connection.append(page.songs)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Sin red: se reintenta al cambiar de canción.
            }
        }
    }

    fun onPlayPause() = connection.playPause()

    fun onPrevious() = connection.previous()

    fun onNext() = connection.next()

    // Repetir y Avance automático se excluyen: encender uno apaga el otro.
    fun onToggleRepeat() = connection.setMode(if (_uiState.value.repeat) PlaybackMode.ONCE else PlaybackMode.REPEAT)

    fun onToggleAutoNext() = connection.setMode(if (_uiState.value.autoNext) PlaybackMode.ONCE else PlaybackMode.AUTO_NEXT)

    fun onSeek(positionMs: Long) {
        connection.seekTo(positionMs)
        _uiState.update { it.copy(positionMs = positionMs) }
    }

    fun onRetry() = connection.retry()

    /** El botón de minimizar/maximizar del mini-player. */
    fun onToggleMiniCompact() {
        val layout = _uiState.value.miniPlayer ?: return
        saveMiniPlayer(layout.copy(compact = !layout.compact))
    }

    // Se aplica ya en el estado: la UI no espera a DataStore.
    private fun saveMiniPlayer(layout: MiniPlayerLayout) {
        _uiState.update { it.copy(miniPlayer = layout) }
        viewModelScope.launch { settings.setMiniPlayerLayout(layout) }
    }

    /** El doble toque sobre la imagen y el botón del header. */
    fun onToggleImmersive() {
        val immersive = !_uiState.value.immersive
        _uiState.update { it.copy(immersive = immersive) }
        viewModelScope.launch { settings.setPlayerImmersive(immersive) }
    }

    /** La X del mini-player: la música para y la notificación desaparece. */
    fun onClose() = connection.close()

    // La app se cierra: el mix sigue en el servicio.
    override fun onCleared() {
        connection.release()
        clipPlayer.release()
    }

    private companion object {
        /** Canciones que faltan para el final del mix cuando se piden más. */
        const val LOAD_AHEAD = 3
        /** Lo que dura el fundido: los toques de más se ignoran. */
        const val VIDEO_CLICK_GAP_MS = 300L
        const val LYRICS_DELAY_MS = 300L
        const val DURATION_TIMEOUT_MS = 10_000L
    }
}
