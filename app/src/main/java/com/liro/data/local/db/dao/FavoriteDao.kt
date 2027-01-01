package com.liro.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.liro.data.local.db.entity.FavoriteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteDao {

    @Query("SELECT url FROM favorites")
    fun urls(): Flow<List<String>>

    /** En el orden del usuario. */
    @Query("SELECT * FROM favorites ORDER BY position, url")
    fun songs(): Flow<List<FavoriteEntity>>

    /** La más reciente primero. */
    @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
    fun recent(): Flow<List<FavoriteEntity>>

    @Query("SELECT url, position FROM favorites")
    suspend fun positions(): List<SongPosition>

    @Query("UPDATE favorites SET position = :position WHERE url = :url")
    suspend fun setPosition(url: String, position: Long)

    /** Deja las favoritas en el orden de [urls]. */
    @Transaction
    suspend fun reorder(urls: List<String>) = reorderedPositions(positions(), urls).forEach { setPosition(it.url, it.position) }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE url IN (:urls)")
    suspend fun deleteFavorites(urls: Collection<String>)

    @Query("DELETE FROM playlist_songs WHERE url IN (:urls)")
    suspend fun deleteFromPlaylists(urls: Collection<String>)

    /** Las listas solo tienen favoritas: quitar una la saca también de todas sus listas. */
    @Transaction
    suspend fun delete(urls: Collection<String>) {
        deleteFromPlaylists(urls)
        deleteFavorites(urls)
    }
}
