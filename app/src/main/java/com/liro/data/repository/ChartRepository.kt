package com.liro.data.repository

import com.liro.data.local.db.dao.ChartDao
import com.liro.data.local.db.entity.ChartArtistEntity
import com.liro.data.local.db.entity.ChartSongEntity
import com.liro.data.remote.youtube.YoutubeDataSource
import com.liro.model.Chart
import com.liro.model.ChartArtist
import com.liro.model.Song
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

/** Ranking mundial de la semana. Room guarda el último descargado: sin red se ve ese. */
@Singleton
open class ChartRepository @Inject constructor(
    private val dao: ChartDao,
    private val youtube: YoutubeDataSource,
) {

    open val chart: Flow<Chart>
        get() = combine(dao.observeSongs(), dao.observeArtists()) { songs, artists ->
            Chart(
                songs = songs.map {
                    Song(it.url, it.title, it.artist, -1, it.thumbnailUrl, it.viewCount, it.artworkUrl)
                },
                artists = artists.map { ChartArtist(it.name, it.imageUrl, it.viewCount) },
            )
        }

    /** Pide el ranking actual y sustituye al guardado. Si falla (sin red, YouTube cambió algo), lanza y el guardado sigue. */
    open suspend fun refresh() {
        val chart = youtube.getChart()
        dao.replace(
            songs = chart.songs.mapIndexed { i, s ->
                ChartSongEntity(i, s.url, s.title, s.artist, s.thumbnailUrl, s.artworkUrl, s.viewCount)
            },
            artists = chart.artists.mapIndexed { i, a -> ChartArtistEntity(i, a.name, a.imageUrl, a.viewCount) },
        )
    }
}
