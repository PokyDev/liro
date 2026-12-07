package com.liro.model

/** Lo que solo se conoce al abrir una canción. [audioUrl] caduca en horas: nunca se guarda. */
data class SongDetails(
    val audioUrl: String,
    /** -1 si YouTube los oculta. */
    val likeCount: Long,
    /** -1 si se desconoce. */
    val viewCount: Long,
)
