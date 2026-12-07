package com.liro.ui.feature.library

import com.liro.model.DownloadState
import com.liro.model.Song
import com.liro.model.StorageInfo

data class LibraryUiState(
    /** Lo descargado, lo más reciente primero. null mientras Room responde. */
    val songs: List<Song>? = null,
    /** Estado de descarga por URL de canción; sin entrada = no descargada. */
    val downloads: Map<String, DownloadState> = emptyMap(),
    /** Canción cuyo botón espera el segundo toque. Solo una a la vez. */
    val armedUrl: String? = null,
    /** Canción descargada cuyo botón de borrar espera el segundo toque. Excluye a [armedUrl]. */
    val armedDeleteUrl: String? = null,
    /** La carpeta de canciones y el espacio del dispositivo. null mientras se calcula. */
    val storage: StorageInfo? = null,
)
