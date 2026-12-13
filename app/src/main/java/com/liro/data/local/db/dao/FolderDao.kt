package com.liro.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.liro.data.local.db.entity.FolderEntity
import kotlinx.coroutines.flow.Flow

/** Carpetas y dónde está cada canción (la columna folderId de songs): todo lo que se mueve entre carpetas. */
@Dao
interface FolderDao {

    /** La más reciente primero, como las canciones. */
    @Query("SELECT * FROM folders ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders")
    suspend fun all(): List<FolderEntity>

    /** -1 si ya existe una hermana con ese nombre. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(folder: FolderEntity): Long

    /** 0 si en el destino ya hay una con ese nombre: no se mueve. */
    @Query("UPDATE OR IGNORE folders SET parentId = :parentId, name = :name WHERE id = :id")
    suspend fun move(id: Long, parentId: Long, name: String): Int

    @Query("UPDATE songs SET folderId = :folderId WHERE url IN (:urls)")
    suspend fun moveSongs(urls: Set<String>, folderId: Long)

    @Query("UPDATE songs SET folderId = :to WHERE folderId = :from")
    suspend fun moveAllSongs(from: Long, to: Long)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun delete(id: Long)

    /**
     * Borra las carpetas sin perder nada: sus canciones y subcarpetas suben a la carpeta que las contenía.
     * Una subcarpeta cuyo nombre ya existe arriba sube como "Nombre (2)", "(3)"…
     */
    @Transaction
    suspend fun deleteKeepingContents(ids: Set<Long>) {
        for (id in ids) {
            val all = all() // otra vez en cada vuelta: borrar una antecesora ya movió a esta
            val folder = all.firstOrNull { it.id == id } ?: continue
            moveAllSongs(id, folder.parentId)
            all.filter { it.parentId == id }.forEach { child ->
                var n = 1
                while (move(child.id, folder.parentId, if (n == 1) child.name else "${child.name} ($n)") == 0) n++
            }
            delete(id)
        }
    }
}
