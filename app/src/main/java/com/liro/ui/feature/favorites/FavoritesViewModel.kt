package com.liro.ui.feature.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liro.data.repository.FavoritesRepository
import com.liro.data.repository.FolderRepository
import com.liro.data.repository.PlaylistRepository
import com.liro.data.repository.SettingsRepository
import com.liro.model.Playlist
import com.liro.model.Song
import com.liro.ui.components.DOWNLOAD_CONFIRM_MS
import com.liro.ui.feature.library.LibraryViewModel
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
 * El corazón de las filas y la pestaña Favoritos (ámbito de la Activity). Marcar es un toque; desmarcar desde un corazón
 * pide confirmarlo en una hoja que se cancela sola pasado [DOWNLOAD_CONFIRM_MS].
 * En la pestaña: las favoritas y sus listas. Lo marcado se añade a una lista (desde el ⋮ o arrastrándolo) o se quita;
 * dentro de una lista, arrastrar reordena. Lo que borra pide dos toques, como en la Biblioteca.
 */
@HiltViewModel
class FavoritesViewModel @Inject constructor(
    private val repository: FavoritesRepository,
    private val playlistRepository: PlaylistRepository,
    private val settings: SettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(FavoritesUiState())
    val uiState: StateFlow<FavoritesUiState> = _uiState.asStateFlow()

    private var cancelJob: Job? = null
    private var disarmJob: Job? = null
    private var dataJob: Job? = null

    init {
        observe()
        viewModelScope.launch { settings.favoritesHeroExpanded.collect { expanded -> _uiState.update { it.copy(heroExpanded = expanded) } } }
    }

    fun onToggleHero() {
        val expanded = !_uiState.value.heroExpanded
        _uiState.update { it.copy(heroExpanded = expanded) } // al instante; DataStore lo confirma después
        viewModelScope.launch { settings.setFavoritesHeroExpanded(expanded) }
    }

    /** Lee (o vuelve a leer desde cero) favoritas y listas. El estado no se vacía: sin parpadeo. */
    private fun observe() {
        dataJob?.cancel()
        dataJob = viewModelScope.launch {
            launch { repository.favoriteUrls.collect { urls -> _uiState.update { it.copy(urls = urls) } } }
            launch {
                repository.songs.collect { songs ->
                    _uiState.update { it.copy(songs = songs) }
                    dropGone()
                }
            }
            launch {
                playlistRepository.playlists.collect { playlists ->
                    _uiState.update { it.copy(playlists = playlists) }
                    dropGone()
                }
            }
            launch {
                playlistRepository.songs.collect { songs ->
                    _uiState.update { it.copy(playlistSongs = songs) }
                    dropGone()
                }
            }
        }
    }

    /** Deslizar hacia abajo: vuelve a leerlo todo. El indicador se queda un mínimo para que no sea un destello. */
    fun onRefresh() {
        if (_uiState.value.refreshing) return
        _uiState.update { it.copy(refreshing = true) }
        observe()
        viewModelScope.launch {
            delay(LibraryViewModel.REFRESH_MIN_MS)
            _uiState.update { it.copy(refreshing = false) }
        }
    }

    /** Lo quitado (aquí o desde un corazón) deja de estar marcado; la lista borrada deja de estar abierta. */
    private fun dropGone() {
        _uiState.update { state ->
            val urls = state.visibleSongs.orEmpty().mapTo(HashSet()) { it.url }
            val ids = state.playlists.mapTo(HashSet()) { it.id }
            state.copy(
                openedPlaylistId = state.openedPlaylistId?.takeIf { it in ids },
                selectedUrls = state.selectedUrls.filterTo(HashSet()) { it in urls },
                selectedPlaylistIds = state.selectedPlaylistIds.filterTo(HashSet()) { it in ids },
            )
        }
        if (!_uiState.value.isSelecting) disarmRemove()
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

    /** Pulsación larga (o un toque, seleccionando) marca o desmarca. Marcar una canción desmarca las listas. */
    fun onToggleSelected(song: Song) {
        val selected = _uiState.value.selectedUrls.let { if (song.url in it) it - song.url else it + song.url }
        _uiState.update { it.copy(selectedUrls = selected, selectedPlaylistIds = emptySet()) }
        if (selected.isEmpty()) disarmRemove()
    }

    /** Como [onToggleSelected], para listas: marcar una desmarca las canciones. */
    fun onTogglePlaylistSelected(playlist: Playlist) {
        val selected = _uiState.value.selectedPlaylistIds.let { if (playlist.id in it) it - playlist.id else it + playlist.id }
        _uiState.update { it.copy(selectedPlaylistIds = selected, selectedUrls = emptySet()) }
        if (selected.isEmpty()) disarmRemove()
    }

    /** Back, tocar fuera o salir de la pestaña. */
    fun onClearSelection() {
        disarmRemove()
        _uiState.update { it.copy(selectedUrls = emptySet(), selectedPlaylistIds = emptySet()) }
    }

    /** Pulsación larga sobre una canción: se marca (si no lo estaba) y se arrastra junto a lo ya marcado. */
    fun onStartDrag(song: Song) {
        if (song.url !in _uiState.value.selectedUrls) onToggleSelected(song)
    }

    fun onOpenPlaylist(playlist: Playlist) = goTo(playlist.id)

    fun onPlaylistBack() = goTo(null)

    private fun goTo(playlistId: Long?) {
        onClearSelection()
        _uiState.update { it.copy(openedPlaylistId = playlistId) }
    }

    /**
     * Añade lo marcado a [playlistId], desde el ⋮ o al soltarlo sobre la lista. Sin confirmación: no se pierde nada.
     * Las canciones siguen donde estaban (en las favoritas y en sus otras listas).
     */
    fun onAddSelected(playlistId: Long) {
        val state = _uiState.value
        val urls = state.visibleSongs.orEmpty().map { it.url }.filter { it in state.selectedUrls } // en el orden de la vista
        val name = state.playlists.firstOrNull { it.id == playlistId }?.name ?: return
        if (urls.isEmpty()) return
        disarm()
        _uiState.update { it.copy(selectedUrls = emptySet()) }
        viewModelScope.launch {
            val added = playlistRepository.add(urls, playlistId)
            _uiState.update { it.copy(notice = FavoritesNotice.Added(added, name)) }
        }
    }

    /**
     * Primer toque: arma la acción del ⋮ durante [DOWNLOAD_CONFIRM_MS]. Segundo a tiempo: la hace.
     * Listas marcadas: se eliminan (sus canciones siguen siendo favoritas). Canciones dentro de una lista: salen de ella.
     * Canciones en todas las favoritas: dejan de ser favoritas y salen de todas sus listas.
     */
    fun onRemoveSelectedClick() {
        val state = _uiState.value
        if (!state.isSelecting) return
        if (!state.removeArmed) {
            arm { it.copy(removeArmed = true) }
            return
        }
        disarm()
        val urls = state.selectedUrls
        val ids = state.selectedPlaylistIds
        val playlist = state.currentPlaylist
        _uiState.update { it.copy(selectedUrls = emptySet(), selectedPlaylistIds = emptySet()) }
        viewModelScope.launch {
            val notice = when {
                ids.isNotEmpty() -> {
                    playlistRepository.delete(ids)
                    FavoritesNotice.PlaylistsDeleted(ids.size)
                }
                playlist != null -> {
                    playlistRepository.removeFrom(playlist.id, urls)
                    FavoritesNotice.RemovedFromPlaylist(urls.size, playlist.name)
                }
                else -> {
                    repository.remove(urls)
                    FavoritesNotice.Removed(urls.size)
                }
            }
            _uiState.update { it.copy(notice = notice) }
        }
    }

    /** Arrastrar dentro de una lista: queda en el orden de [urls]. */
    fun onReorder(urls: List<String>) {
        val playlist = _uiState.value.currentPlaylist ?: return
        // Al momento, para que la fila no vuelva a su sitio mientras Room responde.
        _uiState.update { state ->
            val byUrl = state.playlistSongs[playlist.id].orEmpty().associateBy { it.url }
            state.copy(playlistSongs = state.playlistSongs + (playlist.id to urls.mapNotNull { byUrl[it] }))
        }
        viewModelScope.launch { playlistRepository.reorder(playlist.id, urls) }
    }

    /** "Subir" / "Bajar" de TalkBack: un puesto hacia [delta]. */
    fun onMoveBy(song: Song, delta: Int) {
        val urls = _uiState.value.visibleSongs.orEmpty().map { it.url }.toMutableList()
        val from = urls.indexOf(song.url)
        val to = from + delta
        if (from < 0 || to !in urls.indices) return
        urls.add(to, urls.removeAt(from))
        onReorder(urls)
    }

    /** Lo escrito se limpia al momento (las mismas reglas que una carpeta). Cambiarlo desarma "Crear". */
    fun onPlaylistNameChange(raw: String) {
        val name = FolderRepository.cleanFolderName(raw)
        if (name == _uiState.value.playlistName) return
        if (_uiState.value.createArmed) disarm()
        _uiState.update { it.copy(playlistName = name) }
    }

    /** Primer toque: arma "Crear". Segundo a tiempo: crea la lista. Vacío o repetido no hace nada. */
    fun onCreatePlaylistClick() {
        val state = _uiState.value
        if (!state.canCreatePlaylist) return
        if (!state.createArmed) {
            arm { it.copy(createArmed = true) }
            return
        }
        disarm()
        val name = state.playlistName.trim()
        _uiState.update { it.copy(playlistName = "") }
        viewModelScope.launch {
            if (playlistRepository.create(name)) _uiState.update { it.copy(notice = FavoritesNotice.PlaylistCreated(name)) }
        }
    }

    /** Cerrar la hoja sin crear descarta lo escrito. */
    fun onCreateMenuDismiss() {
        if (_uiState.value.createArmed) disarm()
        _uiState.update { it.copy(playlistName = "") }
    }

    fun onNoticeShown() = _uiState.update { it.copy(notice = null) }

    private fun arm(armed: (FavoritesUiState) -> FavoritesUiState) {
        disarm()
        _uiState.update(armed)
        disarmJob = viewModelScope.launch {
            delay(DOWNLOAD_CONFIRM_MS.toLong())
            disarm()
        }
    }

    private fun disarm() {
        disarmJob?.cancel()
        _uiState.update { it.copy(removeArmed = false, createArmed = false) }
    }

    private fun disarmRemove() {
        if (_uiState.value.removeArmed) disarm()
    }
}
