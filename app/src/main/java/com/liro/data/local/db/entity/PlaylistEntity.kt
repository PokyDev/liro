package com.liro.data.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Lista de reproducción de favoritas. Nombre único sin distinguir mayúsculas (la base también lo impide). */
@Entity(tableName = "playlists", indices = [Index("name", unique = true)])
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
    val createdAt: Long,
)

/** Una favorita dentro de una lista, en el puesto [position]. Una favorita puede estar en varias listas. */
@Entity(tableName = "playlist_songs", primaryKeys = ["playlistId", "url"], indices = [Index("url")])
data class PlaylistSongEntity(
    val playlistId: Long,
    val url: String,
    val position: Int,
)
