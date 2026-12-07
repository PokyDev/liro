package com.liro.model

/** Estado de descarga de una canción. Sin entrada = no descargada. */
sealed interface DownloadState {
    data object Queued : DownloadState
    /** [progress] de 0 a 1; null si el servidor no dice el tamaño. */
    data class Downloading(val progress: Float?) : DownloadState
    data object Done : DownloadState
    data object Failed : DownloadState
}
