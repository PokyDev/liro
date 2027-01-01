package com.liro.ui.navigation

import android.content.pm.ActivityInfo
import android.provider.Settings
import android.view.OrientationEventListener
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.util.lerp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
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
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.sign
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liro.R
import com.liro.model.Folder
import com.liro.model.Song
import com.liro.player.QueueSource
import com.liro.ui.components.ClipHost
import com.liro.ui.components.ClipSurface
import com.liro.ui.components.clipHostOf
import com.liro.ui.components.DismissOnTapState
import com.liro.ui.components.LiroHeader
import com.liro.ui.components.LocalDismissOnTap
import com.liro.ui.components.dismissOnTap
import com.liro.ui.components.LocalMiniPlayerInset
import com.liro.ui.components.LocalNowPlaying
import com.liro.ui.components.LocalSongKinds
import com.liro.ui.components.SongKinds
import com.liro.ui.components.SongKindsViewModel
import com.liro.ui.components.NowPlaying
import com.liro.ui.components.MiniPlayer
import com.liro.ui.components.DownloadControls
import com.liro.ui.components.FavoriteButton
import com.liro.ui.components.FavoriteIconSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.layout.onSizeChanged
import com.liro.ui.components.SpotlightNavigationBar
import com.liro.ui.components.SuccessSheet
import com.liro.ui.components.highlighted
import com.liro.ui.components.SuccessKind
import com.liro.ui.components.CreateNameButton
import com.liro.ui.components.DragDropState
import com.liro.ui.feature.home.HomeScreen
import com.liro.ui.feature.home.HomeViewModel
import com.liro.ui.components.ConfirmTone
import com.liro.ui.components.SelectionSheet
import com.liro.ui.feature.library.LibraryDragState
import com.liro.ui.feature.favorites.FavoritesNotice
import com.liro.ui.feature.favorites.FavoritesScreen
import com.liro.ui.feature.favorites.FavoritesViewModel
import com.liro.ui.feature.library.LibraryNotice
import com.liro.ui.feature.library.LibraryScreen
import com.liro.ui.feature.library.LibraryViewModel
import com.liro.ui.feature.player.DetailsState
import com.liro.ui.feature.player.MixSheetState
import com.liro.ui.feature.player.PlayerRoute
import com.liro.ui.feature.player.PlayerUiState
import com.liro.ui.feature.player.PlayerViewModel
import com.liro.ui.feature.search.SearchFilterButton
import com.liro.ui.feature.search.SearchResults
import com.liro.ui.feature.search.SearchScreen
import com.liro.ui.feature.search.SearchViewModel
import com.liro.ui.feature.settings.SettingsRoute
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class Tab(@DrawableRes val icon: Int, @StringRes val label: Int) {
    HOME(R.drawable.ic_nav_home, R.string.tab_home),
    SEARCH(R.drawable.ic_nav_search, R.string.tab_search),
    LIBRARY(R.drawable.ic_nav_library, R.string.tab_library),
    FAVORITES(R.drawable.ic_nav_favorites, R.string.tab_favorites),
}

/**
 * Estructura de la app: header, pestañas (siempre compuestas, se cambian con un desplazamiento corto y fundido) y barra Spotlight.
 * Ajustes se abre encima deslizándose desde la derecha; el detalle de una canción, como una hoja que sube desde abajo.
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
    // El detalle en horizontal, a petición. No se guarda: la app siempre empieza en vertical.
    var fullscreen by remember { mutableStateOf(false) }

    val searchViewModel: SearchViewModel = hiltViewModel()
    val search by searchViewModel.uiState.collectAsStateWithLifecycle()
    val playerViewModel: PlayerViewModel = hiltViewModel()
    // Sin `by`: el estado cambia con cada búfer de audio (ondas) y cada 200 ms (posición). Leerlo aquí recompondría
    // toda la pantalla, pestañas incluidas, decenas de veces por segundo; solo el mini-player lo lee entero.
    val playerState = playerViewModel.uiState.collectAsStateWithLifecycle()
    val playingSong by remember { derivedStateOf { playerState.value.song } }
    val hasSong by remember { derivedStateOf { playerState.value.song != null } }
    // Para resaltar la que suena en todas las listas: cambia solo con la canción o con play/pausa.
    val nowPlaying = remember {
        derivedStateOf { playerState.value.let { NowPlaying(it.song?.url, it.isPlaying || it.isLoading) } }
    }
    // Sin `by`: cada fila lee lo suyo (si es video, vistas y likes); saber de otra no recompone las listas.
    val kindsViewModel: SongKindsViewModel = hiltViewModel()
    val videoUrls = kindsViewModel.videoUrls.collectAsStateWithLifecycle()
    val songStats = kindsViewModel.stats.collectAsStateWithLifecycle()
    val songKinds = remember(kindsViewModel) { SongKinds(videoUrls, songStats, kindsViewModel::onShown, kindsViewModel::onSettled) }
    val libraryViewModel: LibraryViewModel = hiltViewModel()
    val libraryState = libraryViewModel.uiState.collectAsStateWithLifecycle()
    val library by libraryState
    // Aquí y no en la Biblioteca: la ← del header también es un sitio donde soltar lo que se arrastra.
    val libraryDrag = remember { LibraryDragState() }
    val favoritesViewModel: FavoritesViewModel = hiltViewModel()
    // Sin `by`: cada corazón lee su canción; marcar una no recompone las listas.
    val favoritesState = favoritesViewModel.uiState.collectAsStateWithLifecycle()
    // La pestaña y el header: sin las URLs ni la hoja del corazón, así marcar en otra pestaña no recompone esto (salvo la lista).
    val favorites by remember { derivedStateOf { favoritesState.value.copy(urls = emptySet(), removing = null) } }
    val favoritesDrag = remember { DragDropState() }
    val homeViewModel: HomeViewModel = hiltViewModel()
    val home by homeViewModel.uiState.collectAsStateWithLifecycle()
    val onSearchTab = selectedTab == Tab.SEARCH.ordinal
    val onHomeTab = selectedTab == Tab.HOME.ordinal
    val onLibraryTab = selectedTab == Tab.LIBRARY.ordinal
    val onFavoritesTab = selectedTab == Tab.FAVORITES.ordinal
    // De qué pestaña es el botón del header: se recuerda en Inicio, que no tiene, para que salga con su propio icono.
    var actionTab by remember { mutableStateOf(Tab.SEARCH) }
    if (!onHomeTab) actionTab = Tab.entries[selectedTab]
    // Inicio y Buscar marcan para descargar; la Biblioteca, para mover o eliminar.
    val downloadSelecting = (onHomeTab && home.isSelecting) || (onSearchTab && search.isSelecting)

    val scope = rememberCoroutineScope()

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
    val openPlayer: (Song, play: () -> Unit) -> Unit = { song, play ->
        play()
        // El mini-player vive sobre la barra, que el teclado tapa.
        keyboard?.hide()
        focusManager.clearFocus()
        scope.launch {
            withTimeoutOrNull(KEYBOARD_HIDE_TIMEOUT_MS) { snapshotFlow { ime.getBottom(density) }.first { it == 0 } }
            // Y con la canción ya puesta: el detalle (siempre compuesto) la pinta oculto y luego solo se desliza.
            withTimeoutOrNull(SONG_LOAD_TIMEOUT_MS) { snapshotFlow { playingSong?.url }.first { it == song.url } }
            showPlayer = true
        }
    }
    // La cola es el mix de la canción tocada; desde la Biblioteca, su carpeta en orden.
    // [list]: la sección de Buscar de donde se tocó (recientes, top), o la de Inicio desde la canción tocada (suena en
    // su orden); null si es un resultado, la Biblioteca o el Mix de Favoritos.
    val openSong: (Song, Tab, List<Song>?) -> Unit = { song, source, list ->
        openPlayer(song) {
            // Tocar un resultado (no una sección) guarda la búsqueda entre las recientes.
            if (source == Tab.SEARCH && list == null) searchViewModel.onSaveSearch()
            when (source) {
                Tab.LIBRARY -> playerViewModel.loadList(
                    song,
                    library.songsIn(library.currentFolderId),
                    QueueSource(QueueSource.Kind.LIBRARY, library.currentFolderId),
                    library.currentFolder?.name,
                )
                Tab.HOME -> playerViewModel.load(song, list.orEmpty(), keepOrder = true)
                Tab.SEARCH, Tab.FAVORITES -> playerViewModel.load(song)
            }
        }
    }
    // Favoritos suena como la Biblioteca: todas las favoritas, o la lista abierta, en su orden (o barajadas).
    val favoritesTitle = stringResource(R.string.favorites_title)
    val openFavorites: (List<Song>, Int, shuffled: Boolean) -> Unit = { list, index, shuffled ->
        val playlist = favorites.currentPlaylist
        val source = when {
            shuffled -> QueueSource(QueueSource.Kind.SHUFFLE)
            playlist != null -> QueueSource(QueueSource.Kind.PLAYLIST, playlist.id)
            else -> QueueSource(QueueSource.Kind.FAVORITES)
        }
        openPlayer(list[index]) { playerViewModel.loadList(list[index], list, source, playlist?.name ?: favoritesTitle) }
    }
    // El corazón de la fila. Lee su estado por fila: marcar una canción recompone solo su botón, no las listas.
    val heart: @Composable (Song, Boolean, Dp) -> Unit = { song, hidden, iconSize ->
        val isFavorite by remember(song.url) { derivedStateOf { song.url in favoritesState.value.urls } }
        FavoriteButton(favorite = isFavorite, hidden = hidden, iconSize = iconSize, onClick = { favoritesViewModel.onFavoriteClick(song) })
    }
    val favorite: @Composable (Song, Boolean) -> Unit = { song, hidden -> heart(song, hidden, FavoriteIconSize) }

    // Al salir de una pestaña se suelta su selección; de Buscar, también el foco de la barra (lo buscado se conserva).
    LaunchedEffect(selectedTab) {
        if (!onSearchTab) {
            searchViewModel.onLeaveTab()
            focusManager.clearFocus()
        }
        if (!onHomeTab) homeViewModel.onClearSelection()
        if (selectedTab != Tab.LIBRARY.ordinal) libraryViewModel.onClearSelection()
        if (!onFavoritesTab) favoritesViewModel.onClearSelection()
    }
    // Convención de Material: Back desde otra pestaña vuelve a Inicio; desde Inicio sale de la app.
    // El último BackHandler registrado gana: primero lo que está más arriba en pantalla.
    BackHandler(enabled = selectedTab != Tab.HOME.ordinal && !showSettings) { selectedTab = Tab.HOME.ordinal }
    // Dentro de una carpeta, Back sube un nivel (antes que volver a Inicio; después de soltar la selección).
    BackHandler(enabled = selectedTab == Tab.LIBRARY.ordinal && library.currentFolderId != Folder.ROOT && !showSettings) {
        libraryViewModel.onFolderBack()
    }
    BackHandler(enabled = onFavoritesTab && favorites.currentPlaylist != null && !showSettings) { favoritesViewModel.onPlaylistBack() }
    BackHandler(enabled = onSearchTab && search.isSelecting && !showSettings) { searchViewModel.onClearSelection() }
    BackHandler(enabled = onHomeTab && home.isSelecting && !showSettings) { homeViewModel.onClearSelection() }
    BackHandler(enabled = library.isSelecting && !showSettings) { libraryViewModel.onClearSelection() }
    BackHandler(enabled = onFavoritesTab && favorites.isSelecting && !showSettings) { favoritesViewModel.onClearSelection() }
    BackHandler(enabled = showSettings) { showSettings = false }
    // Back en el detalle lo minimiza: la música sigue en el mini-player.
    BackHandler(enabled = showPlayer) { showPlayer = false }
    // En pantalla completa, antes vuelve a vertical.
    BackHandler(enabled = showPlayer && fullscreen) { fullscreen = false }

    val dismissOnTap = remember { DismissOnTapState() }
    // Derivado: leer playerState aquí recompondría todo el NavHost con cada frame de las ondas.
    val miniPlayerLayout by remember { derivedStateOf { playerState.value.miniPlayer } }
    // 0 = mini-player, 1 = detalle a pantalla completa. El detalle crece desde el mini-player y se encoge
    // hacia él (miniBounds); los dos se funden al principio del recorrido.
    val playerShown = remember { Animatable(0f) }
    var miniBounds by remember { mutableStateOf(Rect.Zero) }
    var navBarHeight by remember { mutableIntStateOf(0) }
    // Lo que el mini-player tapa del final de las listas; sin canción, nada.
    val miniPlayerInset by remember { derivedStateOf { if (hasSong) with(density) { miniBounds.height.toDp() } else 0.dp } }
    // El detalle queda compuesto mientras haya canción, oculto y sin colocar: al abrirlo solo se transforma (componerlo
    // en ese momento costaba ~110 ms en el primer frame). Arrastrarlo hacia abajo desde cualquier punto lo encoge;
    // deslizar el mini-player hacia arriba lo hace crecer.
    val sheetSpring = spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.001f)
    var sheetHeight by remember { mutableIntStateOf(1) }
    val sheetDrag = rememberDraggableState { delta ->
        // Sin despachar: cada paso se aplica ya, en orden; uno en cola llegaría tras soltar y cancelaría el asentado.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            playerShown.snapTo((playerShown.value - delta / sheetHeight).coerceIn(0f, 1f))
        }
    }
    val dismissVelocity = with(density) { SHEET_DISMISS_VELOCITY.toPx() }
    // Dentro del detalle: reproductor, portada o lista del mix. Subir desde el reproductor recorre las anclas; bajar las
    // deshace y, ya en el reproductor, lo minimiza como antes.
    val mixSheet = remember { MixSheetState(scope, dismissVelocity) }
    val clipHost = remember { { clipHostOf(playerShown.value, mixSheet.value) } }
    // Hora, batería y botones del sistema: claros sobre el reproductor a pantalla llena; si no, según el tema de la app, que
    // puede no ser el del sistema.
    val lightBars by remember(darkTheme) {
        derivedStateOf { !darkTheme && !(hasSong && playerShown.value > 0.5f && mixSheet.value < 0.5f) }
    }
    val activity = LocalActivity.current
    val window = activity?.window
    // También en cada giro: enableEdgeToEdge los vuelve a poner entonces según el tema del sistema.
    LaunchedEffect(window, lightBars, LocalConfiguration.current) {
        if (window != null) WindowCompat.getInsetsController(window, window.decorView).run {
            isAppearanceLightStatusBars = lightBars
            isAppearanceLightNavigationBars = lightBars
        }
    }
    LaunchedEffect(activity, fullscreen) {
        if (activity == null) return@LaunchedEffect
        // Los dos lados horizontales valen; fuera de la pantalla completa, la app es vertical.
        activity.requestedOrientation =
            if (fullscreen) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).run {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (fullscreen) hide(WindowInsetsCompat.Type.systemBars()) else show(WindowInsetsCompat.Type.systemBars())
        }
    }
    // El layout del detalle no cambia al pulsar el botón, sino cuando la pantalla ya giró. En tablets y en multiventana Android no
    // hace caso de la orientación pedida: ahí manda el botón.
    val rotates = LocalConfiguration.current.smallestScreenWidthDp < TABLET_WIDTH_DP && activity?.isInMultiWindowMode != true
    val screen = LocalWindowInfo.current.containerSize
    val landscape = if (rotates) screen.width > screen.height else fullscreen
    if (fullscreen && rotates) ExitOnUpright {
        fullscreen = false
        mixSheet.animateTo(0)
    }
    mixSheet.singleStep = landscape
    if (!landscape) mixSheet.stepPx = sheetHeight / 2f // en horizontal lo dice PlayerScreen: la hoja recorre menos
    // Después del de showPlayer, para ganarle: Back baja un ancla (lista → portada → reproductor) antes de minimizar.
    BackHandler(enabled = showPlayer && mixSheet.target > 0) { mixSheet.back() }
    val lyricsShown by remember { derivedStateOf { playerState.value.lyricsShown } }
    // Back cierra la letra antes de volver a vertical o minimizar, y después de bajar la hoja del mix.
    BackHandler(enabled = showPlayer && lyricsShown && mixSheet.target == 0) { playerViewModel.onToggleLyrics() }
    val detailDrag = rememberDraggableState { delta ->
        // Un gesto que empezó en la hoja sigue siendo de la hoja hasta soltarlo (no minimiza a medio camino).
        if (mixSheet.dragging || mixSheet.value > 0f || (delta < 0f && playerShown.value >= 1f && (!lyricsShown || landscape))) {
            mixSheet.drag(delta)
        } else if (!fullscreen && !landscape) { // en pantalla completa solo cierra el botón: bajar es pedir las notificaciones
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                playerShown.snapTo((playerShown.value - delta / sheetHeight).coerceIn(0f, 1f))
            }
        }
    }
    // Fuera del Box: llega a las pestañas y también a la lista del mix del detalle.
    CompositionLocalProvider(LocalNowPlaying provides nowPlaying, LocalSongKinds provides songKinds) {
    // Las medidas de las pestañas en vertical: tumbadas no se ven, así que ni se vuelven a medir ni se colocan (y miniBounds, a
    // donde se encoge el detalle, sigue valiendo al volver).
    val portrait = remember { arrayOfNulls<Constraints>(1) }
    // Al cerrar en pantalla completa, el detalle baja sobre un fondo liso y luego gira.
    Box(Modifier.fillMaxSize().then(if (landscape) Modifier.background(MaterialTheme.colorScheme.background) else Modifier)) {
        CompositionLocalProvider(LocalDismissOnTap provides dismissOnTap, LocalMiniPlayerInset provides miniPlayerInset) {
        Scaffold(
            // Con algo marcado, tocar fuera solo suelta la selección (como Back).
            modifier = Modifier.layout { measurable, constraints ->
                // Mira también las medidas: al girar, pueden llegar antes que [landscape].
                val hidden = landscape || (rotates && constraints.maxWidth > constraints.maxHeight)
                if (!hidden) portrait[0] = constraints
                val placeable = measurable.measure(portrait[0] ?: constraints)
                layout(constraints.maxWidth, constraints.maxHeight) { if (!hidden) placeable.place(0, 0) }
            }.dismissOnTap(
                state = dismissOnTap,
                enabled = ((onLibraryTab && library.isSelecting) || (onFavoritesTab && favorites.isSelecting) || downloadSelecting) && !showSettings && !showPlayer,
            ) {
                when {
                    onSearchTab -> searchViewModel.onClearSelection()
                    onHomeTab -> homeViewModel.onClearSelection()
                    onFavoritesTab -> favoritesViewModel.onClearSelection()
                    else -> libraryViewModel.onClearSelection()
                }
            },
            contentWindowInsets = WindowInsets.safeDrawing,
            // Con fondo: el contenido que la tarjeta empuja hacia arriba pasa por detrás del header.
            topBar = {
                Column(Modifier.background(MaterialTheme.colorScheme.background)) {
                    LiroHeader(
                        darkTheme = darkTheme,
                        onSettingsClick = { showSettings = true },
                        onToggleTheme = onToggleTheme,
                        // Biblioteca: lo marcado se mueve o se elimina. Favoritos: se añade a una lista o se quita.
                        // Inicio y Buscar: se descarga.
                        showSelectionMenu = (onLibraryTab && library.isSelecting) || (onFavoritesTab && favorites.isSelecting) || downloadSelecting,
                        selectionAction = stringResource(
                            when {
                                onLibraryTab -> R.string.delete
                                onFavoritesTab -> when {
                                    favorites.selectedPlaylistIds.isNotEmpty() -> R.string.delete
                                    favorites.currentPlaylist != null -> R.string.playlist_remove_selected
                                    else -> R.string.favorites_remove_selected
                                }
                                else -> R.string.download
                            },
                        ),
                        selectionTone = if (onLibraryTab || onFavoritesTab) ConfirmTone.Danger else ConfirmTone.Brand,
                        selectionArmed = when {
                            onLibraryTab -> library.deleteArmed
                            onFavoritesTab -> favorites.removeArmed
                            else -> library.downloadSelectedArmed
                        },
                        onSelectionAction = {
                            when {
                                onSearchTab -> if (libraryViewModel.onDownloadSelectedClick(search.selected.values)) {
                                    searchViewModel.onClearSelection()
                                }
                                onHomeTab -> if (libraryViewModel.onDownloadSelectedClick(home.selected.values)) {
                                    homeViewModel.onClearSelection()
                                }
                                onFavoritesTab -> favoritesViewModel.onRemoveSelectedClick()
                                else -> libraryViewModel.onDeleteSelectedClick()
                            }
                        },
                        moveTargets = when {
                            onLibraryTab -> library.moveTargets
                            onFavoritesTab -> favorites.addTargets
                            else -> emptyList()
                        },
                        onMoveTo = { if (onFavoritesTab) favoritesViewModel.onAddSelected(it) else libraryViewModel.onMoveSelected(it) },
                        moveTitle = if (onFavoritesTab) stringResource(R.string.add_to) else null,
                        moveTargetIcon = if (onFavoritesTab) R.drawable.ic_playlist else R.drawable.ic_folder,
                        folderTitle = when {
                            onLibraryTab -> library.currentFolder?.name
                            onFavoritesTab -> favorites.currentPlaylist?.name
                            else -> null
                        },
                        onFolderBack = { if (onFavoritesTab) favoritesViewModel.onPlaylistBack() else libraryViewModel.onFolderBack() },
                        // Solo la ← de la Biblioteca es un sitio donde soltar.
                        folderBackModifier = Modifier.onGloballyPositioned { if (onLibraryTab) libraryDrag.backBounds = it.boundsInRoot() },
                        folderBackProgress = { if (onLibraryTab) libraryDrag.backProgress.value else 0f },
                        // Las listas no se anidan: "Nueva lista" solo fuera de una.
                        showTabAction = onSearchTab || onLibraryTab || (onFavoritesTab && favorites.currentPlaylist == null),
                        // Entre Buscar, Biblioteca y Favoritos el botón sigue visible y solo cambia el icono, con fundido cruzado.
                        tabAction = {
                            Crossfade(actionTab, animationSpec = tween(300), label = "tabAction") { tab ->
                                when (tab) {
                                    Tab.SEARCH -> SearchFilterButton(search.filters, searchViewModel::onToggleFilter)
                                    Tab.FAVORITES -> CreateNameButton(
                                        icon = R.drawable.ic_create_playlist,
                                        title = stringResource(R.string.playlist_create_open),
                                        hint = stringResource(R.string.playlist_name_hint),
                                        takenMessage = stringResource(R.string.playlist_name_taken),
                                        name = favorites.playlistName,
                                        nameTaken = favorites.playlistNameTaken,
                                        canCreate = favorites.canCreatePlaylist,
                                        armed = favorites.createArmed,
                                        onNameChange = favoritesViewModel::onPlaylistNameChange,
                                        onCreateClick = favoritesViewModel::onCreatePlaylistClick,
                                        onDismiss = favoritesViewModel::onCreateMenuDismiss,
                                    )
                                    else -> CreateNameButton(
                                        icon = R.drawable.ic_create_folder,
                                        title = stringResource(R.string.folder_create_open),
                                        hint = stringResource(R.string.folder_name_hint),
                                        takenMessage = stringResource(R.string.folder_name_taken),
                                        name = library.folderName,
                                        nameTaken = library.folderNameTaken,
                                        canCreate = library.canCreateFolder,
                                        armed = library.createArmed,
                                        onNameChange = libraryViewModel::onFolderNameChange,
                                        onCreateClick = libraryViewModel::onCreateFolderClick,
                                        onDismiss = libraryViewModel::onCreateMenuDismiss,
                                    )
                                }
                            }
                        },
                    )
                }
            },
            // El mini-player se superpone al contenido sin quitarle sitio: las listas suman LocalMiniPlayerInset a su final.
            bottomBar = {
                SpotlightNavigationBar(
                    modifier = Modifier.onSizeChanged { navBarHeight = it.height },
                    icons = Tab.entries.map { it.icon },
                    labels = Tab.entries.map { stringResource(it.label) },
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                )
            },
        ) { innerPadding ->
            SharedAxisTabs(
                selected = selectedTab,
                onSelect = { selectedTab = it },
                // Ajustes y el detalle se dibujan encima: lo que los atraviese no cambia de pestaña.
                swipeEnabled = !showSettings && !showPlayer,
                // Lo ya reservado por la barra no se vuelve a sumar cuando una pantalla pide imePadding.
                modifier = Modifier
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
            ) { page ->
                when (Tab.entries[page]) {
                    Tab.HOME -> HomeScreen(
                        state = home,
                        onPlay = { section, list, index ->
                            homeViewModel.onPlayFrom(section)
                            // Desde la tocada: lo de antes ya pasó, lo de después suena en orden.
                            openSong(list[index], Tab.HOME, list.drop(index))
                        },
                        onToggleSelected = homeViewModel::onToggleSelected,
                        onRetry = homeViewModel::onRetry,
                        onRefresh = homeViewModel::onRefresh,
                        favorite = favorite,
                    )
                    Tab.SEARCH -> SearchScreen(
                        state = search,
                        onRetry = searchViewModel::onRetry,
                        onSongClick = { openSong(it, Tab.SEARCH, null) },
                        onListSongClick = { song, list -> openSong(song, Tab.SEARCH, list) },
                        onLoadMore = searchViewModel::onLoadMore,
                        onToggleSelected = searchViewModel::onToggleSelected,
                        favorite = favorite,
                        onQueryChange = searchViewModel::onQueryChange,
                        onSearchSubmit = searchViewModel::onSaveSearch,
                    )
                    Tab.LIBRARY -> LibraryScreen(
                        state = library,
                        onSongClick = { openSong(it, Tab.LIBRARY, null) },
                        onToggleSelected = libraryViewModel::onToggleSelected,
                        onToggleFolderSelected = libraryViewModel::onToggleFolderSelected,
                        onToggleStorage = libraryViewModel::onToggleStorage,
                        onOpenFolder = libraryViewModel::onOpenFolder,
                        onStartDrag = libraryViewModel::onStartDrag,
                        onStartFolderDrag = libraryViewModel::onStartDrag,
                        onMoveSelected = libraryViewModel::onMoveSelected,
                        onDragUp = libraryViewModel::onDragUp,
                        onRefresh = libraryViewModel::onRefresh,
                        onReorder = libraryViewModel::onReorder,
                        drag = libraryDrag,
                        favorite = favorite,
                    )
                    Tab.FAVORITES -> FavoritesScreen(
                        state = favorites,
                        downloads = library.downloads,
                        downloaded = library.songs,
                        downloadArmed = library.downloadSelectedArmed,
                        onPlay = { list, index -> openFavorites(list, index, false) },
                        onShuffle = { list -> openFavorites(list.shuffled(), 0, true) },
                        // El mix de YouTube de una de ellas; Taste intercala y adelanta las demás favoritas.
                        onMix = { list -> list.randomOrNull()?.let { openSong(it, Tab.FAVORITES, null) } },
                        onDownloadMissing = { libraryViewModel.onDownloadSelectedClick(it) },
                        onToggleSelected = favoritesViewModel::onToggleSelected,
                        onTogglePlaylistSelected = favoritesViewModel::onTogglePlaylistSelected,
                        onOpenPlaylist = favoritesViewModel::onOpenPlaylist,
                        onStartDrag = favoritesViewModel::onStartDrag,
                        onAddSelected = favoritesViewModel::onAddSelected,
                        onReorder = favoritesViewModel::onReorder,
                        onClearSelection = favoritesViewModel::onClearSelection,
                        onRefresh = favoritesViewModel::onRefresh,
                        onToggleHero = favoritesViewModel::onToggleHero,
                        drag = favoritesDrag,
                        favorite = favorite,
                    )
                }
            }
            // Quitar una favorita se confirma aquí: la hoja abre ya armada y baja sola si se acaba el plazo.
            // Derivado: leer favoritesState entero recompondría las pestañas al marcar cualquier canción.
            val removing by remember { derivedStateOf { favoritesState.value.removing } }
            var lastRemoving by remember { mutableStateOf<Song?>(null) }
            if (removing != null) lastRemoving = removing
            val removeSure = stringResource(R.string.favorite_remove_sure)
            SelectionSheet(
                open = removing != null,
                title = lastRemoving?.title.orEmpty(), // la última: mientras baja, removing ya es null
                actionLabel = removeSure,
                armedLabel = removeSure,
                actionTone = ConfirmTone.Danger,
                actionArmed = true,
                onActionClick = favoritesViewModel::onConfirmRemove,
                onDismiss = favoritesViewModel::onDismissRemove,
            )
            // Sobre las pestañas y justo encima del mini-player o la barra: sube desde detrás de ellos.
            Box(
                Modifier.fillMaxSize().padding(innerPadding).padding(bottom = miniPlayerInset),
                contentAlignment = Alignment.BottomCenter,
            ) {
                val notice = library.notice
                SuccessSheet(
                    message = when (notice) {
                        is LibraryNotice.SongsDeleted -> AnnotatedString(pluralStringResource(R.plurals.songs_deleted, notice.count, notice.count))
                        is LibraryNotice.DownloadsStarted -> AnnotatedString(
                            if (notice.count == 0) stringResource(R.string.downloads_none)
                            else pluralStringResource(R.plurals.downloads_started, notice.count, notice.count),
                        )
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
                    kind = when (notice) {
                        is LibraryNotice.FolderCreated, is LibraryNotice.Moved -> SuccessKind.Folder
                        is LibraryNotice.DownloadsStarted -> SuccessKind.Download
                        else -> SuccessKind.Deleted
                    },
                    onDismiss = libraryViewModel::onNoticeShown,
                )
                val favoritesNotice = favorites.notice
                SuccessSheet(
                    message = when (favoritesNotice) {
                        is FavoritesNotice.Removed -> AnnotatedString(
                            pluralStringResource(R.plurals.favorites_removed, favoritesNotice.count, favoritesNotice.count),
                        )
                        is FavoritesNotice.PlaylistsDeleted -> AnnotatedString(
                            pluralStringResource(R.plurals.playlists_deleted, favoritesNotice.count, favoritesNotice.count),
                        )
                        is FavoritesNotice.PlaylistCreated -> highlighted(stringResource(R.string.playlist_created, "\u0000"), favoritesNotice.name)
                        is FavoritesNotice.Added -> highlighted(
                            if (favoritesNotice.count == 0) stringResource(R.string.songs_added_none, "\u0000")
                            else pluralStringResource(R.plurals.songs_added, favoritesNotice.count, favoritesNotice.count, "\u0000"),
                            favoritesNotice.playlistName,
                        )
                        is FavoritesNotice.RemovedFromPlaylist -> highlighted(
                            pluralStringResource(R.plurals.playlist_removed_songs, favoritesNotice.count, favoritesNotice.count, "\u0000"),
                            favoritesNotice.playlistName,
                        )
                        null -> null
                    },
                    kind = when (favoritesNotice) {
                        is FavoritesNotice.PlaylistCreated, is FavoritesNotice.Added -> SuccessKind.Playlist
                        else -> SuccessKind.Deleted
                    },
                    onDismiss = favoritesViewModel::onNoticeShown,
                )
            }
            // Después del aviso: como antes, este sube por detrás del mini-player. Dentro del contenido para seguir bajo
            // dismissOnTap; el hueco anclado de la barra es transparente y deja pasar los toques.
            miniPlayerLayout?.let { layout ->
                // La última canción se recuerda para que la salida tras la X no quede vacía.
                var lastSong by remember { mutableStateOf<Song?>(null) }
                playingSong?.let { lastSong = it }
                // Con el detalle abierto el mini-player solo se oculta en su capa y conserva su margen en las listas: si lo
                // soltara, la lista de debajo se volvería a medir (~40 ms) al abrir y al cerrar el detalle.
                // Ondas y posición cambian decenas de veces por segundo: solo las leen las ondas y la barra (lambdas). El resto
                // del estado, que cambia poco, se congela mientras el detalle lo tapa.
                val shown = remember { arrayOf(PlayerUiState()) }
                val controls by remember { derivedStateOf { playerState.value.copy(levels = emptyList(), positionMs = 0, clipProgress = null) } }
                // Fijo sobre la barra y por encima del contenido, que sigue debajo: al cerrarse solo se desvanece.
                Box(
                    Modifier.fillMaxSize().padding(bottom = with(LocalDensity.current) { navBarHeight.toDp() }),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    AnimatedVisibility(visible = hasSong, enter = fadeIn(), exit = fadeOut()) {
                        if (!showPlayer) shown[0] = controls
                        val player = shown[0]
                        lastSong?.let { song ->
                            MiniPlayer(
                                modifier = Modifier
                                    .onGloballyPositioned { miniBounds = it.boundsInRoot() }
                                    // Deslizar hacia arriba hace crecer el detalle desde aquí, siguiendo al dedo.
                                    .draggable(
                                        state = sheetDrag,
                                        orientation = Orientation.Vertical,
                                        onDragStopped = { velocity ->
                                            // Siempre se asienta en un extremo: el efecto de showPlayer no corre si no cambia.
                                            showPlayer = playerShown.value > OPEN_FRACTION || velocity < -dismissVelocity
                                            playerShown.animateTo(if (showPlayer) 1f else 0f, sheetSpring)
                                        },
                                    )
                                    .graphicsLayer { alpha = 1f - crossfade(playerShown.value) },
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
                                issue = player.issue,
                                recoveryStep = player.recoveryStep,
                                retryAt = player.retryAt,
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
                                clip = if (player.clipWanted) {
                                    { ClipSurface({ clipHost() == ClipHost.MINI }, playerViewModel::attachClip, playerViewModel::detachClip, it) }
                                } else {
                                    null
                                },
                                clipAspect = player.clipAspect,
                            )
                        }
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
        LaunchedEffect(showPlayer && hasSong) {
            if (!hasSong) fullscreen = false // sin canción no hay detalle que bajar
            playerShown.animateTo(if (showPlayer && hasSong) 1f else 0f, sheetSpring)
            // Ya oculto, la próxima vez abre en el reproductor.
            if (!(showPlayer && hasSong)) {
                fullscreen = false
                mixSheet.reset()
            }
        }
        // Velo sobre lo de debajo mientras el detalle crece o se arrastra; solo se dibuja, no recibe toques.
        if (hasSong) Box(
            Modifier.fillMaxSize().drawBehind {
                if (playerShown.value > 0f) drawRect(Color.Black.copy(alpha = SCRIM_ALPHA * playerShown.value))
            },
        )
        if (hasSong) Box(
            Modifier.layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                sheetHeight = placeable.height.coerceAtLeast(1)
                layout(placeable.width, placeable.height) {
                    if (playerShown.value > 0f) placeable.placeWithLayer(0, 0) {
                        val p = playerShown.value
                        val w = placeable.width.toFloat()
                        val h = placeable.height.toFloat()
                        // En pantalla completa no hay mini-player al que encogerse: baja entero.
                        if (landscape) {
                            translationY = (1f - p) * h
                            clip = true // la imagen inmersiva es más alta que la pantalla
                            return@placeWithLayer
                        }
                        // Sin mini-player medido (p. ej. desde la notificación), sube desde abajo.
                        val mini = miniBounds.takeIf { it.width > 0f } ?: Rect(0f, h, w, h)
                        // Escala uniforme hasta el ancho de la tarjeta (sin deformar) y recorte del alto: la pantalla se
                        // reduce a la tarjeta del mini-player y vuelve a crecer desde ella.
                        val s = lerp(mini.width / w, 1f, p)
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = s
                        scaleY = s
                        translationX = lerp(mini.left, 0f, p)
                        translationY = lerp(mini.top, 0f, p)
                        val clipHeight = lerp(mini.height / s, h, p)
                        shape = GenericShape { size, _ -> addRect(Rect(0f, 0f, size.width, clipHeight)) }
                        clip = true
                        alpha = crossfade(p)
                    }
                }
            },
        ) {
            PlayerRoute(
                visible = { showPlayer },
                clipHost = clipHost,
                viewModel = playerViewModel,
                mixSheet = mixSheet,
                darkTheme = darkTheme,
                onBack = { showPlayer = false },
                fullscreen = fullscreen,
                landscape = landscape,
                onToggleFullscreen = {
                    fullscreen = !fullscreen
                    mixSheet.animateTo(0)
                },
                favorite = favorite,
                songActions = { song, iconSize ->
                    val download by remember(song.url) { derivedStateOf { libraryState.value.downloads[song.url] } }
                    val armed by remember(song.url) { derivedStateOf { libraryState.value.armedUrl == song.url } }
                    DownloadControls(
                        state = download,
                        armed = armed,
                        onDownloadClick = { libraryViewModel.onDownloadClick(song) },
                        onCancelClick = { libraryViewModel.onCancelDownload(song) },
                        iconSize = iconSize,
                    )
                    heart(song, false, iconSize)
                },
                modifier = Modifier.draggable(
                    state = detailDrag,
                    orientation = Orientation.Vertical,
                    onDragStopped = { velocity ->
                        if (mixSheet.dragging) {
                            mixSheet.settle(velocity)
                        } else if (!fullscreen && !landscape) {
                            // Bajada más allá de un cuarto o gesto rápido: se minimiza desde donde quedó el dedo. Si no, vuelve arriba.
                            showPlayer = !(playerShown.value < 0.75f || velocity > dismissVelocity)
                            playerShown.animateTo(if (showPlayer) 1f else 0f, sheetSpring)
                        }
                    },
                ),
            )
        }
    }
    }
}

/**
 * Poner el teléfono en vertical sale de la pantalla completa. Lo dice el sensor: con la orientación pedida en horizontal, Android
 * nunca gira a vertical. Con el giro automático bloqueado no hace nada.
 */
@Composable
private fun ExitOnUpright(onExit: () -> Unit) {
    val context = LocalContext.current
    var tilt by remember { mutableStateOf(Tilt.WAITING) }
    LifecycleResumeEffect(context) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                tilt = nextTilt(tilt, orientation)
            }
        }
        listener.enable()
        onPauseOrDispose { listener.disable() }
    }
    LaunchedEffect(tilt) {
        if (tilt != Tilt.UPRIGHT) return@LaunchedEffect
        delay(UPRIGHT_MS) // de un lado horizontal al otro también se pasa por la vertical
        if (Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1) onExit()
    }
}

/** [WAITING]: aún no se ha tumbado; quien pulsa el botón tiene el teléfono en vertical y eso no debe sacarlo. */
internal enum class Tilt { WAITING, SIDEWAYS, UPRIGHT }

/** [degrees]: los de [OrientationEventListener] (0 = en vertical; negativo = plano, no se sabe). */
internal fun nextTilt(current: Tilt, degrees: Int): Tilt = when {
    degrees < 0 -> current
    degrees in 60..120 || degrees in 240..300 -> Tilt.SIDEWAYS
    current == Tilt.WAITING -> Tilt.WAITING
    degrees <= 30 || degrees >= 330 -> Tilt.UPRIGHT
    else -> Tilt.SIDEWAYS
}

private const val UPRIGHT_MS = 400L
private const val TABLET_WIDTH_DP = 600
private const val KEYBOARD_HIDE_TIMEOUT_MS = 500L
private const val SONG_LOAD_TIMEOUT_MS = 500L
private val SHEET_DISMISS_VELOCITY = 1000.dp
private const val SCRIM_ALPHA = 0.32f
private const val OPEN_FRACTION = 0.25f // deslizando el mini-player hacia arriba, pasado esto el detalle se abre

/** Opacidad del detalle (y la inversa, la del mini-player): se cruzan en el primer 30 % del recorrido. */
private fun crossfade(p: Float) = (p / 0.3f).coerceIn(0f, 1f)

/**
 * Cambio de pestaña con el eje compartido de Material: la saliente se desvanece desplazándose 30 dp hacia un lado y la
 * entrante llega desde el otro. Todas siguen compuestas (conservan scroll y estado), pero solo se colocan las visibles:
 * las ocultas no se dibujan ni reciben toques. La animación vive en la capa (graphicsLayer): cada frame solo redibuja,
 * sin recomponer ni medir. Con el pager, medir y redibujar las páginas en cada frame daba tirones.
 */
@Composable
private fun SharedAxisTabs(
    selected: Int,
    onSelect: (Int) -> Unit,
    swipeEnabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable (Int) -> Unit,
) {
    var shown by remember { mutableIntStateOf(selected) }
    // Deslizar no sigue al dedo: al soltar, si se recorrió bastante o fue rápido, hace lo mismo que tocar la barra.
    // Pulsación larga y arrastre de la Biblioteca consumen el gesto antes (pase Initial), así que no llegan aquí.
    val density = LocalDensity.current
    var swipe by remember { mutableFloatStateOf(0f) }
    val swipeState = rememberDraggableState { swipe += it }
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
    Box(
        modifier
            .fillMaxSize()
            .draggable(
                state = swipeState,
                orientation = Orientation.Horizontal,
                enabled = swipeEnabled,
                onDragStarted = { swipe = 0f },
                onDragStopped = { velocity ->
                    val far = with(density) { abs(swipe) > TAB_SWIPE_DISTANCE.toPx() || abs(velocity) > TAB_SWIPE_VELOCITY.toPx() }
                    // Hacia la izquierda, la pestaña siguiente; en los extremos no pasa nada.
                    val target = selected + if (swipe < 0f) 1 else -1
                    if (far && swipe != 0f && target in Tab.entries.indices) onSelect(target)
                },
            ),
    ) {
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
private val TAB_SWIPE_DISTANCE = 56.dp
private val TAB_SWIPE_VELOCITY = 1000.dp // por segundo
