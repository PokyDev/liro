package com.liro.data.local.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Canción descargada: el audio y la portada viven en filesDir, los datos aquí. */
@Entity(tableName = "songs")
data class SongEntity(
    /** Página de YouTube de la canción: la misma clave que usa el reproductor. */
    @PrimaryKey val url: String,
    val title: String,
    val artist: String,
    val durationSeconds: Long,
    val viewCount: Long,
    val likeCount: Long,
    /** Ruta absoluta del audio original (m4a/opus). */
    val audioPath: String,
    /** Ruta absoluta de la portada; null si no se pudo bajar (se usa [artworkUrl]). */
    val artworkPath: String?,
    val thumbnailUrl: String?,
    val artworkUrl: String?,
    val downloadedAt: Long,
)
