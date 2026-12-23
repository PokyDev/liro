package com.liro.model

/** Qué muestra Buscar: canciones, videos musicales o las dos cosas. */
enum class SearchFilter {
    MUSIC, VIDEO;

    companion object {
        /** Lo que se busca hasta que el usuario elige. */
        val Default = setOf(MUSIC)
    }
}

/** Enciende o apaga [filter]. El último encendido no se apaga: sin filtros no habría nada que buscar. */
fun Set<SearchFilter>.toggle(filter: SearchFilter): Set<SearchFilter> =
    if (filter in this) (this - filter).ifEmpty { this } else this + filter
