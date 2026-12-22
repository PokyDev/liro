package com.liro.data.repository

import com.liro.data.remote.youtube.YoutubeDataSource
import com.liro.model.Song
import com.liro.model.SongDetails
import com.liro.model.SongPage
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
open class SongRepository @Inject constructor(private val youtube: YoutubeDataSource) {

    open suspend fun search(query: String): SongPage = youtube.search(query)

    open suspend fun getDetails(songUrl: String): SongDetails = youtube.getDetails(songUrl)

    open suspend fun searchAlternatives(query: String): List<Song> = youtube.searchAlternatives(query)
}
