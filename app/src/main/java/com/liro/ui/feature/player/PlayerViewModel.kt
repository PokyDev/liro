package com.liro.ui.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liro.data.repository.SettingsRepository
import com.liro.model.MiniPlayerDock
import com.liro.model.MiniPlayerLayout
import com.liro.model.Song
import com.liro.player.PlaybackMode
import com.liro.player.PlayerConnection
import dagger.hilt.android.lifecycle.HiltViewModel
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
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settings.miniPlayerLayout.collect { layout -> _uiState.update { it.copy(miniPlayer = layout) } }
        }
        viewModelScope.launch {
            combine(connection.state, connection.levels, connection.details, settings.alwaysAutoNext) { playback, levels, details, locked ->
                val song = playback.song
                val ready = song?.let { details[it.url] }
                _uiState.update {
                    it.copy(
                        song = song,
                        details = when {
                            playback.hasError -> DetailsState.Error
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
                    )
                }
            }.collect {}
        }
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

    /** Toca una canción de [queue]: suena y [queue] pasa a ser la cola. Si ya sonaba, solo se actualiza la cola. */
    fun load(song: Song, queue: List<Song>) {
        if (_uiState.value.song?.url == song.url) syncQueue(queue) else connection.play(song, queue)
    }

    /** La lista de la pantalla cambió: la cola la sigue (si la canción ya no está, queda sola). */
    fun syncQueue(queue: List<Song>) = connection.syncQueue(queue)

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

    /** El mini-player se deslizó al otro anclaje. */
    fun onMiniPlayerMoved(dock: MiniPlayerDock) {
        val layout = _uiState.value.miniPlayer ?: return
        saveMiniPlayer(layout.copy(dock = dock))
    }

    // Se aplica ya en el estado: la UI no espera a DataStore.
    private fun saveMiniPlayer(layout: MiniPlayerLayout) {
        _uiState.update { it.copy(miniPlayer = layout) }
        viewModelScope.launch { settings.setMiniPlayerLayout(layout) }
    }

    /** La X del mini-player: la música para y la notificación desaparece. */
    fun onClose() = connection.close()

    // La app se cierra: la lista de búsqueda se va con ella, así que la canción queda sola en la notificación.
    override fun onCleared() {
        connection.syncQueue(emptyList())
        connection.release()
    }
}
