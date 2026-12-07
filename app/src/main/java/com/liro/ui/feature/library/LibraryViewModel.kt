package com.liro.ui.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liro.data.repository.DownloadRepository
import com.liro.model.DownloadState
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
 * Biblioteca (lo descargado) y los botones de descarga de toda la app: la búsqueda y el detalle también los usan,
 * por eso vive en el ámbito de la Activity. Descargar y borrar piden dos toques: el primero arma, el segundo confirma.
 * Solo un botón está armado a la vez, sea de descargar o de borrar.
 */
@HiltViewModel
class LibraryViewModel @Inject constructor(private val repository: DownloadRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private var disarmJob: Job? = null

    init {
        viewModelScope.launch { repository.songs.collect { songs -> _uiState.update { it.copy(songs = songs) } } }
        viewModelScope.launch { repository.states.collect { states -> _uiState.update { it.copy(downloads = states) } } }
        viewModelScope.launch { repository.storage.collect { storage -> _uiState.update { it.copy(storage = storage) } } }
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

    /** Igual que [onDownloadClick], pero el segundo toque borra la canción descargada. */
    fun onDeleteClick(song: Song) {
        if (_uiState.value.armedDeleteUrl == song.url) {
            disarm()
            viewModelScope.launch { repository.delete(song.url) }
        } else {
            arm { it.copy(armedDeleteUrl = song.url) }
        }
    }

    /** Cancelar no pide confirmación: no se pierde nada que no se pueda volver a descargar. */
    fun onCancelDownload(song: Song) = repository.cancel(song.url)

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
        _uiState.update { it.copy(armedUrl = null, armedDeleteUrl = null) }
    }
}
