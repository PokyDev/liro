package com.liro.model

/** Carpeta de la Biblioteca, dentro de [parentId] ([ROOT] = la raíz). */
data class Folder(val id: Long, val name: String, val parentId: Long = ROOT) {
    companion object {
        /** Largo máximo del nombre: lo aplica el repositorio y lo muestra el contador del menú. */
        const val MAX_NAME_LENGTH = 40

        /** La raíz de la Biblioteca: no es una carpeta guardada. */
        const val ROOT = 0L
    }
}

/** Dónde está una canción descargada y cuánto ocupa (audio y portada). */
data class SongLocation(val folderId: Long, val bytes: Long)
