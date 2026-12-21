package com.liro.ui.feature.favorites

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import com.liro.ui.components.Ring
import com.liro.ui.components.rememberAnimationsOff
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.model.DownloadState
import com.liro.model.Playlist
import com.liro.model.Song
import com.liro.ui.components.DragBadge
import com.liro.ui.components.DragDropBox
import com.liro.ui.components.DragDropState
import com.liro.ui.components.EmptyState
import com.liro.ui.components.LocalMiniPlayerInset
import com.liro.ui.components.PlaylistItem
import com.liro.ui.components.RefreshIndicator
import com.liro.ui.components.SelectableRow
import com.liro.ui.components.SelectedMark
import com.liro.ui.components.SongItem
import com.liro.ui.theme.LiroTheme

/** Margen horizontal: cabecera y filas alineadas, como en la Biblioteca. */
private val EdgePadding = 16.dp

/**
 * Lo que te gusta, esté descargado o no (la Biblioteca es lo que tienes en el teléfono). Arriba, fija, [FavoritesHero]
 * para escuchar y para tenerlas sin datos. Debajo, si hay alguna, la sección de listas y, tras un divisor, las favoritas
 * (la más reciente primero), cada una con su corazón y una marca pequeña si suena sin conexión.
 * Mantener pulsada una fila la marca; con algo marcado, un toque marca o desmarca, y lo que se hace con ello está en el ⋮.
 * Si tras la pulsación larga el dedo se mueve, lo marcado se arrastra: soltarlo sobre una lista lo añade (las canciones
 * siguen siendo favoritas y pueden estar en varias listas).
 * Dentro de una lista (eje compartido X, como las carpetas) el orden es suyo: arrastrar una fila la cambia de puesto y
 * las demás se apartan; al soltar se guarda.
 */
@OptIn(ExperimentalMaterial3Api::class) // PullToRefreshBox
@Composable
fun FavoritesScreen(
    state: FavoritesUiState,
    /** Estado de descarga por URL (de la Biblioteca): la marca de sin conexión y lo que falta descargar. */
    downloads: Map<String, DownloadState>,
    /** Lo descargado: sus portadas locales se ven sin red. */
    downloaded: List<Song>?,
    downloadArmed: Boolean,
    /** Reproducir [list] desde [index], en su orden. */
    onPlay: (list: List<Song>, index: Int) -> Unit,
    onMix: (List<Song>) -> Unit,
    onDownloadMissing: (List<Song>) -> Unit,
    onToggleSelected: (Song) -> Unit,
    onTogglePlaylistSelected: (Playlist) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onStartDrag: (Song) -> Unit,
    onAddSelected: (Long) -> Unit,
    onReorder: (List<String>) -> Unit,
    onMoveBy: (Song, Int) -> Unit,
    onClearSelection: () -> Unit,
    onRefresh: () -> Unit,
    onToggleHero: () -> Unit,
    modifier: Modifier = Modifier,
    drag: DragDropState = remember { DragDropState() },
    /** El corazón de la fila: la canción y si se oculta (seleccionando). */
    favorite: (@Composable (Song, hidden: Boolean) -> Unit)? = null,
) {
    val visible = state.visibleSongs ?: return // Room responde enseguida: sin parpadeo de vacío al abrir
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val local = remember(downloaded) { downloaded.orEmpty().associateBy { it.url } }
    val currentState by rememberUpdatedState(state)
    // Dónde se puede soltar (listas) y dónde está cada fila (para reordenar), en coordenadas de la raíz.
    val playlistBounds = remember { mutableStateMapOf<Long, Rect>() }
    val rowBounds = remember { mutableStateMapOf<String, Rect>() }
    // Reordenando dentro de una lista: la fila que se lleva y el orden provisional, que se guarda al soltar.
    var reordering by remember { mutableStateOf<String?>(null) }
    val order = remember { mutableStateListOf<String>() }

    val findTarget: (Offset) -> Long? = { p ->
        when {
            p !in drag.listBounds -> null
            reordering != null -> rowBounds.entries
                .firstOrNull { (_, rect) -> p.y >= rect.top && p.y < rect.bottom }
                ?.let { (url, _) -> order.indexOf(url).takeIf { it >= 0 }?.toLong() }
            else -> playlistBounds.entries.firstOrNull { (_, rect) -> p in rect }?.key
        }
    }
    // La fila que se lleva ocupa el puesto bajo el dedo: las demás se apartan (animateItem).
    LaunchedEffect(drag) {
        snapshotFlow { drag.target }.collect { target ->
            val url = reordering ?: return@collect
            val from = order.indexOf(url)
            val to = target?.toInt() ?: return@collect
            if (from >= 0 && to in order.indices && from != to) order.add(to, order.removeAt(from))
        }
    }
    val onDrop: (Long?) -> Unit = { target ->
        val url = reordering
        if (url != null) {
            reordering = null
            val before = currentState.visibleSongs.orEmpty().map { it.url }
            if (order.toList() != before) {
                onReorder(order.toList())
                onClearSelection() // se movió: era para reordenar, no para marcarla
            }
        } else if (target != null) {
            onAddSelected(target)
        }
    }

    DragDropBox(
        state = drag,
        findTarget = findTarget,
        onDrop = onDrop,
        badge = { DragBadge(count = if (reordering != null) 1 else state.selectedUrls.size, icon = R.drawable.ic_nav_favorites) },
        modifier = modifier,
    ) {
        Column(Modifier.fillMaxSize()) {
            val playlist = state.currentPlaylist
            val shown = visible.map { local[it.url] ?: it }
            AnimatedVisibility(
                visible = shown.isNotEmpty(),
                enter = fadeIn(tween(200)) + expandVertically(tween(250, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(150)) + shrinkVertically(tween(250, easing = FastOutSlowInEasing)),
            ) {
                val missing = shown.filter { downloads[it.url].let { d -> d == null || d == DownloadState.Failed } }
                val inFlight = shown.mapNotNull { song ->
                    when (val d = downloads[song.url]) {
                        DownloadState.Queued -> 0f
                        is DownloadState.Downloading -> d.progress ?: 0f
                        else -> null
                    }
                }
                FavoritesHero(
                    title = playlist?.name ?: stringResource(R.string.favorites_title),
                    covers = shown.mapNotNull { it.localArtwork ?: it.artworkUrl ?: it.thumbnailUrl }.distinct().take(4),
                    songCount = shown.size,
                    durationSeconds = shown.sumOf { it.durationSeconds.coerceAtLeast(0) },
                    offlineCount = shown.count { downloads[it.url] == DownloadState.Done },
                    missingCount = missing.size,
                    inFlightCount = inFlight.size,
                    inFlightProgress = if (inFlight.isEmpty()) 0f else inFlight.average().toFloat(),
                    downloadArmed = downloadArmed,
                    expanded = state.heroExpanded,
                    onToggle = onToggleHero,
                    onPlay = { onPlay(shown, 0) },
                    onShuffle = { onPlay(shown.shuffled(), 0) },
                    onMix = { onMix(shown) },
                    onDownloadMissing = { onDownloadMissing(missing) },
                    modifier = Modifier.padding(start = EdgePadding, end = EdgePadding, top = 8.dp),
                )
            }
            val refreshState = rememberPullToRefreshState()
            PullToRefreshBox(
                isRefreshing = state.refreshing,
                onRefresh = onRefresh,
                state = refreshState,
                indicator = { RefreshIndicator(refreshState, state.refreshing, Modifier.align(Alignment.TopCenter)) },
                modifier = Modifier.weight(1f),
            ) {
                // Entrar en una lista la trae desde la derecha; salir, todas las favoritas desde la izquierda.
                AnimatedContent(
                    targetState = playlist?.id,
                    transitionSpec = {
                        val shift = with(density) { 30.dp.roundToPx() } * if (targetState != null) 1 else -1
                        (slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { shift } + fadeIn(tween(210, 90)))
                            .togetherWith(slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { -shift } + fadeOut(tween(90)))
                    },
                    label = "favoritesPlaylist",
                    modifier = Modifier.fillMaxSize().onGloballyPositioned { drag.listBounds = it.boundsInRoot() },
                ) { playlistId ->
                    // La lista de esa vista (no la abierta): la saliente conserva la suya mientras se va.
                    val playlists = if (playlistId == null) state.playlists else emptyList()
                    val base = (if (playlistId == null) state.songs else state.playlistSongs[playlistId]).orEmpty()
                    val songs = if (reordering != null && playlistId == playlist?.id) {
                        val byUrl = base.associateBy { it.url }
                        order.mapNotNull { byUrl[it] }
                    } else {
                        base
                    }
                    val listState = rememberLazyListState()
                    if (playlistId == playlist?.id) SideEffect { drag.list = listState }
                    Crossfade(targetState = songs.isEmpty() && playlists.isEmpty(), animationSpec = tween(250), label = "favoritesEmpty") { empty ->
                        if (empty) {
                            // En una lista para que deslizar hacia abajo también actualice la vista vacía.
                            LazyColumn(Modifier.fillMaxSize()) {
                                item(key = "empty") {
                                    EmptyState(
                                        illustration = if (playlistId == null) R.drawable.ic_empty_favorites else R.drawable.ic_playlist,
                                        title = stringResource(if (playlistId == null) R.string.favorites_empty_title else R.string.playlist_empty_title),
                                        message = stringResource(if (playlistId == null) R.string.favorites_empty_message else R.string.playlist_empty_message),
                                        modifier = Modifier.fillParentMaxSize(),
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                Modifier.fillMaxSize(),
                                state = listState,
                                contentPadding = PaddingValues(top = 8.dp, bottom = 8.dp + LocalMiniPlayerInset.current),
                            ) {
                                if (playlists.isNotEmpty()) {
                                    item(key = "playlistsTitle") { SectionTitle(stringResource(R.string.favorites_playlists), Modifier.animateItem()) }
                                }
                                items(playlists, key = { playlistKey(it) }) { item ->
                                    val selected = item.id in state.selectedPlaylistIds
                                    DisposableEffect(item.id) { onDispose { playlistBounds.remove(item.id) } }
                                    SelectableRow(
                                        selected = selected,
                                        selecting = state.isSelecting,
                                        onToggle = { onTogglePlaylistSelected(item) },
                                        // Las listas se marcan para eliminarlas; no se arrastran (no se anidan).
                                        onLongPress = { if (!selected) onTogglePlaylistSelected(item) },
                                        modifier = Modifier
                                            .animateItem()
                                            .onGloballyPositioned { playlistBounds[item.id] = it.boundsInRoot() }
                                            .semantics { if (state.isSelecting) this.selected = selected },
                                    ) {
                                        PlaylistItem(
                                            playlist = item,
                                            subtitle = playlistSubtitle(item),
                                            onClick = { if (state.isSelecting) onTogglePlaylistSelected(item) else onOpenPlaylist(item) },
                                            iconOverlay = { SelectedMark(selected, colors.inverseSurface, colors.inverseOnSurface) },
                                            edgePadding = EdgePadding,
                                            highlighted = drag.target == item.id && reordering == null,
                                        )
                                    }
                                }
                                if (playlists.isNotEmpty() && songs.isNotEmpty()) {
                                    item(key = "playlistsDivider") {
                                        HorizontalDivider(
                                            modifier = Modifier.animateItem().padding(horizontal = EdgePadding, vertical = 8.dp),
                                            color = colors.outlineVariant,
                                        )
                                    }
                                }
                                itemsIndexed(songs, key = { _, it -> it.url }) { index, song ->
                                    val shownSong = local[song.url] ?: song
                                    val selected = song.url in state.selectedUrls
                                    DisposableEffect(song.url) { onDispose { rowBounds.remove(song.url) } }
                                    val moveUp = stringResource(R.string.playlist_move_up)
                                    val moveDown = stringResource(R.string.playlist_move_down)
                                    SelectableRow(
                                        selected = selected,
                                        selecting = state.isSelecting,
                                        onToggle = { onToggleSelected(song) },
                                        onLongPress = { position ->
                                            onStartDrag(song)
                                            if (playlistId != null) {
                                                order.clear()
                                                order.addAll(songs.map { it.url })
                                                reordering = song.url
                                            }
                                            drag.start(position)
                                        },
                                        dimmed = { drag.active && if (reordering != null) reordering == song.url else selected },
                                        actions = if (playlistId == null) emptyList() else listOfNotNull(
                                            CustomAccessibilityAction(moveUp) { onMoveBy(song, -1); true }.takeIf { index > 0 },
                                            CustomAccessibilityAction(moveDown) { onMoveBy(song, 1); true }.takeIf { index < songs.lastIndex },
                                        ),
                                        modifier = Modifier
                                            .animateItem()
                                            .onGloballyPositioned { rowBounds[song.url] = it.boundsInRoot() }
                                            .semantics { if (state.isSelecting) this.selected = selected },
                                    ) {
                                        SongItem(
                                            song = shownSong,
                                            onClick = {
                                                if (state.isSelecting) onToggleSelected(song) else onPlay(songs.map { local[it.url] ?: it }, index)
                                            },
                                            artworkOverlay = {
                                                DownloadMark(downloads[song.url])
                                                SelectedMark(selected, colors.primaryContainer, colors.onPrimaryContainer)
                                            },
                                            edgePadding = EdgePadding,
                                            favorite = favorite?.let { { it(song, state.isSelecting) } },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .padding(start = EdgePadding, end = EdgePadding, top = 8.dp, bottom = 4.dp)
            .semantics { heading() },
    )
}

/**
 * La descarga de la fila, en la esquina de la portada. En cola: un anillo vacío que late; bajando: el anillo se llena;
 * descargada (suena sin conexión): una ↓ en un círculo Mint (Charcoal encima) que entra creciendo. Sin descargar, nada.
 */
@Composable
private fun BoxScope.DownloadMark(state: DownloadState?) {
    val colors = MaterialTheme.colorScheme
    val look = when (state) {
        DownloadState.Done -> MarkLook.DONE
        DownloadState.Queued, is DownloadState.Downloading -> MarkLook.RUNNING
        else -> MarkLook.NONE
    }
    val progress = (state as? DownloadState.Downloading)?.progress ?: 0f
    AnimatedContent(
        targetState = look,
        transitionSpec = {
            val enter = if (targetState == MarkLook.DONE) fadeIn(tween(250)) + scaleIn(tween(250), initialScale = 0.5f) else fadeIn(tween(200))
            enter togetherWith fadeOut(tween(150))
        },
        contentAlignment = Alignment.Center,
        label = "downloadMark",
        modifier = Modifier.align(Alignment.BottomEnd).padding(3.dp).size(18.dp),
    ) { shown ->
        when (shown) {
            MarkLook.NONE -> Box(Modifier.size(18.dp))
            MarkLook.DONE -> {
                val description = stringResource(R.string.downloaded)
                Surface(
                    shape = CircleShape,
                    color = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                    modifier = Modifier.size(18.dp).semantics { contentDescription = description },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_download), null, modifier = Modifier.size(12.dp))
                    }
                }
            }
            MarkLook.RUNNING -> {
                val queued = state == DownloadState.Queued
                val description = stringResource(if (queued) R.string.favorites_queued else R.string.favorites_downloading_song)
                val shownProgress by animateFloatAsState(progress, tween(250), label = "markProgress")
                // En cola late (sin animaciones del sistema, quieto); bajando, el anillo avanza.
                val pulse = if (queued && !rememberAnimationsOff()) {
                    rememberInfiniteTransition(label = "queuedPulse").animateFloat(
                        initialValue = 0.4f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(tween(700, easing = EaseInOut), RepeatMode.Reverse),
                        label = "queuedAlpha",
                    )
                } else {
                    null
                }
                Box(
                    Modifier
                        .size(18.dp)
                        .graphicsLayer { alpha = pulse?.value ?: 1f }
                        .clip(CircleShape)
                        .background(colors.surfaceContainer.copy(alpha = 0.85f))
                        .semantics { contentDescription = description },
                    contentAlignment = Alignment.Center,
                ) {
                    Ring(shownProgress, colors.tertiary, colors.outlineVariant, Modifier.size(14.dp), strokeWidth = 2.dp)
                }
            }
        }
    }
}

private enum class MarkLook { NONE, RUNNING, DONE }

/** "12 canciones · 48 min", "Vacía". */
@Composable
private fun playlistSubtitle(playlist: Playlist): String =
    if (playlist.songCount == 0) {
        stringResource(R.string.folder_empty)
    } else {
        songsMeta(playlist.songCount, playlist.durationSeconds)
    }

@Preview(name = "Oscuro", showSystemUi = true)
@Composable
private fun FavoritesScreenPreview() {
    val songs = List(5) { Song("url$it", "Canción $it", "Artista $it", 200L + it * 30) }
    LiroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            FavoritesScreen(
                state = FavoritesUiState(
                    songs = songs,
                    playlists = listOf(Playlist(1, "Gym", 3, 640), Playlist(2, "Para el bus")),
                    selectedUrls = setOf("url1"),
                ),
                downloads = mapOf("url0" to DownloadState.Done, "url2" to DownloadState.Done),
                downloaded = null,
                downloadArmed = false,
                onPlay = { _, _ -> }, onMix = {}, onDownloadMissing = {}, onToggleSelected = {}, onTogglePlaylistSelected = {},
                onOpenPlaylist = {}, onStartDrag = {}, onAddSelected = {}, onReorder = {}, onMoveBy = { _, _ -> },
                onClearSelection = {}, onRefresh = {}, onToggleHero = {},
            )
        }
    }
}

@Preview(name = "Claro · vacío", showSystemUi = true)
@Composable
private fun FavoritesScreenEmptyPreview() {
    LiroTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            FavoritesScreen(
                state = FavoritesUiState(songs = emptyList()),
                downloads = emptyMap(), downloaded = null, downloadArmed = false,
                onPlay = { _, _ -> }, onMix = {}, onDownloadMissing = {}, onToggleSelected = {}, onTogglePlaylistSelected = {},
                onOpenPlaylist = {}, onStartDrag = {}, onAddSelected = {}, onReorder = {}, onMoveBy = { _, _ -> },
                onClearSelection = {}, onRefresh = {}, onToggleHero = {},
            )
        }
    }
}
