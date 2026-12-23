package com.liro.data.local.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Si una canción de YouTube Music es un video musical o la pista de audio. Es un dato fijo de cada URL: se pregunta una
 * vez y vale para todas las listas (escuchas, favoritas, descargas, Inicio…), también sin red.
 */
@Entity(tableName = "song_kinds")
data class SongKindEntity(@PrimaryKey val url: String, val isVideo: Boolean)
