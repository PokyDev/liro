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
    /**
     * Portada descargada (`file:`), solo si la canción está en la Biblioteca. Solo sirve para mostrarla: se borra con la
     * canción, así que nunca se guarda (escuchas, favoritos…). Lo que se guarda son [thumbnailUrl] y [artworkUrl].
     */
    val localArtwork: String? = null,
) {
    /** Lo que se pinta en listas: la portada descargada si la hay (funciona sin internet). */
    val shownThumbnail: String? get() = localArtwork ?: thumbnailUrl

    /** Lo que se pinta en el detalle y la notificación. */
    val shownArtwork: String? get() = localArtwork ?: artworkUrl ?: thumbnailUrl
}
