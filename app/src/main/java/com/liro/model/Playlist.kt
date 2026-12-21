package com.liro.model

/** Lista de reproducción de favoritas. [covers]: las portadas de sus primeras canciones, para el mosaico. */
data class Playlist(
    val id: Long,
    val name: String,
    val songCount: Int = 0,
    /** Suma de las duraciones conocidas. */
    val durationSeconds: Long = 0,
    val covers: List<String> = emptyList(),
)
