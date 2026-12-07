package com.liro.model

/** Un bloque de resultados. [next] pide el bloque siguiente; null si no hay más. */
class SongPage(val songs: List<Song>, val next: (suspend () -> SongPage)?)
