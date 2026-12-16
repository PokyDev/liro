package com.liro.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.liro.data.local.db.entity.PlayEntity
import kotlinx.coroutines.flow.Flow

/** Una canción del historial con cuántas veces se escuchó. */
data class PlayCount(
    val url: String,
    val title: String,
    val artist: String,
    val durationSeconds: Long,
    val thumbnailUrl: String?,
    val artworkUrl: String?,
    val plays: Int,
)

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

    /** Las canciones más escuchadas, la que más primero (a igualdad, la escuchada más recientemente). */
    @Query(
        """SELECT url, title, artist, durationSeconds, thumbnailUrl, artworkUrl, COUNT(*) AS plays
           FROM plays GROUP BY url ORDER BY plays DESC, MAX(playedAt) DESC LIMIT :limit""",
    )
    fun frequent(limit: Int): Flow<List<PlayCount>>
}
