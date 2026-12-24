package com.liro.ui.feature.player

import android.os.SystemClock
import android.view.TextureView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.PlaybackException
import com.liro.data.repository.ClipRepository
import com.liro.data.repository.MixRepository
import com.liro.data.repository.SettingsRepository
import com.liro.model.ClipStatus
import com.liro.model.MiniPlayerLayout
import com.liro.model.Song
import com.liro.model.SongPage
import com.liro.player.ClipPlayer
import com.liro.player.PlaybackMode
import com.liro.player.PlaybackState
import com.liro.player.PlayerConnection
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    /** Armar el mix o pedir más: uno a la vez, y una canción nueva cancela lo de la anterior. */
    private var mixJob: Job? = null
    private var mixNext: (suspend () -> SongPage)? = null
    /** La semilla del mix que este ViewModel ya armó: si la app se cerró, el de la cola se rehace una vez. */
    private var mixFor: String? = null

    private val videoMode = MutableStateFlow(false)
    private val clipNotice = MutableStateFlow<ClipNotice?>(null)
    private val appVisible = MutableStateFlow(false)
    private val detailVisible = MutableStateFlow(false)
    private var lastVideoClick = 0L

    init {
        // Cerca del final del mix se piden más canciones: el mix no se acaba.
        viewModelScope.launch {
            connection.state.distinctUntilChanged { a, b -> a.queueIndex == b.queueIndex && a.queue.size == b.queue.size }
                .collect { if (it.queueIndex >= 0 && it.queueIndex >= it.queue.size - LOAD_AHEAD) loadMoreMix(it) }
        }
        viewModelScope.launch {
            settings.miniPlayerLayout.collect { layout -> _uiState.update { it.copy(miniPlayer = layout) } }
        }
        viewModelScope.launch {
            settings.playerImmersive.collect { immersive -> _uiState.update { it.copy(immersive = immersive) } }
        }
        viewModelScope.launch {
            combine(connection.state, connection.levels, connection.details, settings.alwaysAutoNext) { playback, levels, details, locked ->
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
                        issue = playback.issue,
                        recoveryStep = playback.recoveryStep,
                        retryAt = playback.retryAt,
                    )
                }
            }.collect {}
        }
        observeClip()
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
                    try {
                        clipPlayer.follow(file, isPlaying = { connection.state.value.isPlaying }, positionMs = { connection.positionMs })
                    } catch (_: PlaybackException) {
                        clips.discard(clip.songUrl)
                    }
                }
        }
    }

    /** Elige videoclip o portada. La primera vez en una descargada o con datos móviles, o tras un fallo, antes hay que bajarlo. */
    fun onVideoModeSelected(video: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (video == videoMode.value || now - lastVideoClick < VIDEO_CLICK_GAP_MS) return
        val state = _uiState.value
        // Mientras baja se puede volver a audio, pero no pedir el video.
        if (state.clipButton != ClipButtonState.AVAILABLE && (video || state.clipButton != ClipButtonState.LOADING)) return
        lastVideoClick = now
        videoMode.value = video
        if (video && !state.clipReady) clips.load()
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
     * Toca una canción: suena ya y su mix pasa a ser la cola en cuanto llega. [local] son las canciones de la carpeta
     * de donde se tocó, que van primero (vacío desde Buscar); con [keepOrder] (Inicio), en su orden. Si ya sonaba, sigue
     * con su mix.
     */
    fun load(song: Song, local: List<Song> = emptyList(), keepOrder: Boolean = false) {
        if (_uiState.value.song?.url == song.url) return
        connection.play(song)
        mixNext = null
        mixFor = song.url
        mixJob?.cancel()
        _uiState.update { it.copy(mixLoading = true) }
        mixJob = viewModelScope.launch {
            try {
                val mix = mixes.mix(song, local, keepOrder)
                connection.syncQueue(mix.songs)
                mixNext = mix.next
            } finally {
                // Cancelado por otra canción: el estado ya es de esa.
                if (currentCoroutineContext().isActive) _uiState.update { it.copy(mixLoading = false) }
            }
        }
    }

    /** Toca una canción de la lista del mix. */
    fun onMixSongClick(index: Int) = connection.skipTo(index)

    private fun loadMoreMix(playback: PlaybackState) {
        if (mixJob?.isActive == true) return
        val next = mixNext
        val seedUrl = playback.mixSeedUrl
        // Sin página siguiente porque la app se cerró: se rehace el mix desde la semilla (una vez).
        if (next == null && (seedUrl == null || seedUrl == mixFor)) return
        mixFor = seedUrl ?: mixFor
        mixJob = viewModelScope.launch {
            try {
                val page = next?.invoke() ?: mixes.resume(
                    playback.queue.firstOrNull { it.url == seedUrl } ?: Song(seedUrl!!, playback.mixSeedTitle.orEmpty(), "", -1),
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
    }
}
