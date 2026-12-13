package com.liro.data.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Carpeta de la Biblioteca. Es solo un registro: los archivos siguen todos en la carpeta de canciones y el nombre
 * nunca toca el disco. El nombre es único entre hermanas sin distinguir mayúsculas (la base también lo impide).
 */
@Entity(tableName = "folders", indices = [Index("parentId", "name", unique = true)])
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
    val createdAt: Long,
    /** Carpeta que la contiene; 0 = la raíz de la Biblioteca (no null: SQLite no hace únicos los NULL). */
    @ColumnInfo(defaultValue = "0") val parentId: Long = 0,
)
