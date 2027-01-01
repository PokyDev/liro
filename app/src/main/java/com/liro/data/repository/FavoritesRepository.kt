package com.liro.data.repository

import com.liro.data.local.db.dao.FavoriteDao
import com.liro.data.local.db.entity.FavoriteEntity
import com.liro.model.Song
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Canciones favoritas (el corazón de las filas). Se listan en la pestaña Favoritos y cuentan como gusto del usuario
 * en Inicio y en los mixes ([Taste]).
 */
@Singleton
open class FavoritesRepository @Inject constructor(private val dao: FavoriteDao) {

    open val favoriteUrls: Flow<Set<String>> get() = dao.urls().map { it.toSet() }

    /** En el orden del usuario. Con sus URLs de página y portadas remotas: se ven aunque no estén descargadas. */
    open val songs: Flow<List<Song>> get() = dao.songs().map { list -> list.map { it.toSong() } }

    /** La más reciente primero, para los gustos: ordenarlas a mano no cambia lo que se recomienda. */
    open val recent: Flow<List<Song>> get() = dao.recent().map { list -> list.map { it.toSong() } }

    /** Al final de la lista. Guarda [Song.thumbnailUrl] y [Song.artworkUrl], nunca la portada descargada (se borra con la canción). */
    open suspend fun add(song: Song) = dao.insert(
        FavoriteEntity(
            url = song.url,
            title = song.title,
            artist = song.artist,
            durationSeconds = song.durationSeconds,
            thumbnailUrl = song.thumbnailUrl,
            artworkUrl = song.artworkUrl,
            addedAt = System.currentTimeMillis(),
            position = System.currentTimeMillis(),
        ),
    )

    /** Deja las favoritas en el orden de [urls]. */
    open suspend fun reorder(urls: List<String>) = dao.reorder(urls)

    open suspend fun remove(url: String) = remove(setOf(url))

    /** Las quita también de todas sus listas. */
    open suspend fun remove(urls: Set<String>) {
        if (urls.isNotEmpty()) dao.delete(urls)
    }
}

internal fun FavoriteEntity.toSong() = Song(url, title, artist, durationSeconds, thumbnailUrl, artworkUrl = artworkUrl)
