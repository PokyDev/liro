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

/**
 * YouTube Music sirve la portada cuadrada a 60–120 px (`…=w120-h120-l90-rj`); el mismo archivo existe a otro tamaño
 * cambiando esos parámetros. Otras URLs pasan tal cual.
 */
internal fun resizeArtwork(url: String, px: Int): String = url.replace(Regex("=w\\d+-h\\d+"), "=w$px-h$px")

/**
 * La versión de [url] para verla a [px]: las cuadradas, a ese tamaño (en escalones, para que la caché sirva en varios sitios); la
 * miniatura de un video, a 1280×720, lo máximo que publica YouTube (y no en todos: puede dar 404). Lo pequeño pasa tal cual.
 */
internal fun hdArtwork(url: String, px: Int): String {
    if (px <= THUMBNAIL_PX) return url
    val id = VIDEO_THUMBNAIL.find(url)?.groupValues?.get(1)
    return if (id != null) "https://i.ytimg.com/vi/$id/maxresdefault.jpg" else resizeArtwork(url, ARTWORK_STEPS.firstOrNull { it >= px } ?: ARTWORK_STEPS.last())
}

/** Miniatura de las filas: 56 dp en pantallas de hasta 4x. */
internal const val THUMBNAIL_PX = 226
/** Lo que se guarda al descargar: llena la pantalla de casi cualquier teléfono. */
internal const val FULL_SCREEN_PX = 1600
private val ARTWORK_STEPS = listOf(544, 1080, FULL_SCREEN_PX, 2400)
private val VIDEO_THUMBNAIL = Regex("""i\.ytimg\.com/vi(?:_webp)?/([^/]+)/""")
