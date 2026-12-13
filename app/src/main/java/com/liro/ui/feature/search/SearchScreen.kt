package com.liro.ui.feature.search

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.model.Chart
import com.liro.model.Song
import com.liro.ui.components.EmptyState
import com.liro.ui.components.SongItem
import com.liro.ui.components.SongItemPlaceholder
import com.liro.ui.theme.LiroTheme

/** Cuerpo de la pestaña Buscar: sigue en vivo a lo que se escribe en el campo del header. */
@Composable
fun SearchScreen(
    state: SearchUiState,
    onRetry: () -> Unit,
    onSongClick: (Song) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
    /** Canción tocada en las secciones (recientes, top), con su sección como cola. */
    onListSongClick: (Song, List<Song>) -> Unit = { song, _ -> onSongClick(song) },
    /** Acción al final de cada fila (descargar). */
    songAction: (@Composable (Song) -> Unit)? = null,
) {
    // La clave decide cuándo hay fundido: entre estados distintos, no en cada lista nueva. Sin búsqueda, también
    // entre esqueleto, secciones y bienvenida.
    AnimatedContent(
        targetState = state,
        contentKey = { it.results::class to if (it.results == SearchResults.Idle) it.home.phase() else null },
        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
        modifier = modifier.fillMaxSize(),
        label = "searchResults",
    ) { target ->
        when (val results = target.results) {
            SearchResults.Idle -> when (target.home.phase()) {
                HomePhase.READING -> Unit // Room responde en milisegundos: sin nada que mostrar aún
                HomePhase.SECTIONS -> ListeningSections(target.home, onListSongClick, songAction = songAction)
                HomePhase.LOADING -> LoadingList()
                HomePhase.WELCOME -> EmptyState(
                    illustration = R.drawable.ic_empty_search,
                    title = stringResource(R.string.search_empty_title),
                    message = stringResource(
                        if (target.isSearchOpen) R.string.search_empty_message_typing else R.string.search_empty_message,
                    ),
                    modifier = Modifier.imePadding(), // se centra en lo que deja ver el teclado
                )
            }
            SearchResults.Loading -> LoadingList()
            is SearchResults.Success -> LazyColumn(
                modifier = Modifier.fillMaxSize().imePadding(),
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                items(results.songs, key = { it.url }) { song ->
                    SongItem(song, onClick = { onSongClick(song) }, trailing = songAction?.let { { it(song) } })
                }
                if (results.canLoadMore) {
                    item(key = "loadMore") { LoadMoreButton(results.isLoadingMore, onLoadMore) }
                }
            }
            SearchResults.Empty -> EmptyState(
                illustration = R.drawable.ic_empty_search,
                title = stringResource(R.string.search_no_results_title),
                message = stringResource(R.string.search_no_results_message, target.query.trim()),
                modifier = Modifier.imePadding(),
            )
            SearchResults.Error -> EmptyState(
                illustration = R.drawable.ic_empty_search,
                title = stringResource(R.string.search_error_title),
                message = stringResource(R.string.search_error_message),
                modifier = Modifier.imePadding(),
                action = { FilledTonalButton(onClick = onRetry) { Text(stringResource(R.string.retry)) } },
            )
        }
    }
}

private enum class HomePhase { READING, SECTIONS, LOADING, WELCOME }

/** Qué se ve sin búsqueda: primera vez sin red ni historial, la bienvenida; mientras llega el primer ranking, el esqueleto. */
private fun SearchHome.phase() = when {
    recent == null || chart == null -> HomePhase.READING
    !isEmpty -> HomePhase.SECTIONS
    isChartLoading -> HomePhase.LOADING
    else -> HomePhase.WELCOME
}

/** Pie de la lista. Mientras llega la página siguiente, el texto cede su sitio a un indicador sin cambiar el tamaño. */
@Composable
private fun LoadMoreButton(isLoading: Boolean, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
        FilledTonalButton(onClick = onClick, enabled = !isLoading) {
            Box(contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.search_load_more), Modifier.alpha(if (isLoading) 0f else 1f))
                if (isLoading) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/** Filas con la forma de los resultados, latiendo a la vez, mientras YouTube responde. */
@Composable
private fun LoadingList() {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.45f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "skeletonAlpha",
    )
    Column(Modifier.fillMaxSize().padding(vertical = 8.dp)) {
        repeat(6) { SongItemPlaceholder(alpha = { alpha }) }
    }
}

@Preview(name = "Oscuro · resultados", showSystemUi = true)
@Composable
private fun SearchScreenResultsPreview() {
    val songs = List(5) { Song("url$it", "Canción $it", "Artista $it", 200L + it, viewCount = 1_250_000L * (it + 1)) }
    LiroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            SearchScreen(SearchUiState(true, "can", SearchResults.Success(songs, canLoadMore = true)), {}, {}, {})
        }
    }
}

@Preview(name = "Claro · bienvenida (sin historial)", showSystemUi = true)
@Composable
private fun SearchScreenIdlePreview() {
    LiroTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) { SearchScreen(SearchUiState(home = SearchHome(emptyList(), Chart())), {}, {}, {}) }
    }
}
