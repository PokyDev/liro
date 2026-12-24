package com.liro.model

import java.io.File

/** El videoclip de la canción que suena y cómo va su descarga a la caché. */
data class Clip(val songUrl: String, val status: ClipStatus, /** Canción descargada o datos móviles: el clip solo baja si se pide. */ val onDemand: Boolean = false)

sealed interface ClipStatus {
    /** Sin bajar: espera a que se pida. */
    data object Idle : ClipStatus
    /** [progress] 0–1, o null si aún no se sabe. */
    data class Loading(val progress: Float? = null) : ClipStatus
    /** [letterbox]: parte del alto que ocupa cada franja negra que ya trae el video, para no pintarla. */
    data class Ready(val file: File, val letterbox: Float = 0f) : ClipStatus
    /** Sin `data`: dos fallos iguales seguidos son dos avisos, y un StateFlow no emite valores iguales. */
    class Failed(val error: ClipError) : ClipStatus
}

sealed interface ClipError {
    data class Http(val code: Int) : ClipError
    data object Offline : ClipError
    data object NoVideo : ClipError
    data object Unknown : ClipError
}
