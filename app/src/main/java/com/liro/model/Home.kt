package com.liro.model

/** Las secciones de Inicio, en su orden por defecto. Al cargar se reordenan por cuánto se escucha desde cada una. */
enum class HomeSection { FOR_YOU, COMMUNITY, MIXES }

/** Una playlist de la comunidad de YouTube Music: [songs] en su orden (vacía hasta pedirlas). */
data class CommunityPlaylist(
    val url: String,
    val title: String,
    val author: String,
    /** Negativo si YouTube no lo dice. */
    val songCount: Long,
    val songs: List<Song> = emptyList(),
) {
    /** Las portadas del mosaico: las de las primeras canciones. */
    val covers: List<String> get() = songs.take(4).mapNotNull { it.artworkUrl ?: it.thumbnailUrl }
}

/** Tu mix: tus últimas escuchas mezcladas con recomendadas. [plays] son las escuchas de las tuyas, por URL. */
data class ListenedMix(val songs: List<Song> = emptyList(), val plays: Map<String, Int> = emptyMap())
