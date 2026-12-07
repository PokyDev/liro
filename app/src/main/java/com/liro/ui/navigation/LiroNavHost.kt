package com.liro.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liro.R
import com.liro.model.Song
import com.liro.ui.components.LiroHeader
import com.liro.ui.components.MiniPlayer
import com.liro.ui.components.SpotlightNavigationBar
import com.liro.ui.feature.home.HomeScreen
import com.liro.ui.components.DownloadControls
import com.liro.ui.feature.library.LibraryScreen
import com.liro.ui.feature.library.LibraryViewModel
import com.liro.ui.feature.player.DetailsState
import com.liro.ui.feature.player.PlayerRoute
import com.liro.ui.feature.player.PlayerViewModel
import com.liro.ui.feature.search.SearchResults
import com.liro.ui.feature.search.SearchScreen
import com.liro.ui.feature.search.SearchViewModel
import com.liro.ui.feature.settings.SettingsScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class Tab(@DrawableRes val icon: Int, @StringRes val label: Int) {
    HOME(R.drawable.ic_nav_home, R.string.tab_home),
    SEARCH(R.drawable.ic_nav_search, R.string.tab_search),
    LIBRARY(R.drawable.ic_nav_library, R.string.tab_library),
}

/**
 * Estructura de la app: header, pestañas en un pager (siempre compuestas, se cambian deslizando) y barra Spotlight.
 * Ajustes y el detalle de una canción se abren encima deslizándose desde la derecha.
 * La búsqueda vive aquí (y no dentro de su pestaña) porque su campo ocupa el header, que es común a todas.
 */
@Composable
fun LiroNavHost(
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    openPlayerRequest: Boolean = false,
    onOpenPlayerHandled: () -> Unit = {},
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(Tab.HOME.ordinal) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    // La canción que suena es la del PlayerViewModel; aquí solo se decide si se ve el detalle o el mini-player.
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    val pagerState = rememberPagerState(initialPage = selectedTab) { Tab.entries.size }

    val searchViewModel: SearchViewModel = hiltViewModel()
    val search by searchViewModel.uiState.collectAsStateWithLifecycle()
    val playerViewModel: PlayerViewModel = hiltViewModel()
    val player by playerViewModel.uiState.collectAsStateWithLifecycle()
    val libraryViewModel: LibraryViewModel = hiltViewModel()
    val library by libraryViewModel.uiState.collectAsStateWithLifecycle()
    val onSearchTab = selectedTab == Tab.SEARCH.ordinal

    val scope = rememberCoroutineScope()

    // La cola del reproductor (Anterior/Siguiente/avance automático, también desde la notificación) es la lista de
    // donde se tocó la canción: la búsqueda o la Biblioteca. Si la canción ya no está en ella, queda sola.
    var queueSource by rememberSaveable { mutableStateOf(Tab.SEARCH) }
    val results = (search.results as? SearchResults.Success)
    val searchSongs = results?.songs.orEmpty()
    val queue = if (queueSource == Tab.LIBRARY) library.songs.orEmpty() else searchSongs
    LaunchedEffect(queue, player.song?.url) { playerViewModel.syncQueue(queue) }
    // Sonando la última de la búsqueda, se cargan más resultados para que Siguiente tenga a dónde ir.
    val isLastInSearch = queueSource == Tab.SEARCH && player.song != null && searchSongs.lastOrNull()?.url == player.song?.url
    LaunchedEffect(isLastInSearch, results?.canLoadMore) {
        if (isLastInSearch && results?.canLoadMore == true) searchViewModel.onLoadMore()
    }
    // Tocar la notificación abre el detalle.
    LaunchedEffect(openPlayerRequest) {
        if (openPlayerRequest) {
            showPlayer = true
            onOpenPlayerHandled()
        }
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    // El audio se resuelve desde el toque; el detalle entra cuando el teclado ya bajó, para no animar dos cosas a la vez.
    val openSong: (Song, Tab) -> Unit = { song, source ->
        queueSource = source
        playerViewModel.load(song, if (source == Tab.LIBRARY) library.songs.orEmpty() else searchSongs)
        keyboard?.hide()
        focusManager.clearFocus()
        scope.launch {
            withTimeoutOrNull(KEYBOARD_HIDE_TIMEOUT_MS) { snapshotFlow { ime.getBottom(density) }.first { it == 0 } }
            showPlayer = true
        }
    }

    // selectedTab es la verdad; un toque nuevo cancela el desplazamiento en curso y redirige desde donde esté.
    LaunchedEffect(selectedTab) {
        if (!onSearchTab) searchViewModel.onLeaveTab()
        pagerState.animateScrollToPage(selectedTab, animationSpec = tween(350, easing = FastOutSlowInEasing))
    }
    // Convención de Material: Back desde otra pestaña vuelve a Inicio; desde Inicio sale de la app.
    // El último BackHandler registrado gana: primero lo que está más arriba en pantalla.
    BackHandler(enabled = selectedTab != Tab.HOME.ordinal && !showSettings) { selectedTab = Tab.HOME.ordinal }
    BackHandler(enabled = onSearchTab && search.isSearchOpen) { searchViewModel.onCloseSearch() }
    BackHandler(enabled = showSettings) { showSettings = false }
    // Back en el detalle lo minimiza: la música sigue en el mini-player.
    BackHandler(enabled = showPlayer) { showPlayer = false }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            // Sin systemBars (están ocultas): su inset del primer frame hacía saltar el layout al abrir.
            contentWindowInsets = WindowInsets.displayCutout.union(WindowInsets.ime),
            topBar = {
                LiroHeader(
                    darkTheme = darkTheme,
                    onSettingsClick = { showSettings = true },
                    onToggleTheme = onToggleTheme,
                    showSearchButton = onSearchTab,
                    isSearchOpen = search.isSearchOpen,
                    query = search.query,
                    onOpenSearch = searchViewModel::onOpenSearch,
                    onQueryChange = searchViewModel::onQueryChange,
                    onCloseSearch = searchViewModel::onCloseSearch,
                )
            },
            // El mini-player va en el bottomBar: el innerPadding reserva su alto y no tapa el final de las listas.
            bottomBar = {
                Column {
                    // La última canción se recuerda para que la salida tras la X no quede vacía.
                    var lastSong by remember { mutableStateOf<Song?>(null) }
                    player.song?.let { lastSong = it }
                    AnimatedVisibility(
                        visible = player.song != null && !showPlayer,
                        enter = slideInVertically { it } + fadeIn(),
                        exit = slideOutVertically { it } + fadeOut(),
                    ) {
                        lastSong?.let { song ->
                            MiniPlayer(
                                song = song,
                                isPlaying = player.isPlaying,
                                isLoading = player.isLoading && !player.isPlaying,
                                playEnabled = player.details !is DetailsState.Error,
                                levels = player.levels,
                                positionMs = player.positionMs,
                                durationMs = player.durationMs,
                                repeat = player.repeat,
                                autoNext = player.autoNext,
                                hasPrevious = player.hasPrevious,
                                hasNext = player.hasNext,
                                canAutoNext = player.canAutoNext,
                                onExpand = { showPlayer = true },
                                onPlayPause = playerViewModel::onPlayPause,
                                onSeek = playerViewModel::onSeek,
                                onPrevious = playerViewModel::onPrevious,
                                onNext = playerViewModel::onNext,
                                onToggleRepeat = playerViewModel::onToggleRepeat,
                                onToggleAutoNext = playerViewModel::onToggleAutoNext,
                                onClose = playerViewModel::onClose,
                            )
                        }
                    }
                    SpotlightNavigationBar(
                        icons = Tab.entries.map { it.icon },
                        labels = Tab.entries.map { stringResource(it.label) },
                        selectedIndex = selectedTab,
                        onSelect = { selectedTab = it },
                    )
                }
            },
        ) { innerPadding ->
            HorizontalPager(
                state = pagerState,
                // Lo ya reservado por la barra no se vuelve a sumar cuando una pantalla pide imePadding.
                modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding),
                userScrollEnabled = false,
                beyondViewportPageCount = Tab.entries.size - 1,
            ) { page ->
                when (Tab.entries[page]) {
                    Tab.HOME -> HomeScreen()
                    Tab.SEARCH -> SearchScreen(
                        state = search,
                        onRetry = searchViewModel::onRetry,
                        onSongClick = { openSong(it, Tab.SEARCH) },
                        onLoadMore = searchViewModel::onLoadMore,
                        songAction = { song ->
                            DownloadControls(
                                state = library.downloads[song.url],
                                armed = library.armedUrl == song.url,
                                onDownloadClick = { libraryViewModel.onDownloadClick(song) },
                                onCancelClick = { libraryViewModel.onCancelDownload(song) },
                            )
                        },
                    )
                    Tab.LIBRARY -> LibraryScreen(
                        state = library,
                        onSongClick = { openSong(it, Tab.LIBRARY) },
                        onDeleteClick = libraryViewModel::onDeleteClick,
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = showSettings,
            enter = slideInHorizontally { it },
            exit = slideOutHorizontally { it },
        ) {
            SettingsScreen(onBack = { showSettings = false })
        }
        AnimatedVisibility(
            visible = showPlayer && player.song != null,
            enter = slideInHorizontally { it },
            exit = slideOutHorizontally { it },
        ) {
            PlayerRoute(
                viewModel = playerViewModel,
                darkTheme = darkTheme,
                onBack = { showPlayer = false },
                onToggleTheme = onToggleTheme,
                downloadState = player.song?.let { library.downloads[it.url] },
                downloadArmed = player.song != null && library.armedUrl == player.song?.url,
                onDownloadClick = { player.song?.let(libraryViewModel::onDownloadClick) },
                onCancelDownload = { player.song?.let(libraryViewModel::onCancelDownload) },
            )
        }
    }
}

private const val KEYBOARD_HIDE_TIMEOUT_MS = 500L
