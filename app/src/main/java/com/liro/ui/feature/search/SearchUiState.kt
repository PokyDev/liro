package com.liro.ui.feature.search

import com.liro.model.Chart
import com.liro.model.Song

data class SearchUiState(
    /** El campo de búsqueda ocupa el header. */
    val isSearchOpen: Boolean = false,
    val query: String = "",
    val results: SearchResults = SearchResults.Idle,
    /** Lo que se ve sin búsqueda; no depende del campo. */
    val home: SearchHome = SearchHome(),
)

sealed interface SearchResults {
    /** Sin búsqueda en curso (query vacía o demasiado corta). */
    data object Idle : SearchResults
    data object Loading : SearchResults
    /** [songs] son las visibles; el botón "Cargar más" aparece si [canLoadMore]. */
    data class Success(
        val songs: List<Song>,
        val canLoadMore: Boolean = false,
        val isLoadingMore: Boolean = false,
    ) : SearchResults
    data object Empty : SearchResults
    data object Error : SearchResults
}

/** Buscar sin búsqueda: tus últimas escuchas y el ranking mundial de la semana. null mientras Room no responde. */
data class SearchHome(
    val recent: List<Song>? = null,
    val chart: Chart? = null,
    /** Se está pidiendo el ranking a YouTube Charts. */
    val isChartLoading: Boolean = false,
) {
    val isEmpty: Boolean get() = recent.isNullOrEmpty() && (chart?.isEmpty ?: true)
}
