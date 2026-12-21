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

    /** La más reciente primero. */
    @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
    fun songs(): Flow<List<FavoriteEntity>>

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
