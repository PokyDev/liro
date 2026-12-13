package com.liro.model

/** Lo más escuchado en el mundo esta semana (YouTube Charts). */
data class Chart(
    val songs: List<Song> = emptyList(),
    val artists: List<ChartArtist> = emptyList(),
) {
    val isEmpty: Boolean get() = songs.isEmpty() && artists.isEmpty()
}

/** [viewCount]: vistas de la semana; -1 si se desconoce. */
data class ChartArtist(val name: String, val imageUrl: String?, val viewCount: Long = -1)
