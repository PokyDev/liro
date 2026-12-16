package com.liro.ui.feature.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liro.data.repository.FavoritesRepository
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
 * El corazón de las filas (ámbito de la Activity). Marcar es un toque; desmarcar pide confirmarlo en una hoja que se
 * cancela sola pasado [DOWNLOAD_CONFIRM_MS].
 */
@HiltViewModel
class FavoritesViewModel @Inject constructor(private val repository: FavoritesRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(FavoritesUiState())
    val uiState: StateFlow<FavoritesUiState> = _uiState.asStateFlow()

    private var cancelJob: Job? = null

    init {
        viewModelScope.launch { repository.favoriteUrls.collect { urls -> _uiState.update { it.copy(urls = urls) } } }
    }

    fun onFavoriteClick(song: Song) {
        if (song.url !in _uiState.value.urls) {
            viewModelScope.launch { repository.add(song) }
            return
        }
        cancelJob?.cancel()
        _uiState.update { it.copy(removing = song) }
        cancelJob = viewModelScope.launch {
            delay(DOWNLOAD_CONFIRM_MS.toLong())
            onDismissRemove()
        }
    }

    fun onConfirmRemove() {
        val song = _uiState.value.removing ?: return
        onDismissRemove()
        viewModelScope.launch { repository.remove(song.url) }
    }

    fun onDismissRemove() {
        cancelJob?.cancel()
        _uiState.update { it.copy(removing = null) }
    }
}
