package com.liro.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.sign
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liro.R
import com.liro.model.Folder
import com.liro.model.Song
import com.liro.ui.components.DismissOnTapState
import com.liro.ui.components.LiroHeader
import com.liro.ui.components.LocalDismissOnTap
import com.liro.ui.components.dismissOnTap
import com.liro.ui.components.FloatingMiniPlayer
import com.liro.ui.components.MiniPlayerSpace
import com.liro.ui.components.MiniPlayer
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.layout.onSizeChanged
import com.liro.ui.components.SpotlightNavigationBar
import com.liro.ui.components.SuccessSheet
import com.liro.ui.components.highlighted
import com.liro.ui.components.SuccessKind
import com.liro.ui.components.CreateFolderButton
import com.liro.ui.feature.home.HomeScreen
import com.liro.ui.components.DownloadControls
import com.liro.ui.feature.library.LibraryDragState
import com.liro.ui.feature.library.LibraryNotice
import com.liro.ui.feature.library.LibraryScreen
import com.liro.ui.feature.library.LibraryViewModel
import com.liro.ui.feature.player.DetailsState
import com.liro.ui.feature.player.PlayerRoute
import com.liro.ui.feature.player.PlayerUiState
import com.liro.ui.feature.player.PlayerViewModel
import com.liro.ui.feature.search.SearchResults
import com.liro.ui.feature.search.SearchScreen
import com.liro.ui.feature.search.SearchViewModel
import com.liro.ui.feature.settings.SettingsRoute
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class Tab(@DrawableRes val icon: Int, @StringRes val label: Int) {
    HOME(R.drawable.ic_nav_home, R.string.tab_home),
    SEARCH(R.drawable.ic_nav_search, R.string.tab_search),
    LIBRARY(R.drawable.ic_nav_library, R.string.tab_library),
}

/**
 * Estructura de la app: header, pestañas (siempre compuestas, se cambian con un desplazamiento corto y fundido) y barra Spotlight.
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

    val searchViewModel: SearchViewModel = hiltViewModel()
    val search by searchViewModel.uiState.collectAsStateWithLifecycle()
    val playerViewModel: PlayerViewModel = hiltViewModel()
    // Sin `by`: el estado cambia con cada búfer de audio (ondas) y cada 200 ms (posición). Leerlo aquí recompondría
    // toda la pantalla, pestañas incluidas, decenas de veces por segundo; solo el mini-player lo lee entero.
    val playerState = playerViewModel.uiState.collectAsStateWithLifecycle()
    val playingSong by remember { derivedStateOf { playerState.value.song } }
    val hasSong by remember { derivedStateOf { playerState.value.song != null } }
    val libraryViewModel: LibraryViewModel = hiltViewModel()
    val libraryState = libraryViewModel.uiState.collectAsStateWithLifecycle()
    val library by libraryState
    // Aquí y no en la Biblioteca: la ← del header también es un sitio donde soltar lo que se arrastra.
    val libraryDrag = remember { LibraryDragState() }
    val onSearchTab = selectedTab == Tab.SEARCH.ordinal

    val scope = rememberCoroutineScope()

    // La cola del reproductor (Anterior/Siguiente/avance automático, también desde la notificación) es la lista de
    // donde se tocó la canción: la búsqueda o la Biblioteca. Si la canción ya no está en ella, queda sola.
    var queueSource by rememberSaveable { mutableStateOf(Tab.SEARCH) }
    // En la Biblioteca, la carpeta de donde se tocó: navegar a otra no cambia la cola.
    var queueFolderId by rememberSaveable { mutableLongStateOf(Folder.ROOT) }
    val results = (search.results as? SearchResults.Success)
    val searchSongs = results?.songs.orEmpty()
    // Las secciones de Buscar (recientes, top) dan una cola fija: "Escuchadas últimamente" se reordena mientras suena.
    var pinnedQueue by remember { mutableStateOf<List<Song>?>(null) }
    // Recordada: el progreso de una descarga recompone esto 4 veces por segundo y filtrar la Biblioteca no hace falta.
    val libraryQueue = remember(library.songs, library.locations, queueFolderId) { library.songsIn(queueFolderId) }
    val queue = pinnedQueue ?: if (queueSource == Tab.LIBRARY) libraryQueue else searchSongs
    // La canción se lee dentro de los efectos (snapshotFlow), no al componer: si no, cada cambio de canción recompondría
    // toda la pantalla, pestañas ocultas incluidas, justo en el primer frame de la transición del detalle.
    LaunchedEffect(queue) { snapshotFlow { playingSong?.url }.collect { playerViewModel.syncQueue(queue) } }
    // Sonando la última de la búsqueda, se cargan más resultados para que Siguiente tenga a dónde ir.
    LaunchedEffect(queueSource, searchSongs, results?.canLoadMore) {
        snapshotFlow { queueSource == Tab.SEARCH && playingSong != null && searchSongs.lastOrNull()?.url == playingSong?.url }
            .collect { isLastInSearch -> if (isLastInSearch && results?.canLoadMore == true) searchViewModel.onLoadMore() }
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
    // [list]: la sección de donde se tocó, si no es la lista viva de resultados o de la Biblioteca.
    val openSong: (Song, Tab, List<Song>?) -> Unit = { song, source, list ->
        queueSource = source
        pinnedQueue = list
        if (source == Tab.LIBRARY) queueFolderId = library.currentFolderId
        playerViewModel.load(
            song,
            list ?: if (source == Tab.LIBRARY) library.songsIn(library.currentFolderId) else searchSongs,
        )
        keyboard?.hide()
        focusManager.clearFocus()
        scope.launch {
            withTimeoutOrNull(KEYBOARD_HIDE_TIMEOUT_MS) { snapshotFlow { ime.getBottom(density) }.first { it == 0 } }
            // Y con la canción ya puesta: el detalle (siempre compuesto) la pinta oculto y luego solo se desliza.
            withTimeoutOrNull(SONG_LOAD_TIMEOUT_MS) { snapshotFlow { playingSong?.url }.first { it == song.url } }
            showPlayer = true
        }
    }

    // Al salir de Buscar se cierra su campo (lo buscado se conserva); al salir de Biblioteca, su selección.
    LaunchedEffect(selectedTab) {
        if (!onSearchTab) searchViewModel.onLeaveTab()
        if (selectedTab != Tab.LIBRARY.ordinal) libraryViewModel.onClearSelection()
    }
    // Convención de Material: Back desde otra pestaña vuelve a Inicio; desde Inicio sale de la app.
    // El último BackHandler registrado gana: primero lo que está más arriba en pantalla.
    BackHandler(enabled = selectedTab != Tab.HOME.ordinal && !showSettings) { selectedTab = Tab.HOME.ordinal }
    // Dentro de una carpeta, Back sube un nivel (antes que volver a Inicio; después de soltar la selección).
    BackHandler(enabled = selectedTab == Tab.LIBRARY.ordinal && library.currentFolderId != Folder.ROOT && !showSettings) {
        libraryViewModel.onFolderBack()
    }
    BackHandler(enabled = onSearchTab && search.isSearchOpen) { searchViewModel.onCloseSearch() }
    BackHandler(enabled = (library.isSelecting || library.revealedKey != null) && !showSettings) { libraryViewModel.onClearSelection() }
    BackHandler(enabled = showSettings) { showSettings = false }
    // Back en el detalle lo minimiza: la música sigue en el mini-player.
    BackHandler(enabled = showPlayer) { showPlayer = false }

    val dismissOnTap = remember { DismissOnTapState() }
    // Derivado: leer playerState aquí recompondría todo el NavHost con cada frame de las ondas.
    val miniPlayerLayout by remember { derivedStateOf { playerState.value.miniPlayer } }
    val miniPlayerSpace = remember { MiniPlayerSpace() }
    var headerHeight by remember { mutableIntStateOf(0) }
    var navBarHeight by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalDismissOnTap provides dismissOnTap) {
        Scaffold(
            // Con canciones marcadas o un 🗑 abierto, tocar fuera solo los cierra (como Back).
            modifier = Modifier.dismissOnTap(
                state = dismissOnTap,
                enabled = selectedTab == Tab.LIBRARY.ordinal && (library.isSelecting || library.revealedKey != null) &&
                    !showSettings && !showPlayer,
            ) {
                dismissOnTap.fadeHide = library.revealedKey != null
                libraryViewModel.onClearSelection()
            },
            contentWindowInsets = WindowInsets.safeDrawing,
            // Con fondo: el contenido que la tarjeta empuja hacia arriba pasa por detrás del header.
            topBar = {
                Column(Modifier.background(MaterialTheme.colorScheme.background)) {
                    LiroHeader(
                        modifier = Modifier.onSizeChanged { headerHeight = it.height },
                        darkTheme = darkTheme,
                        onSettingsClick = { showSettings = true },
                        onToggleTheme = onToggleTheme,
                        showSearchButton = onSearchTab,
                        isSearchOpen = search.isSearchOpen,
                        query = search.query,
                        onOpenSearch = searchViewModel::onOpenSearch,
                        onQueryChange = searchViewModel::onQueryChange,
                        onCloseSearch = searchViewModel::onCloseSearch,
                        showSelectionMenu = selectedTab == Tab.LIBRARY.ordinal && library.isSelecting,
                        deleteArmed = library.deleteArmed,
                        onDeleteSelected = libraryViewModel::onDeleteSelectedClick,
                        moveTargets = library.moveTargets,
                        onMoveTo = libraryViewModel::onMoveSelected,
                        folderTitle = library.currentFolder?.name?.takeIf { selectedTab == Tab.LIBRARY.ordinal },
                        onFolderBack = libraryViewModel::onFolderBack,
                        folderBackModifier = Modifier.onGloballyPositioned { libraryDrag.backBounds = it.boundsInRoot() },
                        folderBackProgress = { libraryDrag.backProgress.value },
                        showCreateFolder = selectedTab == Tab.LIBRARY.ordinal,
                        createFolderMenu = {
                            CreateFolderButton(
                                name = library.folderName,
                                nameTaken = library.folderNameTaken,
                                canCreate = library.canCreateFolder,
                                armed = library.createArmed,
                                onNameChange = libraryViewModel::onFolderNameChange,
                                onCreateClick = libraryViewModel::onCreateFolderClick,
                                onDismiss = libraryViewModel::onCreateMenuDismiss,
                            )
                        },
                    )
                }
            },
            // El mini-player flota sobre el contenido (FloatingMiniPlayer); esté arriba o abajo, la barra reserva su hueco con un
            // espacio transparente para que el innerPadding no deje el final de las listas debajo de él.
            bottomBar = {
                Column {
                    Spacer(Modifier.height(with(LocalDensity.current) { miniPlayerSpace.reserved.toDp() }))
                    SpotlightNavigationBar(
                        modifier = Modifier.onSizeChanged { navBarHeight = it.height },
                        icons = Tab.entries.map { it.icon },
                        labels = Tab.entries.map { stringResource(it.label) },
                        selectedIndex = selectedTab,
                        onSelect = { selectedTab = it },
                    )
                }
            },
        ) { innerPadding ->
            SharedAxisTabs(
                selected = selectedTab,
                // Lo ya reservado por la barra no se vuelve a sumar cuando una pantalla pide imePadding.
                // Anclado arriba, el contenido baja ese hueco en su capa: cambiar de anclaje no lo vuelve a medir.
                modifier = Modifier
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .graphicsLayer { translationY = miniPlayerSpace.contentOffset },
            ) { page ->
                when (Tab.entries[page]) {
                    Tab.HOME -> HomeScreen()
                    Tab.SEARCH -> SearchScreen(
                        state = search,
                        onRetry = searchViewModel::onRetry,
                        onSongClick = { openSong(it, Tab.SEARCH, null) },
                        onListSongClick = { song, list -> openSong(song, Tab.SEARCH, list) },
                        onLoadMore = searchViewModel::onLoadMore,
                        // Lee el estado de la Biblioteca por fila: el progreso de una descarga recompone solo su botón,
                        // no la lista entera.
                        songAction = { song ->
                            val download by remember(song.url) { derivedStateOf { libraryState.value.downloads[song.url] } }
                            val armed by remember(song.url) { derivedStateOf { libraryState.value.armedUrl == song.url } }
                            DownloadControls(
                                state = download,
                                armed = armed,
                                onDownloadClick = { libraryViewModel.onDownloadClick(song) },
                                onCancelClick = { libraryViewModel.onCancelDownload(song) },
                            )
                        },
                    )
                    Tab.LIBRARY -> LibraryScreen(
                        state = library,
                        onSongClick = { openSong(it, Tab.LIBRARY, null) },
                        onToggleSelected = libraryViewModel::onToggleSelected,
                        onToggleFolderSelected = libraryViewModel::onToggleFolderSelected,
                        onRevealDelete = libraryViewModel::onRevealDelete,
                        onHideDelete = libraryViewModel::onHideDelete,
                        onDeleteOneClick = libraryViewModel::onDeleteOneClick,
                        onDeleteFolderClick = libraryViewModel::onDeleteFolderClick,
                        onToggleStorage = libraryViewModel::onToggleStorage,
                        onOpenFolder = libraryViewModel::onOpenFolder,
                        onStartDrag = libraryViewModel::onStartDrag,
                        onStartFolderDrag = libraryViewModel::onStartDrag,
                        onMoveSelected = libraryViewModel::onMoveSelected,
                        onDragUp = libraryViewModel::onDragUp,
                        onRefresh = libraryViewModel::onRefresh,
                        drag = libraryDrag,
                    )
                }
            }
            // Sobre las pestañas y justo encima del mini-player o la barra: sube desde detrás de ellos.
            // Anclado arriba, baja con el contenido hasta la barra.
            Box(
                Modifier.fillMaxSize().padding(innerPadding).graphicsLayer { translationY = miniPlayerSpace.contentOffset },
                contentAlignment = Alignment.BottomCenter,
            ) {
                val notice = library.notice
                SuccessSheet(
                    message = when (notice) {
                        is LibraryNotice.SongsDeleted -> AnnotatedString(pluralStringResource(R.plurals.songs_deleted, notice.count, notice.count))
                        is LibraryNotice.FoldersDeleted -> AnnotatedString(pluralStringResource(R.plurals.folders_deleted, notice.count, notice.count))
                        // Sin comillas: el nombre se distingue por el color del acento. Se parte la plantilla (no se busca
                        // el nombre en el texto) para que una carpeta llamada "Carpeta" se resalte en su sitio.
                        is LibraryNotice.FolderCreated -> {
                            highlighted(stringResource(R.string.folder_created, "\u0000"), notice.name)
                        }
                        is LibraryNotice.Moved -> {
                            val name = notice.folderName ?: stringResource(R.string.library_root)
                            val template = pluralStringResource(
                                if (notice.folders) R.plurals.folders_moved else R.plurals.songs_moved,
                                notice.count,
                                notice.count,
                                "\u0000",
                            )
                            highlighted(template, name)
                        }
                        null -> null
                    },
                    kind = if (notice is LibraryNotice.FolderCreated || notice is LibraryNotice.Moved) SuccessKind.Folder else SuccessKind.Deleted,
                    onDismiss = libraryViewModel::onNoticeShown,
                )
            }
            // Después del aviso: como antes, este sube por detrás del mini-player. Dentro del contenido para seguir bajo
            // dismissOnTap; el hueco anclado de la barra es transparente y deja pasar los toques.
            miniPlayerLayout?.let { layout ->
                // La última canción se recuerda para que la salida tras la X no quede vacía.
                var lastSong by remember { mutableStateOf<Song?>(null) }
                playingSong?.let { lastSong = it }
                // Con el detalle abierto el mini-player solo se oculta en su capa y conserva su hueco: si lo soltara,
                // la lista de debajo se volvería a medir (~40 ms) al abrir y al cerrar el detalle.
                val hidden = animateFloatAsState(if (showPlayer) 1f else 0f, label = "miniPlayerHidden")
                // Ondas y posición cambian decenas de veces por segundo: solo las leen las ondas y la barra (lambdas). El resto
                // del estado, que cambia poco, se congela mientras el detalle lo tapa.
                val shown = remember { arrayOf(PlayerUiState()) }
                val controls by remember { derivedStateOf { playerState.value.copy(levels = emptyList(), positionMs = 0) } }
                FloatingMiniPlayer(
                    visible = hasSong,
                    layout = layout,
                    space = miniPlayerSpace,
                    onMoved = playerViewModel::onMiniPlayerMoved,
                    // Bajo el header y no bajo innerPadding: el hueco que reserva arriba no debe moverle el área.
                    // headerHeight no incluye la barra de estado (HeaderBar la añade antes de su modifier).
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                        .padding(
                            top = with(LocalDensity.current) { headerHeight.toDp() },
                            bottom = with(LocalDensity.current) { navBarHeight.toDp() },
                        ),
                ) {
                    if (!showPlayer) shown[0] = controls
                    val player = shown[0]
                    lastSong?.let { song ->
                        MiniPlayer(
                            modifier = Modifier.graphicsLayer {
                                alpha = 1f - hidden.value
                                translationY = size.height * hidden.value
                            },
                            song = song,
                            isPlaying = player.isPlaying,
                            isLoading = player.isLoading && !player.isPlaying,
                            playEnabled = player.details !is DetailsState.Error,
                            // Vacías bajo el detalle: las ondas se detienen.
                            levels = { if (showPlayer) emptyList() else playerState.value.levels },
                            positionMs = { playerState.value.positionMs },
                            durationMs = player.durationMs,
                            repeat = player.repeat,
                            autoNext = player.autoNext,
                            hasPrevious = player.hasPrevious,
                            hasNext = player.hasNext,
                            canAutoNext = player.canAutoNext,
                            compact = layout.compact,
                            onExpand = { showPlayer = true },
                            onPlayPause = playerViewModel::onPlayPause,
                            onSeek = playerViewModel::onSeek,
                            onPrevious = playerViewModel::onPrevious,
                            onNext = playerViewModel::onNext,
                            onToggleRepeat = playerViewModel::onToggleRepeat,
                            onToggleAutoNext = playerViewModel::onToggleAutoNext,
                            onToggleCompact = playerViewModel::onToggleMiniCompact,
                            onClose = playerViewModel::onClose,
                        )
                    }
                }
            }
        }
        }
        AnimatedVisibility(
            visible = showSettings,
            enter = slideInHorizontally { it },
            exit = slideOutHorizontally { it },
        ) {
            SettingsRoute(darkTheme = darkTheme, onToggleTheme = onToggleTheme, onBack = { showSettings = false })
        }
        // El detalle queda compuesto mientras haya canción, oculto y sin colocar: al abrirlo solo se desliza (componerlo
        // en ese momento costaba ~110 ms en el primer frame). Mismo muelle que el deslizamiento de Ajustes.
        val playerShown = remember { Animatable(0f) }
        LaunchedEffect(showPlayer && hasSong) {
            playerShown.animateTo(
                if (showPlayer && hasSong) 1f else 0f,
                spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.001f),
            )
        }
        if (hasSong) Box(
            Modifier.layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) {
                    if (playerShown.value > 0f) placeable.placeWithLayer(0, 0) {
                        translationX = placeable.width * (1f - playerShown.value)
                    }
                }
            },
        ) {
            PlayerRoute(
                visible = { showPlayer },
                viewModel = playerViewModel,
                darkTheme = darkTheme,
                onBack = { showPlayer = false },
                onToggleTheme = onToggleTheme,
                downloadState = playingSong?.let { library.downloads[it.url] },
                downloadArmed = playingSong != null && library.armedUrl == playingSong?.url,
                onDownloadClick = { playingSong?.let(libraryViewModel::onDownloadClick) },
                onCancelDownload = { playingSong?.let(libraryViewModel::onCancelDownload) },
            )
        }
    }
}

private const val KEYBOARD_HIDE_TIMEOUT_MS = 500L
private const val SONG_LOAD_TIMEOUT_MS = 500L

/**
 * Cambio de pestaña con el eje compartido de Material: la saliente se desvanece desplazándose 30 dp hacia un lado y la
 * entrante llega desde el otro. Todas siguen compuestas (conservan scroll y estado), pero solo se colocan las visibles:
 * las ocultas no se dibujan ni reciben toques. La animación vive en la capa (graphicsLayer): cada frame solo redibuja,
 * sin recomponer ni medir. Con el pager, medir y redibujar las páginas en cada frame daba tirones.
 */
@Composable
private fun SharedAxisTabs(selected: Int, modifier: Modifier = Modifier, content: @Composable (Int) -> Unit) {
    var shown by remember { mutableIntStateOf(selected) }
    var previous by remember { mutableIntStateOf(selected) }
    val progress = remember { Animatable(1f) }
    // Un toque a mitad de animación parte de la pestaña que estaba entrando.
    LaunchedEffect(selected) {
        if (selected == shown) return@LaunchedEffect
        previous = shown
        shown = selected
        progress.snapTo(0f)
        progress.animateTo(1f, tween(TAB_TRANSITION_MS, easing = FastOutSlowInEasing))
    }
    Box(modifier.fillMaxSize()) {
        Tab.entries.indices.forEach { page ->
            val visible by remember(page) {
                derivedStateOf { page == shown || (page == previous && progress.value < 1f) }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .zIndex(if (page == shown) 1f else 0f) // la entrante, encima: recibe los toques
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, placeable.height) {
                            if (visible) {
                                placeable.placeWithLayer(0, 0) {
                                    val p = progress.value
                                    val direction = (shown - previous).sign.toFloat()
                                    val shift = 30.dp.toPx() * direction
                                    // Material: la saliente se apaga en el primer 30 % y la entrante aparece en el resto.
                                    if (page == shown) {
                                        alpha = if (shown == previous) 1f else ((p - 0.3f) / 0.7f).coerceIn(0f, 1f)
                                        translationX = shift * (1f - p)
                                    } else {
                                        alpha = (1f - p / 0.3f).coerceIn(0f, 1f)
                                        translationX = -shift * p
                                    }
                                }
                            }
                        }
                    },
            ) { content(page) }
        }
    }
}

private const val TAB_TRANSITION_MS = 300
