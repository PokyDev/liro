package com.liro.data.repository

import com.liro.data.local.db.dao.FavoriteDao
import com.liro.data.local.db.entity.FavoriteEntity
import com.liro.model.Song
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Canciones favoritas (el corazón de las filas). Por ahora solo se marcan; la vista de favoritas llegará después. */
@Singleton
open class FavoritesRepository @Inject constructor(private val dao: FavoriteDao) {

    open val favoriteUrls: Flow<Set<String>> get() = dao.urls().map { it.toSet() }

    /** Guarda [Song.thumbnailUrl] y [Song.artworkUrl], nunca la portada descargada (se borra con la canción). */
    open suspend fun add(song: Song) = dao.insert(
        FavoriteEntity(
            url = song.url,
            title = song.title,
            artist = song.artist,
            durationSeconds = song.durationSeconds,
            thumbnailUrl = song.thumbnailUrl,
            artworkUrl = song.artworkUrl,
            addedAt = System.currentTimeMillis(),
        ),
    )

    open suspend fun remove(url: String) = dao.delete(url)
}
