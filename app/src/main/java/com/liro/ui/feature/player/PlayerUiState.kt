package com.liro.ui.feature.player

import com.liro.model.Clip
import com.liro.model.ClipError
import com.liro.model.ClipStatus
import com.liro.model.Lyrics
import com.liro.model.MiniPlayerLayout
import com.liro.model.PlaybackIssue
import com.liro.model.RecoveryStep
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
    /** La cola y dónde va (-1 sin canción): el mix de la canción que se tocó o, desde la Biblioteca o Favoritos, la lista y su mix. */
    val mix: List<Song> = emptyList(),
    val mixIndex: Int = -1,
    /** Las primeras de [mix] que son una lista de la Biblioteca o de Favoritos: el usuario las ordena. 0 si se tocó en otro sitio. */
    val localCount: Int = 0,
    /** El nombre de esa lista; null = la raíz de la Biblioteca. */
    val sourceName: String? = null,
    /** La canción de la que salió el mix ("Mix de …"). */
    val mixSeedTitle: String? = null,
    /** Armando el mix (de la canción tocada o de la última descargada): la lista muestra filas esqueleto. */
    val mixLoading: Boolean = false,
    /** Por qué no suena y qué hace el reproductor (cuenta atrás hasta [retryAt], reintento, otra versión). */
    val issue: PlaybackIssue? = null,
    val recoveryStep: RecoveryStep? = null,
    val retryAt: Long = 0,
    /** Modo y posición del mini-player; null hasta leerlos de DataStore (así no aparece en un sitio y salta a otro). */
    val miniPlayer: MiniPlayerLayout? = null,
    /** La portada y el videoclip llenan la pantalla; si no, se ven enteros. Se guarda entre canciones y arranques. */
    val immersive: Boolean = true,
    val clipButton: ClipButtonState = ClipButtonState.HIDDEN,
    /** Descargando el clip: 0–1, o null si no se sabe. */
    val clipProgress: Float? = null,
    /** El clip está en la caché: hay algo que pintar (aunque lo tape la portada). */
    val clipReady: Boolean = false,
    /** El usuario quiere ver el videoclip en vez de la portada; se conserva entre canciones. */
    val videoMode: Boolean = false,
    /** Ancho / alto de la imagen, desde su primer fotograma. */
    val clipAspect: Float? = null,
    /** Franjas negras que ya trae el video: parte del alto que ocupa cada una. */
    val clipLetterbox: Float = 0f,
    val clipNotice: ClipNotice? = null,
    /** La letra en vez de los controles; se conserva entre canciones. */
    val lyricsShown: Boolean = false,
    /** La de [song]; solo se busca con [lyricsShown]. */
    val lyrics: LyricsState = LyricsState.Loading,
) {
    /** El videoclip sustituye a la portada. */
    val clipShown: Boolean get() = clipWanted && clipAspect != null

    /** Hay que tener dónde pintarlo, aunque aún no haya llegado el primer fotograma. */
    val clipWanted: Boolean get() = videoMode && clipReady
}

/** Pidió ver el videoclip y falló: se enseña hasta [until] (`SystemClock.elapsedRealtime()`) y vuelve la portada. */
data class ClipNotice(val error: ClipError, val until: Long)

const val CLIP_NOTICE_MS = 5_000L

enum class ClipButtonState { HIDDEN, LOADING, AVAILABLE, BLOCKED }

/** Lo que ya está en la caché no necesita red; lo que falta por bajar, sí. */
internal fun clipButtonOf(clip: Clip?, online: Boolean, noticeShown: Boolean): ClipButtonState = when {
    clip == null -> ClipButtonState.HIDDEN
    noticeShown -> ClipButtonState.BLOCKED
    clip.status is ClipStatus.Loading -> ClipButtonState.LOADING
    clip.status is ClipStatus.Ready || online -> ClipButtonState.AVAILABLE
    else -> ClipButtonState.BLOCKED
}

sealed interface LyricsState {
    data object Loading : LyricsState
    data class Ready(val lyrics: Lyrics) : LyricsState
    data object Missing : LyricsState
    /** Sin red, o las fuentes no respondieron. */
    data object Error : LyricsState
}

sealed interface DetailsState {
    data object Loading : DetailsState
    data class Ready(val details: SongDetails) : DetailsState
    data object Error : DetailsState
}
