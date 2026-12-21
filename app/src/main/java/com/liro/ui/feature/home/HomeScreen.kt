package com.liro.ui.feature.home

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.model.CommunityPlaylist
import com.liro.model.HomeSection
import com.liro.model.ListenedMix
import com.liro.model.Song
import com.liro.ui.components.EmptyState
import com.liro.ui.components.PlayButton
import com.liro.ui.components.LocalMiniPlayerInset
import com.liro.ui.components.RefreshIndicator
import com.liro.ui.theme.LiroTheme

/**
 * Inicio: las secciones en el orden de [HomeUiState.order], cada una con esqueleto mientras llega y aviso si falla.
 * Deslizar hacia abajo la vuelve a armar (otras canciones, otro orden), con la flor de Liro como indicador.
 */
@OptIn(ExperimentalMaterial3Api::class) // PullToRefreshBox
@Composable
fun HomeScreen(
    state: HomeUiState,
    /** La sección, su lista y la posición tocada (0 con ▶). */
    onPlay: (HomeSection, List<Song>, Int) -> Unit,
    onToggleSelected: (Song) -> Unit,
    onRetry: (HomeSection) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    /** El corazón de favoritas de las filas; recibe si se oculta (seleccionando). */
    favorite: (@Composable (Song, hidden: Boolean) -> Unit)? = null,
) {
    val refreshState = rememberPullToRefreshState()
    // Todos los esqueletos laten a la vez.
    val skeleton = rememberInfiniteTransition(label = "homeSkeleton")
        .animateFloat(1f, 0.45f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "homeSkeletonAlpha")
    val alpha = { skeleton.value }
    PullToRefreshBox(
        isRefreshing = state.refreshing,
        onRefresh = onRefresh,
        state = refreshState,
        indicator = { RefreshIndicator(refreshState, state.refreshing, Modifier.align(Alignment.TopCenter)) },
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp + LocalMiniPlayerInset.current),
        ) {
            if (state.offline) {
                // En la lista: deslizar hacia abajo también reintenta.
                item(key = "offline") {
                    EmptyState(
                        illustration = R.drawable.ic_empty_home,
                        title = stringResource(R.string.home_offline_title),
                        message = stringResource(R.string.home_offline_message),
                        modifier = Modifier.fillParentMaxSize().animateItem(),
                        action = { FilledTonalButton(onClick = onRefresh) { Text(stringResource(R.string.retry)) } },
                    )
                }
                return@LazyColumn
            }
            state.order.forEach { section ->
                val actions = SongRowActions(state.selected, onToggleSelected, favorite) { list, index -> onPlay(section, list, index) }
                when (section) {
                    HomeSection.FOR_YOU -> forYou(state.forYou, actions, alpha) { onRetry(section) }
                    HomeSection.COMMUNITY -> community(state.community, actions, alpha) { onRetry(section) }
                    HomeSection.MIXES -> mixes(state.mixes, actions, alpha) { onRetry(section) }
                }
            }
        }
    }
}

private fun LazyListScope.forYou(
    state: SectionState<List<Song>>,
    actions: SongRowActions,
    alpha: () -> Float,
    onRetry: () -> Unit,
) = item(key = HomeSection.FOR_YOU) {
    val title = stringResource(R.string.home_for_you)
    Column(Modifier.animateItem()) {
        SectionHeader(
            title = title,
            subtitle = stringResource(R.string.home_for_you_subtitle),
            action = (state as? SectionState.Ready)?.let { ready -> { PlayButton(title) { actions.onPlay(ready.data, 0) } } },
        )
        when (state) {
            SectionState.Loading -> SongCarouselPlaceholder(alpha)
            SectionState.Error -> SectionError(onRetry)
            // Con otras canciones (al recargar), vuelve a la primera página.
            is SectionState.Ready -> key(state.data) { SongCarousel(state.data, CarouselStyle.Dots, actions) }
        }
    }
}

private fun LazyListScope.community(
    state: SectionState<List<CommunityPlaylist>>,
    actions: SongRowActions,
    alpha: () -> Float,
    onRetry: () -> Unit,
) = item(key = HomeSection.COMMUNITY) {
    Column(Modifier.animateItem()) {
        SectionHeader(
            title = stringResource(R.string.home_community),
            subtitle = stringResource(R.string.home_community_subtitle),
        )
        when (state) {
            SectionState.Loading -> PlaylistCardPlaceholder(alpha)
            SectionState.Error -> SectionError(onRetry)
            is SectionState.Ready -> key(state.data) { CommunityCarousel(state.data, actions) }
        }
    }
}

private fun LazyListScope.mixes(
    state: SectionState<ListenedMix>,
    actions: SongRowActions,
    alpha: () -> Float,
    onRetry: () -> Unit,
) {
    // Sin historial no hay de dónde armarlo: la sección no se muestra.
    if (state is SectionState.Ready && state.data.songs.isEmpty()) return
    item(key = HomeSection.MIXES) {
        val title = stringResource(R.string.home_mixes)
        Column(Modifier.animateItem()) {
            SectionHeader(
                title = title,
                subtitle = null,
                icon = R.drawable.ic_history,
                action = (state as? SectionState.Ready)?.let { ready -> { PlayButton(title) { actions.onPlay(ready.data.songs, 0) } } },
            )
            when (state) {
                SectionState.Loading -> SongCarouselPlaceholder(alpha)
                SectionState.Error -> SectionError(onRetry)
                is SectionState.Ready -> key(state.data) {
                    SongCarousel(state.data.songs, CarouselStyle.Card, actions, plays = state.data.plays)
                }
            }
        }
    }
}

private val previewSongs = List(20) { Song("s$it", "Canción del momento ${it + 1}", "Artista ${it % 5}", 185L + it) }

private val previewState = HomeUiState(
    forYou = SectionState.Ready(previewSongs),
    community = SectionState.Ready(
        List(3) { CommunityPlaylist("p$it", "Reggaetón para entrenar sin parar", "Laura M.", 48, previewSongs.take(12)) },
    ),
    mixes = SectionState.Ready(ListenedMix(previewSongs.reversed(), mapOf("s19" to 7, "s17" to 3))),
)

@Composable
private fun HomePreview(darkTheme: Boolean, state: HomeUiState) {
    LiroTheme(darkTheme = darkTheme) {
        Surface(color = MaterialTheme.colorScheme.background) { HomeScreen(state, { _, _, _ -> }, {}, {}, {}) }
    }
}

@Preview(name = "Oscuro", showSystemUi = true)
@Composable
private fun HomeScreenDarkPreview() = HomePreview(darkTheme = true, state = previewState)

@Preview(name = "Claro", showSystemUi = true)
@Composable
private fun HomeScreenLightPreview() = HomePreview(darkTheme = false, state = previewState)

@Preview(name = "Cargando", showSystemUi = true)
@Composable
private fun HomeScreenLoadingPreview() = HomePreview(darkTheme = true, state = HomeUiState())
