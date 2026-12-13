package com.liro.ui.feature.player

import com.liro.model.MiniPlayerLayout
import com.liro.model.Song
import com.liro.model.SongDetails

data class PlayerUiState(
    val song: Song? = null,
    val details: DetailsState = DetailsState.Loading,
    val isPlaying: Boolean = false,
    /** Resolviendo el audio o cargando el buffer: el botón muestra un indicador. */
    val isLoading: Boolean = true,
    val positionMs: Long = 0,
    /** -1 si se desconoce. */
    val durationMs: Long = -1,
    /** Volumen reciente (0–1) para las ondas; el último es el actual. */
    val levels: List<Float> = emptyList(),
    /** Toggles del usuario: se conservan entre canciones. */
    val repeat: Boolean = false,
    val autoNext: Boolean = false,
    /** Hay canción antes/después en la cola; sin lista, no hay a dónde ir. */
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    /** La canción está en una lista: el avance automático tiene a dónde ir. */
    val canAutoNext: Boolean = false,
    /** Modo y posición del mini-player; null hasta leerlos de DataStore (así no aparece en un sitio y salta a otro). */
    val miniPlayer: MiniPlayerLayout? = null,
)

sealed interface DetailsState {
    data object Loading : DetailsState
    data class Ready(val details: SongDetails) : DetailsState
    data object Error : DetailsState
}
