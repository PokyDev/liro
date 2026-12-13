package com.liro.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Una escucha (30 s sonando) de una canción, desde Buscar o Biblioteca. Guarda copia de los datos de la canción para
 * armar "Escuchadas últimamente" sin red. Nunca la URL de stream, que caduca.
 */
@Entity(tableName = "plays", indices = [Index("playedAt")])
data class PlayEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val artist: String,
    val durationSeconds: Long,
    val thumbnailUrl: String?,
    val artworkUrl: String?,
    val playedAt: Long,
)
