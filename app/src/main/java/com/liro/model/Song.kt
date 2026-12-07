package com.liro.model

/** Canción tal como la ve la UI. [url] es la página de YouTube (estable), nunca la URL de stream. */
data class Song(
    val url: String,
    val title: String,
    val artist: String,
    /** Segundos; -1 si se desconoce. */
    val durationSeconds: Long,
    /** Miniatura pequeña, para listas. */
    val thumbnailUrl: String? = null,
    /** -1 si se desconoce. */
    val viewCount: Long = -1,
    /** Portada grande, para el detalle. */
    val artworkUrl: String? = null,
)
