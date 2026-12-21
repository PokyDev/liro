package com.liro.data.repository

import com.liro.data.local.db.dao.PlayDao
import com.liro.data.local.db.entity.PlayEntity
import com.liro.model.Artist
import com.liro.model.ListeningFavorites
import com.liro.model.Song
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Escuchas (desde Buscar o Biblioteca): las registra el reproductor y Buscar muestra las últimas y las que más. */
@Singleton
open class ListeningRepository @Inject constructor(private val dao: PlayDao) {

    /** Las últimas canciones distintas, la más reciente primero. */
    open val recent: Flow<List<Song>>
        get() = dao.recent(RECENT_SONGS).map { plays ->
            plays.map { Song(it.url, it.title, it.artist, it.durationSeconds, it.thumbnailUrl, artworkUrl = it.artworkUrl) }
        }

    /** Las [limit] canciones más escuchadas con sus escuchas, la que más primero. Cambia con cada escucha. */
    open fun frequent(limit: Int): Flow<List<Pair<Song, Int>>> = dao.frequent(limit).map { rows ->
        rows.map { Song(it.url, it.title, it.artist, it.durationSeconds, it.thumbnailUrl, artworkUrl = it.artworkUrl) to it.plays }
    }

    /** Lo más escuchado por el usuario y sus artistas favoritos. */
    open val favorites: Flow<ListeningFavorites>
        get() = frequent(HISTORY).map { frequent ->
            ListeningFavorites(
                // Con una sola escucha sería una copia de las recientes.
                songs = frequent.filter { it.second >= 2 }.take(TOP_SONGS),
                artists = favoriteArtists(frequent, TOP_ARTISTS),
            )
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
        const val HISTORY = 200
        const val TOP_SONGS = 5
        const val TOP_ARTISTS = 4
    }
}

/**
 * Los artistas con más escuchas en [frequent] (ordenado de más a menos escuchada), sin distinguir mayúsculas; cada
 * favorita de [hearted] suma como unas escuchas ([withHearted]).
 * Nombre e imagen salen de su canción más escuchada; a igualdad, va antes el que aparece antes.
 */
internal fun favoriteArtists(frequent: List<Pair<Song, Int>>, limit: Int, hearted: List<Song> = emptyList()): List<Artist> =
    withHearted(frequent, hearted)
    .groupBy { it.first.artist.lowercase() }
    .values
    .map { songs ->
        val top = songs.first().first
        Artist(top.artist, top.artworkUrl ?: top.thumbnailUrl, songs.sumOf { it.second })
    }
    .sortedByDescending { it.plays } // estable: conserva el orden de aparición en los empates
    .take(limit)
