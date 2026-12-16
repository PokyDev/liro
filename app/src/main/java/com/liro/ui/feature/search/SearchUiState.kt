package com.liro.ui.feature.search

import com.liro.model.ListeningFavorites
import com.liro.model.Song

data class SearchUiState(
    /** El campo de búsqueda ocupa el header. */
    val isSearchOpen: Boolean = false,
    val query: String = "",
    val results: SearchResults = SearchResults.Idle,
    /** Lo que se ve sin búsqueda; no depende del campo. */
    val home: SearchHome = SearchHome(),
    /**
     * Canciones marcadas para descargar, por URL y en el orden en que se marcaron. Sobreviven a cambiar la búsqueda:
     * se pueden juntar de varias.
     */
    val selected: Map<String, Song> = emptyMap(),
    /** Búsquedas guardadas, la más nueva primero. */
    val recentSearches: List<String> = emptyList(),
    /** La query con la que se lanzó la última búsqueda en vivo ("" si no hay ninguna). */
    val searchedQuery: String = "",
) {
    val isSelecting: Boolean get() = selected.isNotEmpty()

    /** Recientes que contienen lo escrito, mientras se escribe: al lanzarse la búsqueda en vivo se van. */
    val suggestions: List<String>
        get() {
            val q = query.trim()
            if (!isSearchOpen || q.isEmpty() || q == searchedQuery) return emptyList()
            return recentSearches
                .filter { it.contains(q, ignoreCase = true) && !it.equals(q, ignoreCase = true) }
                .take(MAX_SUGGESTIONS)
        }

    private companion object {
        const val MAX_SUGGESTIONS = 5
    }
}

sealed interface SearchResults {
    /** Sin búsqueda en curso (query vacía o demasiado corta). */
    data object Idle : SearchResults
    data object Loading : SearchResults
    /**
     * [songs] son las visibles; si [canLoadMore], llegar al final carga más. [loadMoreFailed]: la última página no llegó
     * (sin red) y no se vuelve a pedir sola: el pie ofrece Reintentar.
     */
    data class Success(
        val songs: List<Song>,
        val canLoadMore: Boolean = false,
        val isLoadingMore: Boolean = false,
        val loadMoreFailed: Boolean = false,
    ) : SearchResults
    data object Empty : SearchResults
    data object Error : SearchResults
}

/** Buscar sin búsqueda: tus últimas escuchas, lo que más escuchas y tus artistas. null mientras Room no responde. */
data class SearchHome(
    val recent: List<Song>? = null,
    val favorites: ListeningFavorites? = null,
) {
    val isEmpty: Boolean get() = recent.isNullOrEmpty() && (favorites?.isEmpty ?: true)
}
