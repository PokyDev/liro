package com.liro.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.liro.data.local.db.entity.ChartArtistEntity
import com.liro.data.local.db.entity.ChartSongEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ChartDao {

    @Query("SELECT * FROM chart_songs ORDER BY position")
    fun observeSongs(): Flow<List<ChartSongEntity>>

    @Query("SELECT * FROM chart_artists ORDER BY position")
    fun observeArtists(): Flow<List<ChartArtistEntity>>

    /** El ranking nuevo sustituye entero al guardado. */
    @Transaction
    suspend fun replace(songs: List<ChartSongEntity>, artists: List<ChartArtistEntity>) {
        deleteSongs()
        deleteArtists()
        insertSongs(songs)
        insertArtists(artists)
    }

    @Query("DELETE FROM chart_songs")
    suspend fun deleteSongs()

    @Query("DELETE FROM chart_artists")
    suspend fun deleteArtists()

    @Insert
    suspend fun insertSongs(songs: List<ChartSongEntity>)

    @Insert
    suspend fun insertArtists(artists: List<ChartArtistEntity>)
}
