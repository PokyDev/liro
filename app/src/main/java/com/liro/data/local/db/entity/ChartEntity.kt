package com.liro.data.local.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Último ranking mundial descargado: se muestra sin red hasta que llegue uno nuevo. */
@Entity(tableName = "chart_songs")
data class ChartSongEntity(
    @PrimaryKey val position: Int,
    val url: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String?,
    val artworkUrl: String?,
    val viewCount: Long,
)

@Entity(tableName = "chart_artists")
data class ChartArtistEntity(
    @PrimaryKey val position: Int,
    val name: String,
    val imageUrl: String?,
    val viewCount: Long,
)
