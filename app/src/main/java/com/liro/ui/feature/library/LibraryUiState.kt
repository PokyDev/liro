package com.liro.ui.feature.library

import com.liro.data.repository.FolderRepository
import com.liro.model.DownloadState
import com.liro.model.Folder
import com.liro.model.Song
import com.liro.model.SongLocation
import com.liro.model.StorageInfo
import com.liro.ui.components.MoveTarget

data class LibraryUiState(
    /** Todo lo descargado, en el orden del usuario (al principio, el de descarga). null mientras Room responde. */
    val songs: List<Song>? = null,
    /** Todas las carpetas, a cualquier profundidad, la más reciente primero. */
    val folders: List<Folder> = emptyList(),
    /** Por URL: carpeta donde está cada canción y lo que ocupa. Sin entrada = en la raíz. */
    val locations: Map<String, SongLocation> = emptyMap(),
    /** Carpeta abierta; [Folder.ROOT] = la raíz de la Biblioteca. Se lee con [currentFolderId]. */
    val openedFolderId: Long = Folder.ROOT,
    /** Deslizar hacia abajo: se vuelve a leer todo. */
    val refreshing: Boolean = false,
    /** Estado de descarga por URL de canción; sin entrada = no descargada. */
    val downloads: Map<String, DownloadState> = emptyMap(),
    /** Canción cuyo botón espera el segundo toque. Solo una a la vez. */
    val armedUrl: String? = null,
    /** Canciones marcadas en el modo selección (pulsación larga). Excluye a [selectedFolderIds]. */
    val selectedUrls: Set<String> = emptySet(),
    /** Carpetas marcadas. Marcar una canción las desmarca, y al revés: se borran de forma distinta. */
    val selectedFolderIds: Set<Long> = emptySet(),
    /** "Eliminar" del menú de selección espera el segundo toque. Excluye a [armedUrl]. */
    val deleteArmed: Boolean = false,
    /** Nombre que se escribe en el menú de crear carpeta, ya limpio. */
    val folderName: String = "",
    /** "Crear" del menú de crear carpeta espera el segundo toque. */
    val createArmed: Boolean = false,
    /** "Descargar" de la hoja de selección de Buscar espera el segundo toque. Excluye a los demás armados. */
    val downloadSelectedArmed: Boolean = false,
    /** Aviso de éxito pendiente. null = nada que avisar. */
    val notice: LibraryNotice? = null,
    /** La carpeta de canciones y el espacio del dispositivo. null mientras se calcula. */
    val storage: StorageInfo? = null,
    /** El contenedor de almacenamiento muestra la carpeta y la barra (true) o solo una fila (false). */
    val storageExpanded: Boolean = true,
) {
    val isSelecting: Boolean get() = selectedUrls.isNotEmpty() || selectedFolderIds.isNotEmpty()

    /** La carpeta abierta, o la raíz si ya no existe: nunca se queda mostrando una carpeta fantasma vacía. */
    val currentFolderId: Long
        get() = openedFolderId.takeIf { id -> id == Folder.ROOT || folders.any { it.id == id } } ?: Folder.ROOT

    val currentFolder: Folder? get() = folders.firstOrNull { it.id == currentFolderId }

    /** Las carpetas de la carpeta abierta. */
    val visibleFolders: List<Folder> get() = folders.filter { it.parentId == currentFolderId }

    /** Las canciones de la carpeta abierta. null mientras Room responde. */
    val visibleSongs: List<Song>? get() = songs?.let { songsIn(currentFolderId) }

    /** Las canciones de una carpeta (sin las de sus subcarpetas): la cola cuando se toca una de ellas. */
    fun songsIn(folderId: Long): List<Song> = songs.orEmpty().filter { folderOf(it.url) == folderId }

    /** Raíz → carpeta abierta, sin la raíz. Vacío en la raíz. */
    val path: List<Folder>
        get() = generateSequence(currentFolder) { f -> folders.firstOrNull { it.id == f.parentId } }
            .take(folders.size).toList().reversed()

    /** El almacenamiento, con lo que ocupa la carpeta abierta (subcarpetas incluidas) en vez de todas las canciones. */
    val shownStorage: StorageInfo?
        get() = storage?.let { all ->
            if (currentFolderId == Folder.ROOT) return@let all
            val parents = parents()
            all.copy(
                songsBytes = locations.values
                    .filter { FolderRepository.isInside(it.folderId, currentFolderId, parents) }
                    .sumOf { it.bytes },
            )
        }

    /** Canciones y subcarpetas que tiene dentro (sin bajar más): el subtítulo de la fila. */
    fun contentOf(folder: Folder): FolderContent = FolderContent(
        songs = songCounts[folder.id] ?: 0,
        folders = folderCounts[folder.id] ?: 0,
    )

    // Contadas una vez por estado y no por fila: recorrer todas las canciones en cada carpeta crece con carpetas × canciones.
    private val songCounts: Map<Long, Int> by lazy { songs.orEmpty().groupingBy { folderOf(it.url) }.eachCount() }
    private val folderCounts: Map<Long, Int> by lazy { folders.groupingBy { it.parentId }.eachCount() }

    /**
     * A dónde se puede mover lo marcado, como árbol aplanado: la raíz y todas las carpetas, menos la abierta (ahí ya
     * está) y, si se mueven carpetas, ellas mismas y lo que tienen dentro.
     */
    val moveTargets: List<MoveTarget>
        get() = buildList {
            fun visit(parentId: Long, depth: Int) {
                folders.filter { it.parentId == parentId && it.id !in selectedFolderIds }.sortedBy { it.name.lowercase() }.forEach {
                    if (it.id != currentFolderId) add(MoveTarget(it.id, it.name, depth))
                    visit(it.id, depth + 1)
                }
            }
            if (currentFolderId != Folder.ROOT) add(MoveTarget(Folder.ROOT, null, 0))
            visit(Folder.ROOT, if (currentFolderId != Folder.ROOT) 1 else 0)
        }

    /** Ya hay una carpeta con ese nombre aquí (sin distinguir mayúsculas): "Crear" no se puede usar. */
    val folderNameTaken: Boolean get() = folderName.trim().let { name -> visibleFolders.any { it.name.equals(name, ignoreCase = true) } }

    val canCreateFolder: Boolean get() = folderName.isNotBlank() && !folderNameTaken

    fun folderOf(url: String): Long = locations[url]?.folderId ?: Folder.ROOT

    fun parents(): Map<Long, Long> = folders.associate { it.id to it.parentId }
}

/** Las canciones de [urls] (las de una carpeta) en ese orden, en los huecos que ya ocupaban: las demás no se mueven. */
internal fun List<Song>.reordered(urls: List<String>): List<Song> {
    val byUrl = associateBy { it.url }
    val moved = urls.mapNotNull { byUrl[it] }
    val keys = moved.mapTo(HashSet()) { it.url }
    val next = moved.iterator()
    return map { if (it.url in keys) next.next() else it }
}

data class FolderContent(val songs: Int, val folders: Int)

sealed interface LibraryNotice {
    data class SongsDeleted(val count: Int) : LibraryNotice
    /** Descargas puestas en cola desde Buscar (0 = ya estaban todas). */
    data class DownloadsStarted(val count: Int) : LibraryNotice
    data class FoldersDeleted(val count: Int) : LibraryNotice
    data class FolderCreated(val name: String) : LibraryNotice
    /** [folderName] null = a la raíz de la Biblioteca. */
    data class Moved(val count: Int, val folders: Boolean, val folderName: String?) : LibraryNotice
}

/** Clave de fila (y de la lista) de una carpeta. La de una canción es su URL (https://…): nunca chocan. */
fun folderKey(folder: Folder) = "folder:${folder.id}"
