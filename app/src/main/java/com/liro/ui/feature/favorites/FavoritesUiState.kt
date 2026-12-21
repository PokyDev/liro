package com.liro.ui.feature.favorites

import com.liro.model.Playlist
import com.liro.model.Song
import com.liro.ui.components.MoveTarget

/**
 * La pestaña Favoritos y el corazón de toda la app.
 * [urls]: las favoritas. [removing]: la que espera confirmar "¿Eliminar de favoritos?" desde su corazón; null si no hay hoja.
 */
data class FavoritesUiState(
    val urls: Set<String> = emptySet(),
    val removing: Song? = null,
    /** Las favoritas, la más reciente primero. null mientras Room responde. */
    val songs: List<Song>? = null,
    /** Las listas, la más reciente primero. */
    val playlists: List<Playlist> = emptyList(),
    /** Las canciones de cada lista, en su orden. Una lista vacía no tiene entrada. */
    val playlistSongs: Map<Long, List<Song>> = emptyMap(),
    /** Lista abierta; null = todas las favoritas. Se lee con [currentPlaylist]. */
    val openedPlaylistId: Long? = null,
    /** Canciones marcadas. Excluye a [selectedPlaylistIds]: no se hace lo mismo con ellas. */
    val selectedUrls: Set<String> = emptySet(),
    val selectedPlaylistIds: Set<Long> = emptySet(),
    /** La acción del ⋮ (quitar de favoritas, quitar de la lista o eliminar listas) espera el segundo toque. */
    val removeArmed: Boolean = false,
    /** Nombre que se escribe en la hoja de nueva lista, ya limpio. */
    val playlistName: String = "",
    val createArmed: Boolean = false,
    val refreshing: Boolean = false,
    /** La cabecera, expandida o minimizada (se recuerda en DataStore). */
    val heroExpanded: Boolean = true,
    val notice: FavoritesNotice? = null,
) {
    val isSelecting: Boolean get() = selectedUrls.isNotEmpty() || selectedPlaylistIds.isNotEmpty()

    /** La lista abierta, o null (todas las favoritas) si ya no existe. */
    val currentPlaylist: Playlist? get() = openedPlaylistId?.let { id -> playlists.firstOrNull { it.id == id } }

    /** Las canciones a la vista: las de la lista abierta o todas las favoritas. null mientras Room responde. */
    val visibleSongs: List<Song>?
        get() = currentPlaylist?.let { playlistSongs[it.id].orEmpty() } ?: songs

    /** Las listas solo se ven fuera de una lista: no se anidan. */
    val visiblePlaylists: List<Playlist> get() = if (currentPlaylist == null) playlists else emptyList()

    /** A qué listas se pueden añadir las canciones marcadas: todas menos la abierta. */
    val addTargets: List<MoveTarget>
        get() = if (selectedUrls.isEmpty()) emptyList()
        else playlists.filter { it.id != currentPlaylist?.id }.sortedBy { it.name.lowercase() }.map { MoveTarget(it.id, it.name, 0) }

    val playlistNameTaken: Boolean
        get() = playlistName.trim().let { name -> playlists.any { it.name.equals(name, ignoreCase = true) } }

    val canCreatePlaylist: Boolean get() = playlistName.isNotBlank() && !playlistNameTaken
}

sealed interface FavoritesNotice {
    data class Removed(val count: Int) : FavoritesNotice
    data class PlaylistCreated(val name: String) : FavoritesNotice
    /** [count] 0 = ya estaban todas. */
    data class Added(val count: Int, val playlistName: String) : FavoritesNotice
    data class RemovedFromPlaylist(val count: Int, val playlistName: String) : FavoritesNotice
    data class PlaylistsDeleted(val count: Int) : FavoritesNotice
}

/** Clave de fila de una lista. La de una canción es su URL (https://…): nunca chocan. */
fun playlistKey(playlist: Playlist) = "playlist:${playlist.id}"
