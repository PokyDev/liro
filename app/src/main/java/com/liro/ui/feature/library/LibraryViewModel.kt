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
        val revealed = _uiState.value.revealedKey
        if (revealed != null && revealed !in urls && folders.none { folderKey(it) == revealed }) onHideDelete()
    }

    /**
     * Primer toque: arma este botón (y desarma cualquier otro) durante [DOWNLOAD_CONFIRM_MS].
     * Segundo toque a tiempo: descarga. En curso o ya descargada, no hace nada.
     */
    fun onDownloadClick(song: Song) {
        val state = _uiState.value
        val current = state.downloads[song.url]
        if (current != null && current != DownloadState.Failed) return
        if (state.armedUrl == song.url) {
            disarm()
            repository.download(song, retry = current == DownloadState.Failed)
        } else {
            arm { it.copy(armedUrl = song.url) }
        }
    }

    /** Cancelar no pide confirmación: no se pierde nada que no se pueda volver a descargar. */
    fun onCancelDownload(song: Song) = repository.cancel(song.url)

    fun onToggleStorage() {
        val expanded = !_uiState.value.storageExpanded
        _uiState.update { it.copy(storageExpanded = expanded) } // al instante; DataStore lo confirma después
        viewModelScope.launch { settings.setStorageExpanded(expanded) }
    }

    /**
     * Deslizar la fila (o tocarla en el modo selección) la marca o desmarca. La primera entra en el modo; sin ninguna, se sale.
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

    /** Back o salir de la Biblioteca: también cierra la fila abierta a la izquierda. */
    fun onClearSelection() {
        disarmDelete()
        onHideDelete()
        _uiState.update { it.copy(selectedUrls = emptySet(), selectedFolderIds = emptySet()) }
    }

    /** Deslizar una fila ([key]: URL de la canción o [folderKey]) a la izquierda deja a la vista su "Eliminar" y cierra la que estuviera abierta. */
    fun onRevealDelete(key: String) {
        onHideDelete()
        _uiState.update { it.copy(revealedKey = key) }
    }

    fun onHideDelete() {
        if (_uiState.value.deleteArmedKey != null) disarm()
        _uiState.update { it.copy(revealedKey = null) }
    }

    /** Primer toque: arma el "Eliminar" de la fila durante [DOWNLOAD_CONFIRM_MS]. Segundo a tiempo: borra esa canción. */
    fun onDeleteOneClick(song: Song) = deleteOne(song.url) {
        repository.delete(song.url)
        LibraryNotice.SongsDeleted(1)
    }

    /** Como [onDeleteOneClick], para una carpeta. */
    fun onDeleteFolderClick(folder: Folder) = deleteOne(folderKey(folder)) {
        folderRepository.delete(setOf(folder.id))
        observe()
        LibraryNotice.FoldersDeleted(1)
    }

    private fun deleteOne(key: String, delete: suspend () -> LibraryNotice) {
        if (_uiState.value.deleteArmedKey != key) {
            arm { it.copy(deleteArmedKey = key) }
            return
        }
        disarm()
        _uiState.update { it.copy(revealedKey = null) }
        viewModelScope.launch {
            val notice = delete()
            _uiState.update { it.copy(notice = notice) }
        }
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
        onHideDelete()
        _uiState.update { it.copy(openedFolderId = it.currentFolder?.parentId ?: Folder.ROOT) }
    }

    private fun goTo(folderId: Long) {
        onClearSelection()
        _uiState.update { it.copy(openedFolderId = folderId) }
    }

    /**
     * Pulsación larga sobre una fila para arrastrarla: si no estaba marcada, se marca (con las mismas reglas que
     * deslizarla), así se arrastra junto a lo ya marcado o, sin nada marcado, sola.
     */
    fun onStartDrag(song: Song) {
        onHideDelete()
        if (song.url !in _uiState.value.selectedUrls) onToggleSelected(song)
    }

    fun onStartDrag(folder: Folder) {
        onHideDelete()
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
        _uiState.update { it.copy(selectedUrls = emptySet(), selectedFolderIds = emptySet(), revealedKey = null) }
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
        _uiState.update { it.copy(armedUrl = null, deleteArmed = false, deleteArmedKey = null, createArmed = false) }
    }

    private fun disarmDelete() {
        if (_uiState.value.deleteArmed) disarm()
    }

    companion object {
        const val REFRESH_MIN_MS = 700L
    }
}
