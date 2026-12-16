package com.liro.model

/** Lo que más escucha el usuario, según su historial: canciones con sus escuchas y artistas. */
data class ListeningFavorites(
    val songs: List<Pair<Song, Int>> = emptyList(),
    val artists: List<Artist> = emptyList(),
) {
    val isEmpty: Boolean get() = songs.isEmpty() && artists.isEmpty()
}

/** [imageUrl]: la portada de su canción más escuchada. [plays]: escuchas de todas sus canciones. */
data class Artist(val name: String, val imageUrl: String?, val plays: Int)
