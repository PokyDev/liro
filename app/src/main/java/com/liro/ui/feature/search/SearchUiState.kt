package com.liro.ui.feature.search

import com.liro.model.Song

data class SearchUiState(
    /** El campo de búsqueda ocupa el header. */
    val isSearchOpen: Boolean = false,
    val query: String = "",
    val results: SearchResults = SearchResults.Idle,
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
