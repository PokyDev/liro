package com.liro.data.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Canción descargada: el audio y la portada viven en filesDir, los datos aquí. */
@Entity(tableName = "songs", indices = [Index("folderId")])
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
    /** Carpeta de la Biblioteca donde está; 0 = la raíz. Lo descargado cae en la raíz. */
    @ColumnInfo(defaultValue = "0") val folderId: Long = 0,
    /**
     * Su sitio en la Biblioteca, de menor a mayor. Nace como la fecha de descarga (lo nuevo cae al final) y solo cambia si el
     * usuario la mueve. Es única en toda la Biblioteca: cada carpeta enseña las suyas en este orden.
     */
    @ColumnInfo(defaultValue = "0") val position: Long = downloadedAt,
)
