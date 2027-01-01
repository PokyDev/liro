package com.liro.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.liro.data.local.db.entity.LyricsEntity
import com.liro.data.local.db.entity.SongEntity

@Dao
interface LyricsDao {

    @Query("SELECT * FROM lyrics WHERE url = :url")
    suspend fun get(url: String): LyricsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(lyrics: LyricsEntity)

    /** Las descargadas sin letra, con una sin tiempos buscada antes de [expiredBefore] o, si [canSync], con una por sincronizar. */
    @Query(
        "SELECT songs.* FROM songs LEFT JOIN lyrics ON lyrics.url = songs.url " +
            "WHERE lyrics.url IS NULL OR (lyrics.synced = 0 AND " +
            "(lyrics.fetchedAt <= :expiredBefore OR (:canSync AND lyrics.reference IS NOT NULL))) " +
            "ORDER BY songs.downloadedAt DESC",
    )
    suspend fun missingDownloads(expiredBefore: Long, canSync: Boolean): List<SongEntity>
}
