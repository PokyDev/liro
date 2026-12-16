package com.liro.data.local.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Canción marcada con el corazón. Copia sus datos (como [PlayEntity]) para poder listarla sin red; nunca la URL de stream. */
@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val url: String,
    val title: String,
    val artist: String,
    val durationSeconds: Long,
    val thumbnailUrl: String?,
    val artworkUrl: String?,
    val addedAt: Long,
)
