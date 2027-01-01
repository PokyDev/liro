package com.liro.data.local.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * La letra encontrada para una canción, en LRC (vacía si no hay), y cuándo se buscó. Se ve también sin red.
 * [reference]: la canción cuyos tiempos se pueden trasladar a esta comparando los audios; null si no hay, o si ya se comparó.
 */
@Entity(tableName = "lyrics")
data class LyricsEntity(
    @PrimaryKey val url: String,
    val lrc: String,
    val synced: Boolean,
    val fetchedAt: Long,
    val reference: String? = null,
)
