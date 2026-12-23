package com.liro.model

/** Lo que solo se conoce al abrir una canción. [audioUrl] caduca en horas: nunca se guarda. */
data class SongDetails(
    val audioUrl: String,
    /** -1 si YouTube los oculta. */
    val likeCount: Long,
    /** -1 si se desconoce. */
    val viewCount: Long,
    /** YouTube negó la canción y suena otra subida del mismo tema. */
    val alternative: Boolean = false,
    /** La pista de video, sin audio; caduca igual. null si no trae una de descarga directa. */
    val videoUrl: String? = null,
)
