package com.liro.data.local.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Vistas y likes de una canción (-1 si no se sabe) y cuándo se pidieron. Aparte de [SongKindEntity]: aquel dato es fijo
 * y este envejece. Vale para todas las listas, también sin red.
 */
@Entity(tableName = "song_stats")
data class SongStatsEntity(@PrimaryKey val url: String, val views: Long, val likes: Long, val fetchedAt: Long)
