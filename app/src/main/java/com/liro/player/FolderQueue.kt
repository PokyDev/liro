package com.liro.player

import androidx.core.os.bundleOf
import androidx.media3.common.MediaMetadata

/** La lista que suena en su orden. [id]: la carpeta ([Kind.LIBRARY]) o la lista de reproducción ([Kind.PLAYLIST]). */
data class QueueSource(val kind: Kind, val id: Long = 0) {
    /** [SHUFFLE]: una lista de Favoritos barajada; su orden es solo de la cola. */
    enum class Kind { LIBRARY, FAVORITES, PLAYLIST, SHUFFLE }
}

/**
 * De qué está hecha la cola. Viaja en los metadatos de la playlist, así sobrevive a cerrar la app.
 * Desde la Biblioteca o Favoritos: las [localCount] primeras son la lista [source] en su orden y lo demás, el mix de la última.
 * Desde cualquier otro sitio ([source] null): toda la cola es el mix de la semilla.
 */
internal data class QueueInfo(
    val source: QueueSource? = null,
    /** null = la raíz de la Biblioteca. */
    val sourceName: String? = null,
    val localCount: Int = 0,
    val seedTitle: String? = null,
    val seedUrl: String? = null,
) {
    fun toMetadata(): MediaMetadata = MediaMetadata.Builder()
        .setTitle(seedTitle)
        // Media3 no mira dentro de las extras al comparar: sin esto, un cambio solo ahí no llegaría a nadie.
        .setDescription(toString())
        .setExtras(
            bundleOf(
                KEY_SOURCE_NAME to sourceName,
                KEY_SOURCE to source?.kind?.name,
                KEY_SOURCE_ID to (source?.id ?: 0L),
                KEY_LOCAL_COUNT to localCount,
                KEY_SEED_URL to seedUrl,
            ),
        )
        .build()

    companion object {
        fun of(metadata: MediaMetadata): QueueInfo {
            val extras = metadata.extras
            return QueueInfo(
                source = extras?.getString(KEY_SOURCE)?.let { QueueSource(QueueSource.Kind.valueOf(it), extras.getLong(KEY_SOURCE_ID)) },
                sourceName = extras?.getString(KEY_SOURCE_NAME),
                localCount = extras?.getInt(KEY_LOCAL_COUNT) ?: 0,
                seedTitle = metadata.title?.toString(),
                seedUrl = extras?.getString(KEY_SEED_URL),
            )
        }

        private const val KEY_SOURCE = "liro.source"
        private const val KEY_SOURCE_ID = "liro.sourceId"
        private const val KEY_SOURCE_NAME = "liro.sourceName"
        private const val KEY_LOCAL_COUNT = "liro.localCount"
        private const val KEY_SEED_URL = "liro.seedUrl"
    }
}

/** Lo que va antes y después de la que suena al cambiar la lista, y si el mix del final se queda. */
internal data class FolderSync<T>(val before: List<T>, val after: List<T>, val keepMix: Boolean)

/**
 * La cola de una lista cuando pasa a ser [songs], sin tocar la que suena ([queue] en [index]).
 * Sonando el mix, solo cambia la parte de la lista (toda en [FolderSync.before]). Sonando una de la lista, el mix se queda solo si
 * ella sigue siendo la última y es su semilla. Si la que suena ya no está en ella, conserva su puesto.
 */
internal fun <T> folderSync(queue: List<String>, index: Int, info: QueueInfo, songs: List<T>, url: (T) -> String): FolderSync<T> {
    if (index >= info.localCount) return FolderSync(songs, emptyList(), keepMix = true)
    val current = queue[index]
    val at = songs.indexOfFirst { url(it) == current }
    val before = songs.take(if (at >= 0) at else index)
    val after = songs.drop(if (at >= 0) at + 1 else index)
    return FolderSync(before, after, keepMix = after.isEmpty() && info.seedUrl == current)
}
