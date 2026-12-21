package com.liro.data.repository

import com.liro.data.local.db.dao.PlaylistDao
import com.liro.data.local.db.entity.PlaylistEntity
import com.liro.model.Playlist
import com.liro.model.Song
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Listas de reproducción de favoritas. A diferencia de las carpetas de la Biblioteca, tienen orden y una canción puede
 * estar en varias. Solo contienen favoritas: quitar el corazón la saca de todas ([FavoritesRepository.remove]).
 */
@Singleton
open class PlaylistRepository @Inject constructor(private val dao: PlaylistDao) {

    /** Las canciones de cada lista, en su orden. Una lista vacía no tiene entrada. */
    open val songs: Flow<Map<Long, List<Song>>>
        get() = dao.entries().map { entries -> entries.groupBy({ it.playlistId }, { it.song.toSong() }) }

    /** La más reciente primero, con su recuento, duración y portadas. */
    open val playlists: Flow<List<Playlist>>
        get() = dao.playlists().combine(songs) { playlists, songs ->
            playlists.map { playlistOf(it, songs[it.id].orEmpty()) }
        }

    /** false si el nombre queda vacío al limpiarlo o ya hay una lista con ese nombre (sin distinguir mayúsculas). */
    open suspend fun create(name: String): Boolean {
        val clean = FolderRepository.cleanFolderName(name).trim()
        if (clean.isEmpty()) return false
        return dao.insert(PlaylistEntity(name = clean, createdAt = System.currentTimeMillis())) != -1L
    }

    /** Añade al final las que no estaban (y sean favoritas). Devuelve cuántas entraron. */
    open suspend fun add(urls: List<String>, playlistId: Long): Int = dao.add(playlistId, urls)

    open suspend fun removeFrom(playlistId: Long, urls: Set<String>) = dao.remove(playlistId, urls)

    open suspend fun reorder(playlistId: Long, urls: List<String>) = dao.reorder(playlistId, urls)

    /** Las canciones siguen siendo favoritas. */
    open suspend fun delete(ids: Set<Long>) = dao.delete(ids)

    companion object {
        const val COVERS = 4
    }
}

internal fun playlistOf(entity: PlaylistEntity, songs: List<Song>) = Playlist(
    id = entity.id,
    name = entity.name,
    songCount = songs.size,
    durationSeconds = songs.sumOf { it.durationSeconds.coerceAtLeast(0) },
    covers = songs.mapNotNull { it.artworkUrl ?: it.thumbnailUrl }.distinct().take(PlaylistRepository.COVERS),
)
