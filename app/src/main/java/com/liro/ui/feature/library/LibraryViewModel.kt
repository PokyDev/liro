package com.liro.ui.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liro.data.repository.DownloadRepository
import com.liro.data.repository.FolderRepository
import com.liro.data.repository.SettingsRepository
import com.liro.model.DownloadState
import com.liro.model.Folder
import com.liro.model.Song
import com.liro.ui.components.DOWNLOAD_CONFIRM_MS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Biblioteca (lo descargado y las carpetas) y los botones de descarga de toda la app: la búsqueda y el detalle también
 * los usan, por eso vive en el ámbito de la Activity. Descargar, eliminar y crear carpeta piden dos toques: el primero
 * arma, el segundo confirma. Solo una cosa está armada a la vez.
 * También la carpeta abierta: se entra tocándola y Back sube; lo marcado se mueve desde el ⋮ o arrastrándolo.
 */
@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val repository: DownloadRepository,
    private val folderRepository: FolderRepository,
    private val settings: SettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private var disarmJob: Job? = null

    private var dataJob: Job? = null

    init {
        observe()
        viewModelScope.launch { settings.storageExpanded.collect { expanded -> _uiState.update { it.copy(storageExpanded = expanded) } } }
    }

    /**
     * Lee (o vuelve a leer desde cero) lo descargado y las carpetas. Se llama otra vez tras mover o borrar carpetas y al
     * deslizar hacia abajo: la vista no depende solo de que Room avise del cambio. El estado no se vacía: sin parpadeo.
     */
    private fun observe() {
        dataJob?.cancel()
        dataJob = viewModelScope.launch {
            launch {
                repository.songs.collect { songs ->
                    _uiState.update { it.copy(songs = songs) }
                    dropGone()
                }
            }
            launch {
                folderRepository.folders.collect { folders ->
                    _uiState.update { it.copy(folders = folders) }
                    dropGone()
                }
            }
            launch { repository.locations.collect { locations -> _uiState.update { it.copy(locations = locations) } } }
            launch { repository.states.collect { states -> _uiState.update { it.copy(downloads = states) } } }
            launch { repository.storage.collect { storage -> _uiState.update { it.copy(storage = storage) } } }
        }
    }

    /** Deslizar hacia abajo: vuelve a leerlo todo. El indicador se queda un mínimo para que no sea un destello. */
    fun onRefresh() {
        if (_uiState.value.refreshing) return
        _uiState.update { it.copy(refreshing = true) }
        observe()
        viewModelScope.launch {
            delay(REFRESH_MIN_MS)
            _uiState.update { it.copy(refreshing = false) }
        }
    }

    /** Lo borrado (aquí o desde otro sitio) deja de estar seleccionado o abierto. */
    private fun dropGone() {
        val urls = _uiState.value.songs.orEmpty().mapTo(HashSet()) { it.url }
        val folders = _uiState.value.folders
        val folderIds = folders.mapTo(HashSet()) { it.id }
        _uiState.update {
            it.copy(
                // La carpeta abierta se eliminó (desde otro sitio o al borrar una antecesora): se vuelve a la raíz.
                openedFolderId = it.openedFolderId.takeIf { id -> id == Folder.ROOT || id in folderIds } ?: Folder.ROOT,
                selectedUrls = it.selectedUrls.filterTo(HashSet()) { url -> url in urls },
                selectedFolderIds = it.selectedFolderIds.filterTo(HashSet()) { id -> id in folderIds },
            )
        }
        if (!_uiState.value.isSelecting) disarmDelete()
    }

    /**
     * Primer toque: arma este botón (y desarma cualquier otro) durante [DOWNLOAD_CONFIRM_MS].
     * Segundo toque a tiempo: descarga. En curso o ya descargada, no hace nada.
     */
    fun onDownloadClick(song: Song) {
        val state = _uiState.value
        if (!canDownload(song)) return
        if (state.armedUrl == song.url) {
            disarm()
            download(song)
        } else {
            arm { it.copy(armedUrl = song.url) }
        }
    }

    /**
     * "Descargar" de la hoja de selección de Buscar. Primer toque: arma durante [DOWNLOAD_CONFIRM_MS] y devuelve false.
     * Segundo a tiempo: descarga las que faltan (las descargadas o en curso se omiten), avisa cuántas y devuelve true.
     */
    fun onDownloadSelectedClick(songs: Collection<Song>): Boolean {
        if (songs.isEmpty()) return false
        if (!_uiState.value.downloadSelectedArmed) {
            arm { it.copy(downloadSelectedArmed = true) }
            return false
        }
        disarm()
        val pending = songs.filter(::canDownload)
        pending.forEach(::download)
        _uiState.update { it.copy(notice = LibraryNotice.DownloadsStarted(pending.size)) }
        return true
    }

    /** Sin descargar, o falló: se puede (re)intentar. En cola, en curso o descargada, no. */
    private fun canDownload(song: Song) = _uiState.value.downloads[song.url].let { it == null || it == DownloadState.Failed }

    private fun download(song: Song) = repository.download(song, retry = _uiState.value.downloads[song.url] == DownloadState.Failed)

    /** Cancelar no pide confirmación: no se pierde nada que no se pueda volver a descargar. */
    fun onCancelDownload(song: Song) = repository.cancel(song.url)

    fun onToggleStorage() {
        val expanded = !_uiState.value.storageExpanded
        _uiState.update { it.copy(storageExpanded = expanded) } // al instante; DataStore lo confirma después
        viewModelScope.launch { settings.setStorageExpanded(expanded) }
    }

    /**
     * Mantener pulsada la fila (o tocarla en el modo selección) la marca o desmarca. La primera entra en el modo; sin ninguna, se sale.
     * Marcar una canción desmarca las carpetas.
     */
    fun onToggleSelected(song: Song) {
        val selected = _uiState.value.selectedUrls.let { if (song.url in it) it - song.url else it + song.url }
        _uiState.update { it.copy(selectedUrls = selected, selectedFolderIds = emptySet()) }
        if (selected.isEmpty()) disarmDelete()
    }

    /** Como [onToggleSelected], para carpetas: marcar una desmarca las canciones. */
    fun onToggleFolderSelected(folder: Folder) {
        val selected = _uiState.value.selectedFolderIds.let { if (folder.id in it) it - folder.id else it + folder.id }
        _uiState.update { it.copy(selectedFolderIds = selected, selectedUrls = emptySet()) }
        if (selected.isEmpty()) disarmDelete()
    }

    /** Back, tocar fuera o salir de la Biblioteca. */
    fun onClearSelection() {
        disarmDelete()
        _uiState.update { it.copy(selectedUrls = emptySet(), selectedFolderIds = emptySet()) }
    }

    /** Primer toque: arma "Eliminar" durante [DOWNLOAD_CONFIRM_MS]. Segundo a tiempo: borra todo lo marcado (canciones o carpetas). */
    fun onDeleteSelectedClick() {
        val state = _uiState.value
        if (!state.isSelecting) return
        if (!state.deleteArmed) {
            arm { it.copy(deleteArmed = true) }
            return
        }
        disarm()
        val urls = state.selectedUrls
        val folderIds = state.selectedFolderIds
        _uiState.update { it.copy(selectedUrls = emptySet(), selectedFolderIds = emptySet()) }
        viewModelScope.launch {
            val notice = if (folderIds.isNotEmpty()) {
                folderRepository.delete(folderIds)
                observe()
                LibraryNotice.FoldersDeleted(folderIds.size)
            } else {
                urls.forEach { repository.delete(it) }
                LibraryNotice.SongsDeleted(urls.size)
            }
            _uiState.update { it.copy(notice = notice) }
        }
    }

    /** Lo escrito se limpia al momento (sin saltos de línea ni caracteres de control, hasta 40). Cambiarlo desarma "Crear". */
    fun onFolderNameChange(raw: String) {
        val name = FolderRepository.cleanFolderName(raw)
        if (name == _uiState.value.folderName) return
        if (_uiState.value.createArmed) disarm()
        _uiState.update { it.copy(folderName = name) }
    }

    /** Primer toque: arma "Crear" durante [DOWNLOAD_CONFIRM_MS]. Segundo a tiempo: crea la carpeta. Vacío o repetido no hace nada. */
    fun onCreateFolderClick() {
        val state = _uiState.value
        if (!state.canCreateFolder) return
        if (!state.createArmed) {
            arm { it.copy(createArmed = true) }
            return
        }
        disarm()
        val name = state.folderName.trim()
        _uiState.update { it.copy(folderName = "") }
        viewModelScope.launch {
            if (folderRepository.create(name, state.currentFolderId)) _uiState.update { it.copy(notice = LibraryNotice.FolderCreated(name)) }
        }
    }

    /** Cerrar el menú sin crear descarta lo escrito. */
    fun onCreateMenuDismiss() {
        if (_uiState.value.createArmed) disarm()
        _uiState.update { it.copy(folderName = "") }
    }

    fun onNoticeShown() = _uiState.update { it.copy(notice = null) }

    /** Entrar en una carpeta. Lo marcado o abierto se suelta: la lista cambia entera. */
    fun onOpenFolder(folder: Folder) = goTo(folder.id)

    /** Back dentro de una carpeta: sube a la que la contiene. */
    fun onFolderBack() = goTo(_uiState.value.currentFolder?.parentId ?: Folder.ROOT)

    /**
     * Arrastrando, mantener el dedo sobre la ←: sube un nivel sin soltar lo marcado, para dejarlo en la carpeta de arriba.
     * Siempre se sube, así que el destino nunca está dentro de una carpeta arrastrada.
     */
    fun onDragUp() {
        _uiState.update { it.copy(openedFolderId = it.currentFolder?.parentId ?: Folder.ROOT) }
    }

    private fun goTo(folderId: Long) {
        onClearSelection()
        _uiState.update { it.copy(openedFolderId = folderId) }
    }

    /**
     * Pulsación larga sobre una fila: si no estaba marcada, se marca, así se arrastra junto a lo ya marcado o, sin nada
     * marcado, sola. Ya marcada no se desmarca.
     */
    fun onStartDrag(song: Song) {
        if (song.url !in _uiState.value.selectedUrls) onToggleSelected(song)
    }

    fun onStartDrag(folder: Folder) {
        if (folder.id !in _uiState.value.selectedFolderIds) onToggleFolderSelected(folder)
    }

    /**
     * Mueve lo marcado (canciones o carpetas) a [folderId], desde la hoja del ⋮ o al soltarlo sobre una carpeta.
     * Sin confirmación: se deshace moviéndolo otra vez. Una carpeta no entra en sí misma ni en una descendiente.
     */
    fun onMoveSelected(folderId: Long) {
        val state = _uiState.value
        val urls = state.selectedUrls
        val folderIds = state.selectedFolderIds
        if (urls.isEmpty() && folderIds.isEmpty()) return
        disarm()
        _uiState.update { it.copy(selectedUrls = emptySet(), selectedFolderIds = emptySet()) }
        val targetName = state.folders.firstOrNull { it.id == folderId }?.name
        viewModelScope.launch {
            val notice = if (folderIds.isNotEmpty()) {
                LibraryNotice.Moved(folderRepository.move(folderIds, folderId), folders = true, targetName)
            } else {
                folderRepository.moveSongs(urls, folderId)
                LibraryNotice.Moved(urls.size, folders = false, targetName)
            }
            if (notice.count > 0) _uiState.update { it.copy(notice = notice) }
            observe()
        }
    }

    /**
     * Las canciones de la carpeta abierta quedan en el orden de [urls], también en la cola si es la que suena. La marca se suelta:
     * la pulsación larga era para moverla. Al momento, para que la fila no vuelva a su sitio mientras Room responde.
     */
    fun onReorder(urls: List<String>) {
        onClearSelection()
        _uiState.update { it.copy(songs = it.songs?.reordered(urls)) }
        viewModelScope.launch { repository.reorder(urls) }
    }

    private fun arm(armed: (LibraryUiState) -> LibraryUiState) {
        disarm()
        _uiState.update(armed)
        disarmJob = viewModelScope.launch {
            delay(DOWNLOAD_CONFIRM_MS.toLong())
            disarm()
        }
    }

    private fun disarm() {
        disarmJob?.cancel()
        _uiState.update {
            it.copy(armedUrl = null, deleteArmed = false, createArmed = false, downloadSelectedArmed = false)
        }
    }

    private fun disarmDelete() {
        if (_uiState.value.deleteArmed) disarm()
    }

    companion object {
        const val REFRESH_MIN_MS = 700L
    }
}
