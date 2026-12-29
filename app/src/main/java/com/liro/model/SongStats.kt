package com.liro.model

/** Vistas y likes de una canción en YouTube. Negativo: no se sabe (p. ej. quien la subió oculta los likes). */
data class SongStats(val views: Long, val likes: Long)
