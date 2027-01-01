package com.liro.model

/** La letra de una canción. Sin [synced] solo se lee: los tiempos de sus frases no valen; con [syncing], se están buscando. */
data class Lyrics(val lines: List<LyricLine>, val synced: Boolean, val syncing: Boolean = false)

/** Una frase y cuándo empieza. En un tramo sin voz, [text] es «♪». */
data class LyricLine(val startMs: Long, val text: String)

const val INSTRUMENTAL = "♪"

/** La frase que suena en [positionMs]: la última que ya empezó; -1 antes de la primera. */
fun List<LyricLine>.indexAt(positionMs: Long): Int {
    val found = binarySearchBy(positionMs) { it.startMs }
    return if (found >= 0) found else -found - 2
}
