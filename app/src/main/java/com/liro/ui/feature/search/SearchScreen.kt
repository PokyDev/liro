package com.liro.ui.feature.search

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import kotlinx.coroutines.flow.first
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.liro.ui.components.SelectableSongRow
import com.liro.ui.components.LocalMiniPlayerInset
import com.liro.R
import com.liro.model.ListeningFavorites
import com.liro.model.Song
import androidx.compose.ui.semantics.semantics
import com.liro.ui.components.EmptyState
import com.liro.ui.components.SongListPlaceholder
import com.liro.ui.theme.LiroTheme

/**
 * Pestaña Buscar: la barra ([SearchBar]) fija arriba y, debajo, lo que sigue en vivo a lo que se escribe.
 * Deslizar una fila a la derecha la marca (o desmarca); con algo marcado, un toque también. Lo marcado se descarga
 * desde el ⋮ del header. Las filas no llevan botón de descarga.
 */
@Composable
fun SearchScreen(
    state: SearchUiState,
    onRetry: () -> Unit,
    onSongClick: (Song) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
    /** Canción tocada en las secciones (recientes, top), con su sección como cola. */
    onListSongClick: (Song, List<Song>) -> Unit = { song, _ -> onSongClick(song) },
    onToggleSelected: (Song) -> Unit = {},
    /** Botón de reproducir sin abrir el detalle: la canción, su sección como cola (null = los resultados) y si se oculta. */
    favorite: (@Composable (Song, hidden: Boolean) -> Unit)? = null,
    onQueryChange: (String) -> Unit = {},
    onSearchSubmit: () -> Unit = {},
) {
    Column(modifier.fillMaxSize()) {
    // Fija sobre los resultados: no se va con el scroll.
    SearchBar(
        query = state.query,
        lastSearch = state.lastSearch,
        completion = state.completion,
        onQueryChange = onQueryChange,
        onSearchSubmit = onSearchSubmit,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
    // La clave decide cuándo hay fundido: entre estados distintos, no en cada lista nueva. Sin búsqueda, también
    // entre esqueleto, secciones y bienvenida.
    AnimatedContent(
        targetState = state,
        contentKey = { it.results::class to if (it.results == SearchResults.Idle) it.home.phase() else null },
        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
        modifier = Modifier.fillMaxSize(),
        label = "searchResults",
    ) { target ->
        when (val results = target.results) {
            SearchResults.Idle -> when (target.home.phase()) {
                HomePhase.READING -> Unit // Room responde en milisegundos: sin nada que mostrar aún
                HomePhase.SECTIONS -> ListeningSections(target.home, onListSongClick, selected = target.selected, onToggleSelected = onToggleSelected, favorite = favorite)
                HomePhase.WELCOME -> EmptyState(
                    illustration = R.drawable.ic_empty_search,
                    title = stringResource(R.string.search_empty_title),
                    message = stringResource(R.string.search_empty_message),
                    modifier = Modifier.imePadding(), // se centra en lo que deja ver el teclado
                )
            }
            SearchResults.Loading -> SongListPlaceholder(6, Modifier.fillMaxSize().padding(vertical = 8.dp))
            is SearchResults.Success -> ResultsList(results, onLoadMore) {
                items(results.songs, key = { it.url }) { song ->
                    SelectableSongRow(
                        modifier = Modifier.animateItem(fadeInSpec = tween(300, delayMillis = 200), placementSpec = null),
                        song = song,
                        selected = song.url in target.selected,
                        selecting = target.isSelecting,
                        onToggle = { onToggleSelected(song) },
                        onClick = { onSongClick(song) },
                        favorite = favorite?.let { { hidden -> it(song, hidden) } },
                    )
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
}

private enum class HomePhase { READING, SECTIONS, WELCOME }

/** Qué se ve sin búsqueda: sin historial, la bienvenida. */
private fun SearchHome.phase() = when {
    recent == null || favorites == null -> HomePhase.READING
    !isEmpty -> HomePhase.SECTIONS
    else -> HomePhase.WELCOME
}

/**
 * Resultados con carga infinita: al acercarse al final se pide más ([onLoadMore]) y el pie muestra una barra que se va
 * llenando; al llegar, la completa y las filas nuevas entran con un fundido. Sin red, el pie ofrece Reintentar.
 */
@Composable
private fun ResultsList(results: SearchResults.Success, onLoadMore: () -> Unit, rows: LazyListScope.() -> Unit) {
    val listState = rememberLazyListState()
    // Se vuelve a armar con cada página: si la nueva aún no llena la pantalla, se pide otra.
    LaunchedEffect(listState, results.songs.size, results.canLoadMore, results.loadMoreFailed) {
        if (!results.canLoadMore || results.loadMoreFailed) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - LOAD_MORE_AHEAD
        }.first { it }
        onLoadMore()
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 8.dp + LocalMiniPlayerInset.current),
    ) {
        rows()
        if (results.canLoadMore) {
            item(key = "loadMore") { LoadMoreFooter(results.isLoadingMore, results.loadMoreFailed, onLoadMore) }
        }
    }
}

/** Filas antes del final a las que ya se pide la página siguiente. */
private const val LOAD_MORE_AHEAD = 3

/**
 * Pie de los resultados. Cargando: una píldora Mint que avanza deprisa y luego frena (sin saber cuánto falta, nunca
 * se llena sola); al llegar la página se completa y se desvanece. Si falló, Reintentar.
 */
@Composable
private fun LoadMoreFooter(isLoading: Boolean, failed: Boolean, onRetry: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) {
        if (failed) {
            TextButton(onClick = onRetry) { Text(stringResource(R.string.retry), color = MaterialTheme.colorScheme.onSurface) }
            return@Box
        }
        val progress = remember { Animatable(0f) }
        val alpha = remember { Animatable(0f) }
        LaunchedEffect(isLoading) {
            if (isLoading) {
                alpha.snapTo(1f)
                progress.snapTo(0f)
                progress.animateTo(0.9f, tween(2500, easing = LinearOutSlowInEasing))
            } else if (progress.value > 0f) {
                progress.animateTo(1f, tween(200, easing = FastOutSlowInEasing))
                alpha.animateTo(0f, tween(250))
                progress.snapTo(0f)
            }
        }
        val track = MaterialTheme.colorScheme.surfaceContainerHighest
        val fill = MaterialTheme.colorScheme.primaryContainer // Mint como relleno en los dos temas
        val description = stringResource(R.string.search_loading_more)
        Box(
            Modifier
                .size(width = 120.dp, height = 4.dp)
                .semantics {
                    if (isLoading) {
                        contentDescription = description
                        progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                    }
                }
                // Se lee al dibujar: la barra avanza sin recomponer la lista.
                .graphicsLayer { this.alpha = alpha.value }
                .drawBehind {
                    val radius = CornerRadius(size.height / 2)
                    drawRoundRect(track, cornerRadius = radius)
                    drawRoundRect(fill, size = size.copy(width = size.width * progress.value), cornerRadius = radius)
                },
        )
    }
}

@Preview(name = "Oscuro · resultados", showSystemUi = true)
@Composable
private fun SearchScreenResultsPreview() {
    val songs = List(5) { Song("url$it", "Canción $it", "Artista $it", 200L + it, viewCount = 1_250_000L * (it + 1)) }
    LiroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            SearchScreen(SearchUiState("can", SearchResults.Success(songs, canLoadMore = true)), {}, {}, {})
        }
    }
}

@Preview(name = "Claro · bienvenida (sin historial)", showSystemUi = true)
@Composable
private fun SearchScreenIdlePreview() {
    LiroTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) { SearchScreen(SearchUiState(home = SearchHome(emptyList(), ListeningFavorites())), {}, {}, {}) }
    }
}
