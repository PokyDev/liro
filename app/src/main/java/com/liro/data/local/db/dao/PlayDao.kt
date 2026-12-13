package com.liro.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.liro.data.local.db.entity.PlayEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PlayDao {

    @Insert
    suspend fun insert(play: PlayEntity)

    /** Una fila por canción, la más reciente primero; con `MAX(playedAt)` SQLite toma el resto de su última escucha. */
    @Query(
        """SELECT id, url, title, artist, durationSeconds, thumbnailUrl, artworkUrl, MAX(playedAt) AS playedAt
           FROM plays GROUP BY url ORDER BY playedAt DESC LIMIT :limit""",
    )
    fun recent(limit: Int): Flow<List<PlayEntity>>
}
