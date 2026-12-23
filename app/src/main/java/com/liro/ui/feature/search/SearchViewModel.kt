package com.liro.ui.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liro.data.repository.ListeningRepository
import com.liro.data.repository.SettingsRepository
import com.liro.data.repository.SongRepository
import com.liro.model.SearchFilter
import com.liro.model.Song
import com.liro.model.SongPage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Búsqueda en vivo: los resultados siguen a lo que se escribe, con una pausa para no buscar en cada letra.
 * Se muestran de [PAGE_SIZE] en [PAGE_SIZE]: primero lo que ya llegó de YouTube y, cuando se acaba, la página siguiente.
 */
@OptIn(FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val repository: SongRepository,
    listening: ListeningRepository,
    private val settings: SettingsRepository,
) : ViewModel() {

    // La query se actualiza al instante (el campo de texto la lee de aquí); la búsqueda va detrás.
    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private val retries = MutableStateFlow(0)

    /** Todo lo recibido de la búsqueda actual; se ve hasta [visible]. */
    private var buffer: List<Song> = emptyList()
    private var visible = 0
    private var next: (suspend () -> SongPage)? = null
    private var loadMoreJob: Job? = null

    init {
        viewModelScope.launch { listening.recent.collect { recent -> updateHome { it.copy(recent = recent) } } }
        viewModelScope.launch { listening.favorites.collect { favorites -> updateHome { it.copy(favorites = favorites) } } }
        viewModelScope.launch { settings.recentSearches.collect { recent -> _uiState.update { it.copy(recentSearches = recent) } } }
        viewModelScope.launch { settings.searchFilters.collect { filters -> _uiState.update { it.copy(filters = filters) } } }
        viewModelScope.launch {
            val query = _uiState.map { it.query.trim() }
                .distinctUntilChanged()
                .debounce { if (it.length < MIN_QUERY_LENGTH) 0L else DEBOUNCE_MS }
            val filters = _uiState.map { it.filters }.distinctUntilChanged()
            // collectLatest cancela la búsqueda anterior si llega otra query u otro filtro.
            combine(query, retries, filters) { q, _, f -> q to f }.collectLatest { (q, f) ->
                loadMoreJob?.cancel()
                if (q.length < MIN_QUERY_LENGTH) {
                    return@collectLatest _uiState.update { it.copy(results = SearchResults.Idle, searchedQuery = "") }
                }
                _uiState.update { it.copy(results = SearchResults.Loading, searchedQuery = q) }
                val results = try {
                    val page = repository.search(q, f)
                    buffer = page.songs
                    next = page.next
                    visible = minOf(PAGE_SIZE, buffer.size)
                    if (buffer.isEmpty()) SearchResults.Empty else success()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    SearchResults.Error
                }
                setResults(results)
            }
        }
    }

    /** Salir de la pestaña suelta la selección; lo buscado se conserva para cuando vuelvas. */
    fun onLeaveTab() = onClearSelection()

    /** Deslizar una fila a la derecha (o tocarla con algo marcado) la marca o desmarca para descargar. */
    fun onToggleSelected(song: Song) = _uiState.update {
        it.copy(selected = if (song.url in it.selected) it.selected - song.url else it.selected + (song.url to song))
    }

    /** Back, tocar fuera o tras descargar. */
    fun onClearSelection() = _uiState.update { it.copy(selected = emptyMap()) }

    fun onQueryChange(query: String) = _uiState.update { it.copy(query = query) }

    /** Se tocó un resultado o se pulsó Buscar: lo escrito pasa a las búsquedas recientes. */
    fun onSaveSearch() {
        val q = _uiState.value.query.trim()
        if (q.length >= MIN_QUERY_LENGTH) viewModelScope.launch { settings.addRecentSearch(q) }
    }

    /** Enciende o apaga un filtro; lo buscado se repite con lo elegido, que se recuerda. */
    fun onToggleFilter(filter: SearchFilter) {
        viewModelScope.launch { settings.toggleSearchFilter(filter) }
    }

    fun onRetry() = retries.update { it + 1 }

    /** Muestra [PAGE_SIZE] más: de lo ya recibido si alcanza; si no, pide la página siguiente. */
    fun onLoadMore() {
        val current = _uiState.value.results as? SearchResults.Success ?: return
        if (current.isLoadingMore) return
        if (visible < buffer.size) {
            visible = minOf(visible + PAGE_SIZE, buffer.size)
            return setResults(success())
        }
        val fetch = next ?: return
        setResults(current.copy(isLoadingMore = true, loadMoreFailed = false))
        loadMoreJob = viewModelScope.launch {
            var failed = false
            try {
                val page = fetch()
                buffer = buffer + page.songs.filter { song -> buffer.none { it.url == song.url } }
                next = page.next
                visible = minOf(visible + PAGE_SIZE, buffer.size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed = true // sin red: la lista queda como estaba y el pie ofrece Reintentar
            }
            setResults(success().copy(loadMoreFailed = failed))
        }
    }

    private fun success() = SearchResults.Success(
        songs = buffer.take(visible),
        canLoadMore = visible < buffer.size || next != null,
    )

    private fun setResults(results: SearchResults) = _uiState.update { it.copy(results = results) }

    private fun updateHome(change: (SearchHome) -> SearchHome) = _uiState.update { it.copy(home = change(it.home)) }

    private companion object {
        const val MIN_QUERY_LENGTH = 2
        const val DEBOUNCE_MS = 400L
        const val PAGE_SIZE = 10
    }
}
