package com.liro.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.liro.data.local.db.entity.SongKindEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SongKindDao {

    @Query("SELECT url FROM song_kinds WHERE isVideo = 1")
    fun videoUrls(): Flow<List<String>>

    /** Las de [urls] cuyo tipo ya se sabe. */
    @Query("SELECT url FROM song_kinds WHERE url IN (:urls)")
    suspend fun known(urls: Collection<String>): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(kinds: List<SongKindEntity>)
}
