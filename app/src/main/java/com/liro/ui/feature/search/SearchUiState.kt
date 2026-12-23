package com.liro.ui.feature.search

import com.liro.model.ListeningFavorites
import com.liro.model.SearchFilter
import com.liro.model.Song

data class SearchUiState(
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
    /** Qué muestran los resultados: música, videos o los dos. Nunca vacío. */
    val filters: Set<SearchFilter> = SearchFilter.Default,
) {
    val isSelecting: Boolean get() = selected.isNotEmpty()

    /** Pista del campo vacío: la búsqueda más reciente. */
    val lastSearch: String? get() = recentSearches.firstOrNull()

    /** Lo que completa lo escrito: la reciente más nueva que empieza igual y es más larga. null si no hay. */
    val completion: String?
        get() = query.takeIf { it.isNotBlank() }?.let { q ->
            recentSearches.firstOrNull { it.length > q.length && it.startsWith(q, ignoreCase = true) }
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
