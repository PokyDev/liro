package com.liro.ui.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liro.data.repository.ChartRepository
import com.liro.data.repository.ListeningRepository
import com.liro.data.repository.SongRepository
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
    private val charts: ChartRepository,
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
        viewModelScope.launch { charts.chart.collect { chart -> updateHome { it.copy(chart = chart) } } }
        refreshChart()
        viewModelScope.launch {
            val query = _uiState.map { it.query.trim() }
                .distinctUntilChanged()
                .debounce { if (it.length < MIN_QUERY_LENGTH) 0L else DEBOUNCE_MS }
            // collectLatest cancela la búsqueda anterior si llega otra query.
            combine(query, retries) { q, _ -> q }.collectLatest { q ->
                loadMoreJob?.cancel()
                if (q.length < MIN_QUERY_LENGTH) return@collectLatest setResults(SearchResults.Idle)
                setResults(SearchResults.Loading)
                val results = try {
                    val page = repository.search(q)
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

    fun onOpenSearch() = _uiState.update { it.copy(isSearchOpen = true) }

    /** La X: todo vuelve a como estaba al entrar. */
    fun onCloseSearch() {
        loadMoreJob?.cancel()
        _uiState.update { SearchUiState(home = it.home) }
    }

    /** Salir de la pestaña recoge el campo, pero conserva lo buscado para cuando vuelvas. */
    fun onLeaveTab() = _uiState.update { it.copy(isSearchOpen = false) }

    fun onQueryChange(query: String) = _uiState.update { it.copy(query = query) }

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
        setResults(current.copy(isLoadingMore = true))
        loadMoreJob = viewModelScope.launch {
            try {
                val page = fetch()
                buffer = buffer + page.songs.filter { song -> buffer.none { it.url == song.url } }
                next = page.next
                visible = minOf(visible + PAGE_SIZE, buffer.size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Sin red: la lista queda como estaba y el botón vuelve para reintentar.
            }
            setResults(success())
        }
    }

    private fun success() =SearchResults.Success(
        songs = buffer.take(visible),
        canLoadMore = visible < buffer.size || next != null,
    )

    private fun setResults(results: SearchResults) = _uiState.update { it.copy(results = results) }

    private fun updateHome(change: (SearchHome) -> SearchHome) = _uiState.update { it.copy(home = change(it.home)) }

    /** Una vez por apertura de la app (el ViewModel vive con la Activity). Sin red, queda el ranking guardado. */
    private fun refreshChart() = viewModelScope.launch {
        updateHome { it.copy(isChartLoading = true) }
        try {
            charts.refresh()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e.printStackTrace() // en logcat (System.err): si YouTube cambia algo, aquí se ve por qué
        }
        updateHome { it.copy(isChartLoading = false) }
    }

    private companion object {
        const val MIN_QUERY_LENGTH = 2
        const val DEBOUNCE_MS = 400L
        const val PAGE_SIZE = 10
    }
}
