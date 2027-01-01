package com.liro.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.liro.data.local.db.entity.SongEntity
import kotlinx.coroutines.flow.Flow

data class SongPosition(val url: String, val position: Long)

@Dao
interface SongDao {

    /** En el orden del usuario; si no lo ha tocado, la primera que descargó arriba. */
    @Query("SELECT * FROM songs ORDER BY position, url")
    fun observeAll(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE url = :url")
    suspend fun get(url: String): SongEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(song: SongEntity)

    @Query("DELETE FROM songs WHERE url = :url")
    suspend fun delete(url: String)

    @Query("SELECT url, position FROM songs")
    suspend fun positions(): List<SongPosition>

    @Query("UPDATE songs SET position = :position WHERE url = :url")
    suspend fun setPosition(url: String, position: Long)

    /** Deja las canciones de [urls] (las de una carpeta) en ese orden, sin mover las demás. */
    @Transaction
    suspend fun reorder(urls: List<String>) = reorderedPositions(positions(), urls).forEach { setPosition(it.url, it.position) }
}

/**
 * Los sitios que cambian para dejar [urls] en ese orden: se reparten los mismos que ya ocupaban, así las demás carpetas no se
 * enteran. Dos iguales (descargadas en el mismo instante) se separan. Las que ya no existen se ignoran.
 */
internal fun reorderedPositions(current: List<SongPosition>, urls: List<String>): List<SongPosition> {
    val known = current.associate { it.url to it.position }
    val order = urls.distinct().filter { it in known }
    var last = Long.MIN_VALUE
    val slots = order.map { known.getValue(it) }.sorted().map { slot -> maxOf(slot, last + 1).also { last = it } }
    return order.zip(slots, ::SongPosition).filter { it.position != known[it.url] }
}
