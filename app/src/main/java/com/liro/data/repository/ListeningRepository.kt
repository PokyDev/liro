package com.liro.data.repository

import com.liro.data.local.db.dao.PlayDao
import com.liro.data.local.db.entity.PlayEntity
import com.liro.model.Song
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Escuchas (desde Buscar o Biblioteca): las registra el reproductor y Buscar muestra las últimas. */
@Singleton
open class ListeningRepository @Inject constructor(private val dao: PlayDao) {

    /** Las últimas canciones distintas, la más reciente primero. */
    open val recent: Flow<List<Song>>
        get() = dao.recent(RECENT_SONGS).map { plays ->
            plays.map { Song(it.url, it.title, it.artist, it.durationSeconds, it.thumbnailUrl, artworkUrl = it.artworkUrl) }
        }

    open suspend fun record(song: Song) = dao.insert(
        PlayEntity(
            url = song.url,
            title = song.title,
            artist = song.artist,
            durationSeconds = song.durationSeconds,
            thumbnailUrl = song.thumbnailUrl,
            artworkUrl = song.artworkUrl,
            playedAt = System.currentTimeMillis(),
        ),
    )

    private companion object {
        const val RECENT_SONGS = 5
    }
}
