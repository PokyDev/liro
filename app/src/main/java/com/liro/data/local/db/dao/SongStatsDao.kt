package com.liro.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.liro.data.local.db.entity.SongStatsEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SongStatsDao {

    @Query("SELECT * FROM song_stats")
    fun all(): Flow<List<SongStatsEntity>>

    /** Las de [urls] pedidas después de [since]: aún valen. */
    @Query("SELECT url FROM song_stats WHERE url IN (:urls) AND fetchedAt > :since")
    suspend fun fresh(urls: Collection<String>, since: Long): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(stats: List<SongStatsEntity>)
}
