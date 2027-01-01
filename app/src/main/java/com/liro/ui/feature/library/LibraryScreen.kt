package com.liro.ui.feature.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.text.style.TextOverflow
import com.liro.ui.components.LocalMiniPlayerInset
import com.liro.ui.components.highlighted
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.pluralStringResource
import com.liro.data.repository.FolderRepository
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.model.Folder
import com.liro.model.Song
import com.liro.ui.components.DragBadge
import com.liro.ui.components.DragDropBox
import com.liro.ui.components.DragDropState
import com.liro.ui.components.EmptyState
import com.liro.ui.components.FolderItem
import com.liro.ui.components.RefreshIndicator
import com.liro.ui.components.SelectedMark
import com.liro.ui.components.SongItem
import com.liro.ui.components.SelectableRow
import com.liro.ui.components.rememberReorderState
import com.liro.ui.components.reorderActions
import com.liro.ui.theme.LiroTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Margen horizontal de la Biblioteca: tarjeta de almacenamiento y filas alineadas. */
private val EdgePadding = 16.dp

/** Lo que hay que mantener el dedo sobre la ← para subir un nivel arrastrando. */
private const val BackDwellMs = 600

/**
 * Lo descargado, con la misma lista que la búsqueda. Todo aquí suena sin conexión.
 * Arriba, fijo, dónde se guarda y cuánto ocupa; también con la Biblioteca vacía, para saber dónde caerán las canciones.
 * Debajo, si hay alguna, la sección de carpetas, separada de las canciones por un divisor. Tocar una carpeta entra en
 * ella (eje compartido X: la lista nueva llega desde la derecha; al volver, desde la izquierda) y la tarjeta pasa a
 * contar solo esa carpeta.
 * Mantener pulsada una fila (canción o carpeta) la marca; con algo marcado, un toque marca o desmarca.
 * Canciones y carpetas no se marcan a la vez (se borran distinto): marcar una de un tipo desmarca las del otro, y la
 * marca de carpeta va en otro color (inverso) para que se note de qué se trata.
 * Si tras la pulsación larga el dedo se mueve, arrastra la fila junto a lo marcado: una ficha con el número sigue al dedo y soltarla sobre una carpeta
 * lo mueve ahí. Una canción sola, además, cambia de puesto: las demás se apartan y al soltarla entre ellas el orden se
 * guarda (es también el de la cola). Cerca de los bordes la lista se desplaza sola.
 * Solo las marcadas llevan la marca, sobre su portada: ninguna fila cambia de tamaño al entrar en el modo selección.
 * Lo que se hace con lo marcado está en el menú ⋮ del header.
 */
@OptIn(ExperimentalMaterial3Api::class) // PullToRefreshBox (Material 3 1.3)
@Composable
fun LibraryScreen(
    state: LibraryUiState,
    onSongClick: (Song) -> Unit,
    onToggleSelected: (Song) -> Unit,
    onToggleFolderSelected: (Folder) -> Unit,
    onToggleStorage: () -> Unit,
    onOpenFolder: (Folder) -> Unit,
    onStartDrag: (Song) -> Unit,
    onStartFolderDrag: (Folder) -> Unit,
    onMoveSelected: (Long) -> Unit,
    onDragUp: () -> Unit,
    onRefresh: () -> Unit,
    onReorder: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    /** Lo comparte con el header: la ← también es un sitio donde soltar. */
    drag: LibraryDragState = remember { LibraryDragState() },
    /** Botón de reproducir sin abrir el detalle: la canción y si se oculta (seleccionando). */
    favorite: (@Composable (Song, hidden: Boolean) -> Unit)? = null,
) {
    if (state.songs == null) return // Room responde enseguida: sin parpadeo de vacío al abrir
    val colors = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val currentState by rememberUpdatedState(state)
    val currentOnMove by rememberUpdatedState(onMoveSelected)
    val currentOnDragUp by rememberUpdatedState(onDragUp)
    // Carpetas a la vista, en coordenadas de la raíz: dónde se puede soltar.
    val folderBounds = remember { mutableStateMapOf<Long, Rect>() }
    var dropZoneBounds by remember { mutableStateOf(Rect.Zero) }

    // Arrastrando una sola canción, también se cambia su puesto en la carpeta donde se cogió.
    val reorder = rememberReorderState()

    // Lo que hay bajo el dedo: la ← (subir), la franja de la carpeta abierta o una carpeta (las que se arrastran no cuentan).
    val findTarget: (Offset) -> Long? = { p ->
        val folderId = currentState.currentFolderId
        drag.overBack = folderId != Folder.ROOT && p in drag.backBounds
        when {
            drag.overBack || p !in drag.listBounds && p !in dropZoneBounds -> null
            p in dropZoneBounds -> folderId
            else -> folderBounds.entries.firstOrNull { (id, rect) -> p in rect && id !in currentState.selectedFolderIds }?.key
                .also { if (it == null) reorder.dragTo(p) }
        }
    }
    // Lo empieza la fila (pulsación larga); lo sigue la pantalla, que no se desecha si el auto-scroll saca la fila.
    val startDrag: (Offset) -> Unit = remember {
        { position ->
            drag.originFolderId = currentState.currentFolderId
            drag.start(position)
        }
    }
    // Mantener el dedo sobre la ←: el arco se completa y sube un nivel; si sigue ahí, otro más.
    LaunchedEffect(drag.overBack) {
        if (!drag.overBack) {
            drag.backProgress.animateTo(0f, tween(150))
            return@LaunchedEffect
        }
        while (true) {
            drag.backProgress.animateTo(1f, tween(BackDwellMs, easing = LinearEasing))
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            reorder.cancel() // se la llevan a otra carpeta
            currentOnDragUp()
            drag.backProgress.snapTo(0f)
            withFrameNanos { } // que llegue el estado nuevo antes de mirar si aún hay a dónde subir
            drag.updateTarget()
        }
    }

    DragDropBox(
        state = drag,
        findTarget = findTarget,
        onDrop = { target ->
            val order = reorder.finish()
            if (target != null) currentOnMove(target) else if (order != null) onReorder(order)
        },
        badge = {
            DragBadge(
                count = if (state.selectedFolderIds.isNotEmpty()) state.selectedFolderIds.size else state.selectedUrls.size,
                icon = if (state.selectedFolderIds.isNotEmpty()) R.drawable.ic_folder else R.drawable.ic_nav_library,
            )
        },
        modifier = modifier,
    ) {
        Column(Modifier.fillMaxSize()) {
            state.shownStorage?.let {
                StorageCard(
                    storage = it,
                    expanded = state.storageExpanded,
                    onToggle = onToggleStorage,
                    location = state.path.takeIf { path -> path.isNotEmpty() }
                        ?.let { path -> listOf(stringResource(R.string.library_root)) + path.map(Folder::name) },
                    modifier = Modifier.fillMaxWidth().padding(start = EdgePadding, end = EdgePadding, top = 8.dp),
                )
            }
            // Arrastrando lo de otra carpeta (se subió con la ←): una franja para soltarlo en la abierta.
            AnimatedVisibility(
                visible = drag.active && state.currentFolderId != drag.originFolderId,
                enter = fadeIn(tween(200)) + expandVertically(tween(250, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(150)) + shrinkVertically(tween(250, easing = FastOutSlowInEasing)),
            ) {
                DisposableEffect(Unit) { onDispose { dropZoneBounds = Rect.Zero } }
                DropZone(
                    name = state.currentFolder?.name ?: stringResource(R.string.library_root),
                    root = state.currentFolder == null,
                    highlighted = drag.target == state.currentFolderId,
                    modifier = Modifier
                        .padding(start = EdgePadding, end = EdgePadding, top = 8.dp)
                        .onGloballyPositioned { dropZoneBounds = it.boundsInRoot() },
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
                // Entrar en una carpeta trae su lista desde la derecha; salir, la de arriba desde la izquierda.
                AnimatedContent(
                    targetState = state.currentFolderId,
                    transitionSpec = {
                        val forward = FolderRepository.isInside(targetState, initialState, currentState.parents())
                        val shift = with(density) { 30.dp.roundToPx() } * if (forward) 1 else -1
                        (slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { shift } + fadeIn(tween(210, 90)))
                            .togetherWith(slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { -shift } + fadeOut(tween(90)))
                    },
                    label = "libraryFolder",
                    modifier = Modifier.fillMaxSize().onGloballyPositioned { drag.listBounds = it.boundsInRoot() },
                ) { folderId ->
                    // La lista de esa carpeta (no la abierta): la saliente conserva la suya mientras se va.
                    val folders = state.folders.filter { it.parentId == folderId }
                    val songs = state.songsIn(folderId).let { list -> if (folderId == state.currentFolderId) reorder.sorted(list) { it.url } else list }
                    val listState = rememberLazyListState()
                    if (folderId == state.currentFolderId) SideEffect { drag.list = listState }
                    // Solo opacidad: la primera descarga o el último borrado cambian la vista sin saltos.
                    Crossfade(targetState = songs.isEmpty() && folders.isEmpty(), animationSpec = tween(250), label = "libraryEmpty") { empty ->
                        if (empty) {
                            val root = folderId == Folder.ROOT
                            // En una lista para que deslizar hacia abajo también actualice la vista vacía.
                            LazyColumn(Modifier.fillMaxSize()) {
                                item(key = "empty") {
                                    EmptyState(
                                        illustration = R.drawable.ic_empty_library,
                                        title = stringResource(if (root) R.string.library_empty_title else R.string.folder_empty_title),
                                        message = stringResource(if (root) R.string.library_empty_message else R.string.folder_empty_message),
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
                                if (folders.isNotEmpty()) {
                                    item(key = "foldersTitle") {
                                        Text(
                                            text = stringResource(R.string.library_folders),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.onSurfaceVariant,
                                            modifier = Modifier
                                                .animateItem()
                                                .padding(start = EdgePadding, end = EdgePadding, top = 8.dp, bottom = 4.dp)
                                                .semantics { heading() },
                                        )
                                    }
                                }
                                items(folders, key = { folderKey(it) }) { folder ->
                                    val selected = folder.id in state.selectedFolderIds
                                    DisposableEffect(folder.id) { onDispose { folderBounds.remove(folder.id) } }
                                    SelectableRow(
                                        selected = selected,
                                        selecting = state.isSelecting,
                                        onToggle = { onToggleFolderSelected(folder) },
                                        onLongPress = { position ->
                                            onStartFolderDrag(folder)
                                            startDrag(position)
                                        },
                                        dimmed = { drag.active && selected },
                                        modifier = Modifier
                                            .animateItem()
                                            .onGloballyPositioned { folderBounds[folder.id] = it.boundsInRoot() }
                                            .semantics { if (state.isSelecting) this.selected = selected },
                                    ) {
                                        FolderItem(
                                            folder = folder,
                                            subtitle = folderSubtitle(state.contentOf(folder)),
                                            onClick = { if (state.isSelecting) onToggleFolderSelected(folder) else onOpenFolder(folder) },
                                            iconOverlay = { SelectedMark(selected, colors.inverseSurface, colors.inverseOnSurface) },
                                            edgePadding = EdgePadding,
                                            highlighted = drag.target == folder.id,
                                        )
                                    }
                                }
                                if (folders.isNotEmpty() && songs.isNotEmpty()) {
                                    item(key = "foldersDivider") {
                                        HorizontalDivider(
                                            modifier = Modifier.animateItem().padding(horizontal = EdgePadding, vertical = 8.dp),
                                            color = colors.outlineVariant,
                                        )
                                    }
                                }
                                itemsIndexed(songs, key = { _, it -> it.url }) { index, song ->
                                    val selected = song.url in state.selectedUrls
                                    DisposableEffect(song.url) { onDispose { reorder.forget(song.url) } }
                                    // animateItem: la fila borrada (o movida) se desvanece y las de abajo suben.
                                    SelectableRow(
                                        selected = selected,
                                        selecting = state.isSelecting,
                                        onToggle = { onToggleSelected(song) },
                                        onLongPress = { position ->
                                            // Con otras marcadas se arrastran todas, y solo a una carpeta.
                                            val alone = (currentState.selectedUrls - song.url).isEmpty()
                                            onStartDrag(song)
                                            if (alone) reorder.start(song.url, songs.map { it.url })
                                            startDrag(position)
                                        },
                                        dimmed = { drag.active && selected },
                                        actions = reorderActions(songs.map { it.url }, index, onReorder),
                                        modifier = Modifier
                                            .animateItem()
                                            .onGloballyPositioned { reorder.place(song.url, it.boundsInRoot()) }
                                            .semantics { if (state.isSelecting) this.selected = selected },
                                    ) {
                                        SongItem(
                                            song = song,
                                            onClick = { if (state.isSelecting) onToggleSelected(song) else onSongClick(song) },
                                            artworkOverlay = { SelectedMark(selected, colors.primaryContainer, colors.onPrimaryContainer) },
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

/**
 * El arrastre de la Biblioteca: lo común de [DragDropState] y la ← del header. Lo crea [com.liro.ui.navigation.LiroNavHost]
 * porque la ← vive en el header: allí registra [backBounds] y dibuja [backProgress].
 * [target] es la carpeta donde se soltaría ([Folder.ROOT] incluida, por la franja).
 */
class LibraryDragState : DragDropState() {
    /** Carpeta en la que empezó: la franja para soltar sale solo en otra. */
    var originFolderId by mutableLongStateOf(Folder.ROOT)
    /** La ← del header, en coordenadas de la raíz. */
    var backBounds by mutableStateOf(Rect.Zero)
    var overBack by mutableStateOf(false)
    /** Cuánto lleva el dedo sobre la ← (1 = sube). */
    val backProgress = Animatable(0f)

    // Sobre la ←: se espera a subir, la lista no se mueve.
    override val holdScroll: Boolean get() = overBack

    override fun end() {
        super.end()
        overBack = false
    }
}


/**
 * Franja para soltar lo arrastrado en la carpeta abierta (tras subir con la ←): borde `tertiary` y, con el dedo
 * encima, relleno tenue del mismo color, como el resaltado de una carpeta.
 */
@Composable
private fun DropZone(name: String, root: Boolean, highlighted: Boolean, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.tertiary
    val fill by animateFloatAsState(if (highlighted) 0.12f else 0f, tween(150), label = "dropZoneFill")
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .background(accent.copy(alpha = fill), shape)
            .border(if (highlighted) 2.dp else 1.dp, accent.copy(alpha = if (highlighted) 1f else 0.6f), shape)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(if (root) R.drawable.ic_nav_library else R.drawable.ic_folder), null, tint = accent)
        Spacer(Modifier.width(12.dp))
        Text(
            highlighted(stringResource(R.string.drop_here, "\u0000"), name),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** "12 canciones · 2 carpetas", "3 canciones", "Vacía". */
@Composable
private fun folderSubtitle(content: FolderContent): String {
    val songs = if (content.songs > 0) pluralStringResource(R.plurals.folder_songs, content.songs, content.songs) else null
    val folders = if (content.folders > 0) pluralStringResource(R.plurals.folder_subfolders, content.folders, content.folders) else null
    return when {
        songs != null && folders != null -> stringResource(R.string.folder_content, songs, folders)
        else -> songs ?: folders ?: stringResource(R.string.folder_empty)
    }
}


@Preview(name = "Oscuro · seleccionando", showSystemUi = true)
@Composable
private fun LibraryScreenPreview() {
    val songs = List(4) { Song("url$it", "Canción $it", "Artista $it", 200L + it, viewCount = 1_250_000L * (it + 1)) }
    val folders = listOf(Folder(1, "Para el bus"), Folder(2, "Gym"))
    LiroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            LibraryScreen(
                LibraryUiState(
                    songs = songs,
                    folders = folders,
                    selectedFolderIds = setOf(2),
                    storage = PREVIEW_STORAGE,
                    storageExpanded = false,
                ),
                {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {},
            )
        }
    }
}

@Preview(name = "Claro · vacío", showSystemUi = true)
@Composable
private fun LibraryScreenEmptyPreview() {
    LiroTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            LibraryScreen(LibraryUiState(songs = emptyList(), storage = PREVIEW_STORAGE.copy(songsBytes = 0)), {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
        }
    }
}
