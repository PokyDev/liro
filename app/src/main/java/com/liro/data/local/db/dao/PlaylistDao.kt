package com.liro.data.local.db.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.liro.data.local.db.entity.FavoriteEntity
import com.liro.data.local.db.entity.PlaylistEntity
import com.liro.data.local.db.entity.PlaylistSongEntity
import kotlinx.coroutines.flow.Flow

/** Una canción de una lista, con los datos de su favorita. */
data class PlaylistEntry(val playlistId: Long, @Embedded val song: FavoriteEntity)

/** Listas de reproducción y su contenido. Solo contienen favoritas: quitar una favorita la saca de todas ([FavoriteDao.delete]). */
@Dao
interface PlaylistDao {

    /** La más reciente primero. */
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun playlists(): Flow<List<PlaylistEntity>>

    /** Todas las canciones de todas las listas, en su orden. */
    @Query(
        """SELECT ps.playlistId, f.* FROM playlist_songs ps JOIN favorites f ON f.url = ps.url
           ORDER BY ps.playlistId, ps.position""",
    )
    fun entries(): Flow<List<PlaylistEntry>>

    /** -1 si ya hay una lista con ese nombre. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(playlist: PlaylistEntity): Long

    @Query("SELECT url FROM playlist_songs WHERE playlistId = :id ORDER BY position")
    suspend fun urls(id: Long): List<String>

    @Query("SELECT url FROM favorites WHERE url IN (:urls)")
    suspend fun favoriteUrls(urls: Collection<String>): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSongs(songs: List<PlaylistSongEntity>)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :id")
    suspend fun clear(id: Long)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :id AND url IN (:urls)")
    suspend fun removeSongs(id: Long, urls: Collection<String>)

    @Query("DELETE FROM playlists WHERE id IN (:ids)")
    suspend fun deletePlaylists(ids: Collection<Long>)

    @Query("DELETE FROM playlist_songs WHERE playlistId IN (:ids)")
    suspend fun deleteSongsOf(ids: Collection<Long>)

    /** Añade al final las favoritas que no estaban, en el orden dado. Devuelve cuántas entraron. */
    @Transaction
    suspend fun add(id: Long, urls: List<String>): Int {
        val present = urls(id)
        val favorites = favoriteUrls(urls).toSet()
        val fresh = urls.distinct().filter { it in favorites && it !in present }
        insertSongs(fresh.mapIndexed { i, url -> PlaylistSongEntity(id, url, present.size + i) })
        return fresh.size
    }

    /** Deja la lista en el orden de [urls] (las que no estén en ella se ignoran; las que falten van al final). */
    @Transaction
    suspend fun reorder(id: Long, urls: List<String>) {
        val present = urls(id)
        val order = urls.filter { it in present } + present.filter { it !in urls }
        clear(id)
        insertSongs(order.mapIndexed { i, url -> PlaylistSongEntity(id, url, i) })
    }

    /** Quita canciones y vuelve a numerar el resto, sin huecos. */
    @Transaction
    suspend fun remove(id: Long, urls: Collection<String>) {
        removeSongs(id, urls)
        reorder(id, urls(id))
    }

    @Transaction
    suspend fun delete(ids: Collection<Long>) {
        deleteSongsOf(ids)
        deletePlaylists(ids)
    }
}
