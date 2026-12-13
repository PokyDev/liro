package com.liro.ui.feature.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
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
import com.liro.ui.components.DragTile
import com.liro.ui.components.DeleteIconButton
import com.liro.ui.components.EmptyState
import com.liro.ui.components.FolderItem
import com.liro.ui.components.LocalDismissOnTap
import com.liro.ui.components.keepOnTap
import com.liro.ui.components.SongItem
import com.liro.ui.components.rememberAnimationsOff
import com.liro.ui.theme.LiroTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Lo que hay que deslizar una fila para marcarla, desmarcarla o abrir su "Eliminar". */
private val SwipeThreshold = 72.dp

/** Margen horizontal de la Biblioteca: tarjeta de almacenamiento, filas y 🗑 alineados. */
private val EdgePadding = 16.dp

/** A esta distancia del borde de la lista, arrastrar desplaza la lista. */
private val AutoScrollEdge = 64.dp

/** Lo que hay que mantener el dedo sobre la ← para subir un nivel arrastrando. */
private const val BackDwellMs = 600

/**
 * Lo descargado, con la misma lista que la búsqueda. Todo aquí suena sin conexión.
 * Arriba, fijo, dónde se guarda y cuánto ocupa; también con la Biblioteca vacía, para saber dónde caerán las canciones.
 * Debajo, si hay alguna, la sección de carpetas, separada de las canciones por un divisor. Tocar una carpeta entra en
 * ella (eje compartido X: la lista nueva llega desde la derecha; al volver, desde la izquierda) y la tarjeta pasa a
 * contar solo esa carpeta.
 * Deslizar una fila (canción o carpeta) a la derecha la marca (o la desmarca); con algo marcado, un toque también marca o desmarca.
 * Canciones y carpetas no se marcan a la vez (se borran distinto): marcar una de un tipo desmarca las del otro, y la
 * marca de carpeta va en otro color (inverso) para que se note de qué se trata.
 * Deslizarla a la izquierda muestra sobre ella un 🗑, que borra solo esa fila.
 * Mantenerla pulsada la arrastra junto a lo marcado: una ficha con el número sigue al dedo y soltarla sobre una carpeta
 * lo mueve ahí. Cerca de los bordes la lista se desplaza sola.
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
    /** La clave de la fila: URL de la canción o [folderKey]. */
    onRevealDelete: (String) -> Unit,
    onHideDelete: () -> Unit,
    onDeleteOneClick: (Song) -> Unit,
    onDeleteFolderClick: (Folder) -> Unit,
    onToggleStorage: () -> Unit,
    onOpenFolder: (Folder) -> Unit,
    onStartDrag: (Song) -> Unit,
    onStartFolderDrag: (Folder) -> Unit,
    onMoveSelected: (Long) -> Unit,
    onDragUp: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    /** Lo comparte con el header: la ← también es un sitio donde soltar. */
    drag: LibraryDragState = remember { LibraryDragState() },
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
    var listBounds by remember { mutableStateOf(Rect.Zero) }
    var dropZoneBounds by remember { mutableStateOf(Rect.Zero) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var activeList by remember { mutableStateOf<LazyListState?>(null) }

    // Lo que hay bajo el dedo: la ← (subir), la franja de la carpeta abierta o una carpeta (las que se arrastran no
    // cuentan). Cambiar de destino vibra.
    fun updateTarget() {
        val p = drag.position
        val folderId = currentState.currentFolderId
        drag.overBack = folderId != Folder.ROOT && p in drag.backBounds
        val target = when {
            drag.overBack || p !in listBounds && p !in dropZoneBounds -> null
            p in dropZoneBounds -> folderId
            else -> folderBounds.entries.firstOrNull { (id, rect) -> p in rect && id !in currentState.selectedFolderIds }?.key
        }
        if (target != drag.target && target != null) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        drag.target = target
    }
    // Lo empieza la fila (pulsación larga); lo sigue la pantalla, que no se desecha si el auto-scroll saca la fila.
    val startDrag: (Offset) -> Unit = remember {
        { position ->
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            drag.position = position
            drag.originFolderId = currentState.currentFolderId
            drag.active = true // el destino espera al primer movimiento: la fila aún no consta como marcada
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
            currentOnDragUp()
            drag.backProgress.snapTo(0f)
            withFrameNanos { } // que llegue el estado nuevo antes de mirar si aún hay a dónde subir
            updateTarget()
        }
    }
    // Cerca del borde de la lista, se desplaza sola (más rápido cuanto más cerca) y el destino se recalcula.
    LaunchedEffect(drag.active) {
        if (!drag.active) return@LaunchedEffect
        val edge = with(density) { AutoScrollEdge.toPx() }
        val maxStep = with(density) { 12.dp.toPx() }
        while (true) {
            withFrameNanos { }
            val y = drag.position.y
            val step = when {
                drag.overBack -> 0f // sobre la ←: se espera a subir, la lista no se mueve
                y < listBounds.top + edge -> -maxStep * (1f - ((y - listBounds.top) / edge).coerceIn(0f, 1f))
                y > listBounds.bottom - edge -> maxStep * (1f - ((listBounds.bottom - y) / edge).coerceIn(0f, 1f))
                else -> 0f
            }
            if (step != 0f && activeList?.scrollBy(step) != 0f) updateTarget()
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot() }
            // Mientras se arrastra, el dedo es de la ficha: antes que la lista (Initial), ni scroll ni toques debajo.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.first()
                        if (!drag.active) continue
                        change.consume()
                        if (change.pressed) {
                            drag.position = origin + change.position
                            updateTarget()
                        } else {
                            val target = drag.target
                            drag.active = false
                            drag.target = null
                            drag.overBack = false
                            if (target != null) currentOnMove(target)
                        }
                    }
                }
            },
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
                    modifier = Modifier.fillMaxSize().onGloballyPositioned { listBounds = it.boundsInRoot() },
                ) { folderId ->
                    // La lista de esa carpeta (no la abierta): la saliente conserva la suya mientras se va.
                    val folders = state.folders.filter { it.parentId == folderId }
                    val songs = state.songsIn(folderId)
                    val listState = rememberLazyListState()
                    if (folderId == state.currentFolderId) SideEffect { activeList = listState }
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
                            LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(vertical = 8.dp)) {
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
                                    val key = folderKey(folder)
                                    val selected = folder.id in state.selectedFolderIds
                                    val revealed = state.revealedKey == key
                                    DisposableEffect(folder.id) { onDispose { folderBounds.remove(folder.id) } }
                                    SwipeableRow(
                                        selected = selected,
                                        selecting = state.isSelecting,
                                        revealed = revealed,
                                        deleteArmed = state.deleteArmedKey == key,
                                        markColor = colors.inverseSurface,
                                        onMarkColor = colors.inverseOnSurface,
                                        onToggle = { onToggleFolderSelected(folder) },
                                        onReveal = { onRevealDelete(key) },
                                        onHide = onHideDelete,
                                        onDeleteClick = { onDeleteFolderClick(folder) },
                                        onStartDrag = { onStartFolderDrag(folder) },
                                        onDragStart = startDrag,
                                        dimmed = { drag.active && selected },
                                        modifier = Modifier
                                            .animateItem()
                                            .onGloballyPositioned { folderBounds[folder.id] = it.boundsInRoot() }
                                            .semantics { if (state.isSelecting) this.selected = selected },
                                    ) { deleteShown ->
                                        FolderItem(
                                            folder = folder,
                                            subtitle = folderSubtitle(state.contentOf(folder)),
                                            onClick = {
                                                when {
                                                    revealed -> onHideDelete()
                                                    state.isSelecting -> onToggleFolderSelected(folder)
                                                    else -> onOpenFolder(folder)
                                                }
                                            },
                                            iconOverlay = { SelectedMark(selected, colors.inverseSurface, colors.inverseOnSurface) },
                                            edgePadding = EdgePadding,
                                            chevronVisible = !deleteShown,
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
                                items(songs, key = { it.url }) { song ->
                                    val selected = song.url in state.selectedUrls
                                    // animateItem: la fila borrada (o movida) se desvanece y las de abajo suben.
                                    val revealed = state.revealedKey == song.url
                                    SwipeableRow(
                                        selected = selected,
                                        selecting = state.isSelecting,
                                        revealed = revealed,
                                        deleteArmed = state.deleteArmedKey == song.url,
                                        markColor = colors.primaryContainer,
                                        onMarkColor = colors.onPrimaryContainer,
                                        onToggle = { onToggleSelected(song) },
                                        onReveal = { onRevealDelete(song.url) },
                                        onHide = onHideDelete,
                                        onDeleteClick = { onDeleteOneClick(song) },
                                        onStartDrag = { onStartDrag(song) },
                                        onDragStart = startDrag,
                                        dimmed = { drag.active && selected },
                                        modifier = Modifier
                                            .animateItem()
                                            .semantics { if (state.isSelecting) this.selected = selected },
                                    ) { _ ->
                                        SongItem(
                                            song = song,
                                            onClick = {
                                                when {
                                                    revealed -> onHideDelete()
                                                    state.isSelecting -> onToggleSelected(song)
                                                    else -> onSongClick(song)
                                                }
                                            },
                                            artworkOverlay = { SelectedMark(selected, colors.primaryContainer, colors.onPrimaryContainer) },
                                            edgePadding = EdgePadding,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        // Encima de todo y sin recibir toques: sigue al dedo, un poco por encima para que no lo tape.
        AnimatedVisibility(
            visible = drag.active,
            enter = fadeIn(tween(150)) + scaleIn(tween(200, easing = FastOutSlowInEasing), initialScale = 0.6f),
            exit = fadeOut(tween(200, easing = EaseInOut)) + scaleOut(tween(200), targetScale = 0.6f),
            modifier = Modifier.graphicsLayer {
                translationX = drag.position.x - origin.x - size.width / 2
                translationY = drag.position.y - origin.y - size.height - 24.dp.toPx()
            },
        ) {
            DragBadge(
                count = if (state.selectedFolderIds.isNotEmpty()) state.selectedFolderIds.size else state.selectedUrls.size,
                folders = state.selectedFolderIds.isNotEmpty(),
            )
        }
    }
}

/**
 * Lo que se arrastra: dónde está el dedo (en la raíz) y sobre qué se soltaría. Lo crea [com.liro.ui.navigation.LiroNavHost]
 * porque la ← vive en el header: allí registra [backBounds] y dibuja [backProgress].
 */
class LibraryDragState {
    var active by mutableStateOf(false)
    var position by mutableStateOf(Offset.Zero)
    /** Carpeta donde se soltaría ([Folder.ROOT] incluida, por la franja). null = en ninguna. */
    var target by mutableStateOf<Long?>(null)
    /** Carpeta en la que empezó: la franja para soltar sale solo en otra. */
    var originFolderId by mutableLongStateOf(Folder.ROOT)
    /** La ← del header, en coordenadas de la raíz. */
    var backBounds by mutableStateOf(Rect.Zero)
    var overBack by mutableStateOf(false)
    /** Cuánto lleva el dedo sobre la ← (1 = sube). */
    val backProgress = Animatable(0f)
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

/**
 * Deslizar hacia abajo: un círculo con la flor de Liro baja con el dedo, girando con lo que se tira, y un arco la rodea
 * hasta completarse en el umbral. Mientras actualiza, la flor gira sola y el arco da vueltas (sin animaciones del
 * sistema, quieto y completo).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RefreshIndicator(state: PullToRefreshState, refreshing: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val spin: () -> Float = if (refreshing && !rememberAnimationsOff()) {
        val transition = rememberInfiniteTransition(label = "refreshSpin")
        val value = transition.animateFloat(0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "refreshSpinValue")
        value::value
    } else {
        { 0f }
    }
    val description = stringResource(R.string.refreshing)
    Box(
        modifier
            .graphicsLayer {
                val fraction = if (refreshing) 1f else state.distanceFraction
                translationY = fraction.coerceAtMost(1.2f) * 72.dp.toPx() - size.height
                alpha = fraction.coerceIn(0f, 1f)
            }
            .size(40.dp)
            .shadow(3.dp, CircleShape)
            .background(colors.surfaceContainerHigh, CircleShape)
            .drawBehind {
                val sweep = if (refreshing) 270f else 360f * state.distanceFraction.coerceIn(0f, 1f)
                val inset = 3.dp.toPx()
                drawArc(
                    color = colors.tertiary,
                    startAngle = -90f + if (refreshing) spin() else 0f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - inset * 2, size.height - inset * 2),
                    style = Stroke(2.dp.toPx(), cap = StrokeCap.Round),
                )
            }
            .semantics { if (refreshing) contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(R.drawable.ic_notification),
            contentDescription = null,
            tint = colors.tertiary,
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer { rotationZ = if (refreshing) spin() else state.distanceFraction * 180f },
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

/**
 * Ficha que sigue al dedo: la portada genérica de lo que se mueve (nota o carpeta), apilada si son varias, con el
 * número en un círculo Mint (Charcoal encima, 11.6:1 en los dos temas).
 */
@Composable
private fun DragBadge(count: Int, folders: Boolean) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.padding(8.dp)) {
        if (count > 1) {
            Box(
                Modifier
                    .size(64.dp)
                    .graphicsLayer { rotationZ = -8f; translationX = -6.dp.toPx() }
                    .shadow(4.dp, RoundedCornerShape(14.dp))
                    .background(colors.surfaceContainerHigh, RoundedCornerShape(14.dp)),
            )
        }
        DragTile(if (folders) R.drawable.ic_folder else R.drawable.ic_nav_library)
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = 10.dp, y = (-10).dp)
                .sizeIn(minWidth = 26.dp, minHeight = 26.dp)
                .background(colors.primaryContainer, CircleShape)
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("$count", style = MaterialTheme.typography.labelLarge, color = colors.onPrimaryContainer)
        }
    }
}

/**
 * A la derecha, la fila descubre una franja: Mint con ✓ para marcar, tonal con X para desmarcar. Al soltar pasado
 * [SwipeThreshold] cambia la selección y vuelve a su sitio.
 * A la izquierda la fila no se mueve: un 🗑 entra desde la derecha sobre su extremo siguiendo el dedo. Pasado el mismo
 * umbral queda abierta y el 🗑 se asienta con un látigo (pide dos toques); deslizarla medio umbral de vuelta (o con un
 * gesto rápido), tocarla, abrir otra o Back la cierran y el 🗑 sale hacia la derecha. Tirar mucho del 🗑 a la izquierda
 * y soltar lo lanza fuera como un tirachinas. Cruzar un umbral vibra.
 * Un gesto a la vez: con el 🗑 abierto la derecha solo cierra; con canciones marcadas la izquierda no hace nada.
 * Los desplazamientos solo afectan al dibujo (lambdas): arrastrar no recompone la fila.
 * TalkBack no puede deslizar una fila: las dos acciones se ofrecen como acciones personalizadas.
 */
@Composable
private fun SwipeableRow(
    selected: Boolean,
    selecting: Boolean,
    revealed: Boolean,
    deleteArmed: Boolean,
    /** Franja de marcar y su ✓: Mint para canciones, inverso para carpetas (como la marca de seleccionada). */
    markColor: Color,
    onMarkColor: Color,
    onToggle: () -> Unit,
    onReveal: () -> Unit,
    onHide: () -> Unit,
    onDeleteClick: () -> Unit,
    /** Pulsación larga: la marca si no lo estaba (ViewModel). */
    onStartDrag: () -> Unit,
    /** Y luego empieza el arrastre en la pantalla, con el dedo en coordenadas de la raíz. */
    onDragStart: (Offset) -> Unit,
    /** Se está arrastrando esta fila: se atenúa (leído solo al dibujar). */
    dimmed: () -> Boolean,
    modifier: Modifier = Modifier,
    /** Recibe si el 🗑 asoma sobre la fila: la carpeta funde su chevron para que no choquen. */
    content: @Composable (deleteShown: Boolean) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val animationsOff = rememberAnimationsOff()
    val density = LocalDensity.current
    val threshold = with(density) { SwipeThreshold.toPx() }
    // A la izquierda la fila no se mueve: drag solo mide cuánto se ve el 🗑 (abierta = un umbral entero).
    val open = -threshold
    // Abierta, tirar del 🗑 hasta aquí y soltar lo lanza fuera (tirachinas). Con la resistencia, unos 70 dp de dedo.
    val sling = open - threshold * 0.3f
    // Un gesto rápido a la derecha cierra aunque no llegue a medio umbral.
    val flingVelocity = with(density) { 400.dp.toPx() }
    val currentRevealed by rememberUpdatedState(revealed)
    val currentSelecting by rememberUpdatedState(selecting)
    val currentOnToggle by rememberUpdatedState(onToggle)
    val currentOnReveal by rememberUpdatedState(onReveal)
    val currentOnHide by rememberUpdatedState(onHide)
    val currentOnStartDrag by rememberUpdatedState(onStartDrag)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var drag by remember { mutableFloatStateOf(if (revealed) open else 0f) }
    var releaseVelocity by remember { mutableFloatStateOf(0f) }
    var slingshot by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var settleJob by remember { mutableStateOf<Job?>(null) }
    // Cancelable: un arrastre nuevo la para (si no, la animación pisaría al dedo).
    fun settle(target: Float, velocity: Float = 0f) {
        settleJob?.cancel()
        if (animationsOff) {
            drag = target
            return
        }
        val spec: AnimationSpec<Float> = when {
            // El 🗑 entra con un látigo: se pasa un poco (más cuanto más rápido el gesto) y vuelve.
            target == open -> spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow)
            // Tirachinas: sale disparado hacia la derecha como un resorte.
            slingshot -> spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium)
            // Si no, sale acelerando hacia la derecha, sin rebote.
            drag < 0f -> tween(200, easing = FastOutLinearInEasing)
            else -> spring(stiffness = Spring.StiffnessMediumLow)
        }
        slingshot = false
        settleJob = scope.launch { animate(drag, target, velocity, spec) { value, _ -> drag = value } }
    }
    var deleteAlpha by remember { mutableFloatStateOf(1f) }
    val dismissOnTap = LocalDismissOnTap.current
    // Abrirse o cerrarse (por el gesto, otra fila, Back o al borrar) mete o saca el 🗑.
    LaunchedEffect(revealed) {
        val velocity = releaseVelocity
        releaseVelocity = 0f
        val fade = !revealed && dismissOnTap?.fadeHide == true
        if (fade) dismissOnTap?.fadeHide = false
        if (fade && !animationsOff) {
            // Cerrado por un toque fuera: se desvanece en su sitio en vez de salir deslizándose.
            settleJob?.cancel()
            settleJob = scope.launch {
                animate(1f, 0f, animationSpec = tween(250, easing = EaseInOut)) { value, _ -> deleteAlpha = value }
                drag = 0f
                deleteAlpha = 1f
            }
        } else {
            settle(if (revealed) open else 0f, if (revealed) velocity else 0f)
        }
    }
    // Si soltar ahora haría algo: marcar, abrir, cerrar o lanzar el 🗑.
    fun acts(d: Float) = if (currentRevealed) d >= open + threshold / 2 || d <= sling else d >= threshold || d <= -threshold
    val rightProgress = { (drag / threshold).coerceIn(0f, 1f) }
    val showDelete by remember { derivedStateOf { drag < 0f } }
    val colors = MaterialTheme.colorScheme
    val selectLabel = stringResource(if (selected) R.string.library_unselect else R.string.library_select)
    val deleteLabel = stringResource(R.string.delete)
    Box(
        modifier
            // Seleccionando, tocar una fila la marca o desmarca: no cuenta como "tocar fuera".
            .then(if (selecting) Modifier.keepOnTap() else Modifier)
            .semantics {
                customActions = listOfNotNull(
                    CustomAccessibilityAction(selectLabel) { onToggle(); true },
                    if (selecting) null else CustomAccessibilityAction(deleteLabel) { onReveal(); true },
                )
            }
            // En la fila entera, también sobre el 🗑: se puede cerrar deslizando desde él.
            .draggable(
                state = rememberDraggableState { delta ->
                    val old = drag
                    // Pasado el umbral (o con el 🗑 ya en su sitio) cuesta más: se nota que ya basta con soltar.
                    val resisted = (!currentRevealed && old >= threshold && delta > 0) || (old <= open && delta < 0)
                    drag = (old + if (resisted) delta * 0.3f else delta).let {
                        when {
                            // Un gesto a la vez: con el 🗑 abierto la derecha solo cierra; marcando, la izquierda no abre.
                            currentRevealed -> it.coerceAtMost(0f)
                            currentSelecting -> it.coerceAtLeast(0f)
                            else -> it
                        }
                    }
                    if (acts(old) != acts(drag)) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                orientation = Orientation.Horizontal,
                onDragStarted = {
                    settleJob?.cancel()
                    deleteAlpha = 1f
                },
                onDragStopped = { velocity ->
                    when {
                        currentRevealed -> when {
                            drag <= sling -> {
                                slingshot = true
                                currentOnHide()
                            }
                            acts(drag) || (velocity >= flingVelocity && drag > open) -> currentOnHide()
                            else -> settle(open, velocity)
                        }
                        drag <= -threshold -> {
                            releaseVelocity = velocity
                            currentOnReveal()
                        }
                        else -> {
                            if (drag >= threshold) currentOnToggle()
                            settle(0f)
                        }
                    }
                },
            )
            .onGloballyPositioned { coordinates = it }
            // Dentro del draggable: la pulsación larga se decide antes de que deslizar empiece (si el dedo se mueve
            // antes, el draggable consume el gesto y no hay pulsación larga).
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val longPress = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                    if (settleJob?.isActive == true || drag != 0f) return@awaitEachGesture // a medio deslizar
                    currentOnStartDrag()
                    coordinates?.let { currentOnDragStart(it.localToRoot(longPress.position)) }
                }
            }
            .graphicsLayer { alpha = if (dimmed()) 0.45f else 1f },
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer { alpha = rightProgress() }
                .background(if (selected) colors.surfaceContainerHigh else markColor),
        ) {
            Icon(
                painter = painterResource(if (selected) R.drawable.ic_close else R.drawable.ic_check),
                contentDescription = null,
                tint = if (selected) colors.onSurfaceVariant else onMarkColor,
                modifier = Modifier
                    .padding(start = 24.dp)
                    .graphicsLayer {
                        val scale = 0.6f + 0.4f * rightProgress()
                        scaleX = scale
                        scaleY = scale
                    },
            )
        }
        Box(
            Modifier
                .offset { IntOffset(drag.coerceAtLeast(0f).roundToInt(), 0) }
                .background(colors.background), // tapa la franja de detrás donde la fila sigue encima
        ) { content(showDelete) }
        // Encima de la fila, en su extremo derecho; entra desde fuera de la pantalla siguiendo el dedo.
        // Solo existe mientras se ve algo: oculto no le quitaría los toques al final de la fila.
        if (showDelete) Box(
            contentAlignment = Alignment.CenterEnd,
            modifier = Modifier
                .matchParentSize()
                .padding(end = EdgePadding) // alineado con el borde de la tarjeta de almacenamiento
                // A medio deslizar TalkBack no debe encontrarlo: solo abierta.
                .then(if (revealed) Modifier else Modifier.clearAndSetSemantics {}),
        ) {
            DeleteIconButton(
                armed = deleteArmed,
                onClick = onDeleteClick,
                // drag 0 → justo fuera por la derecha; drag open → en su sitio; más allá se pasa a la izquierda (el látigo).
                modifier = Modifier
                    .keepOnTap() // tocarlo no es "tocar fuera"
                    .graphicsLayer {
                        translationX = (1f + drag / threshold) * (size.width + EdgePadding.toPx())
                        alpha = deleteAlpha
                    },
            )
        }
    }
}
/**
 * Marca de seleccionada sobre la portada o el cuadro de la carpeta. No recibe toques.
 * Canción: Mint con ✓ Charcoal (11.6:1 en los dos temas). Carpeta: inverso (blanco con ✓ Charcoal en oscuro,
 * Charcoal con ✓ blanco en claro), para que se distinga de un vistazo qué tipo de selección es.
 */
@Composable
private fun BoxScope.SelectedMark(visible: Boolean, color: Color, onColor: Color) {
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.matchParentSize(),
        enter = fadeIn(tween(200, easing = EaseInOut)) + scaleIn(tween(200, easing = EaseInOut), initialScale = 0.8f),
        exit = fadeOut(tween(250, easing = EaseInOut)), // solo opacidad, también al limpiar la selección tocando fuera
    ) {
        Box(Modifier.fillMaxSize().background(color.copy(alpha = 0.88f)), contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null, // el estado lo anuncia la fila (selected)
                tint = onColor,
                modifier = Modifier.size(28.dp),
            )
        }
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
                    revealedKey = "url3",
                    storage = PREVIEW_STORAGE,
                    storageExpanded = false,
                ),
                {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {},
            )
        }
    }
}

@Preview(name = "Claro · vacío", showSystemUi = true)
@Composable
private fun LibraryScreenEmptyPreview() {
    LiroTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            LibraryScreen(LibraryUiState(songs = emptyList(), storage = PREVIEW_STORAGE.copy(songsBytes = 0)), {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
        }
    }
}
