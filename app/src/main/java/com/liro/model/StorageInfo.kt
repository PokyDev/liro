package com.liro.model

/** Dónde se guardan las canciones y cuánto ocupan frente al espacio del dispositivo. Todo en bytes. */
data class StorageInfo(val path: String, val songsBytes: Long, val freeBytes: Long, val totalBytes: Long)
