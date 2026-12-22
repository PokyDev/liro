package com.liro.ui.feature.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liro.R
import com.liro.model.DownloadState
import com.liro.model.Song
import com.liro.model.SongDetails
import com.liro.ui.components.Artwork
import com.liro.ui.components.DownloadControls
import com.liro.ui.components.HeaderBar
import com.liro.ui.components.MiniPlayer
import com.liro.ui.components.ModeToggle
import com.liro.ui.components.PlayPauseButton
import com.liro.ui.components.SkipButton
import com.liro.ui.components.Waveform
import com.liro.ui.components.ThemeToggleButton
import com.liro.ui.components.formatCount
import com.liro.ui.components.AlternativeBadge
import com.liro.ui.components.PlaybackIssueNotice
import com.liro.ui.components.Progress
import com.liro.ui.components.viewsLabel
import com.liro.ui.theme.LiroTheme
import androidx.compose.ui.util.lerp as lerpFloat

@Composable
fun PlayerRoute(
    /** Fuera de pantalla sigue compuesto (así abre sin componer): no lee el espectro ni anima los cambios de canción. */
    visible: () -> Boolean,
    viewModel: PlayerViewModel,
    /** Ancla del detalle (reproductor, portada o lista del mix); el gesto lo lleva LiroNavHost. */
    mixSheet: MixSheetState,
    darkTheme: Boolean,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    downloadState: DownloadState?,
    downloadArmed: Boolean,
    onDownloadClick: () -> Unit,
    onCancelDownload: () -> Unit,
    /** El corazón de las filas del mix; recibe si se oculta. */
    favorite: (@Composable (Song, hidden: Boolean) -> Unit)? = null,
    /** El corazón grande, junto al título. */
    songFavorite: (@Composable (Song) -> Unit)? = null,
    /** Lleva el arrastre vertical: funciona desde cualquier punto de la pantalla. */
    modifier: Modifier = Modifier,
) {
    val live = viewModel.uiState.collectAsStateWithLifecycle()
    // Espectro y posición cambian decenas de veces por segundo: solo los leen las ondas y la barra, no toda la pantalla
    // (si no, cada cambio de canción se animaba mientras la pantalla entera se recomponía y daba tirones).
    val state by remember { derivedStateOf { live.value.copy(levels = emptyList(), positionMs = 0) } }
    PlayerScreen(
        state = state,
        levels = { if (visible()) live.value.levels else emptyList() },
        positionMs = { if (visible()) live.value.positionMs else 0 },
        animateSongChange = visible,
        mix = { mixSheet.value },
        mixNestedScroll = mixSheet.nestedScroll,
        onMixAnchor = mixSheet::animateTo,
        onMixSongClick = viewModel::onMixSongClick,
        darkTheme = darkTheme,
        onBack = onBack,
        onToggleTheme = onToggleTheme,
        downloadState = downloadState,
        downloadArmed = downloadArmed,
        onDownloadClick = onDownloadClick,
        onCancelDownload = onCancelDownload,
        onPlayPause = viewModel::onPlayPause,
        onPrevious = viewModel::onPrevious,
        onNext = viewModel::onNext,
        onToggleRepeat = viewModel::onToggleRepeat,
        onToggleAutoNext = viewModel::onToggleAutoNext,
        onSeek = viewModel::onSeek,
        onRetry = viewModel::onRetry,
        onToggleMiniCompact = viewModel::onToggleMiniCompact,
        onClose = viewModel::onClose,
        favorite = favorite,
        songFavorite = songFavorite,
        modifier = modifier,
    )
}

/**
 * El detalle tiene tres anclas, [mix] de 0 a 2. 0: el reproductor, con el borde de la hoja del mix asomando abajo.
 * 1: la portada crece a todo el ancho bajo el header y se funde con el fondo por arriba y por abajo; título y artista
 * quedan encima, las ondas se van y barra y controles suben para que asome la lista del mix (que ya se desplaza).
 * 2: el reproductor se va, arriba aparece el mini-player y la hoja sube con la lista del mix.
 * Todo lo que sigue al dedo se lee en la capa o al colocar ([mix] es una lambda), nunca al componer.
 */
@Composable
fun PlayerScreen(
    state: PlayerUiState,
    levels: () -> List<Float>,
    positionMs: () -> Long,
    animateSongChange: () -> Boolean,
    mix: () -> Float,
    mixNestedScroll: NestedScrollConnection,
    onMixAnchor: (Int) -> Unit,
    onMixSongClick: (Int) -> Unit,
    darkTheme: Boolean,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    downloadState: DownloadState?,
    downloadArmed: Boolean,
    onDownloadClick: () -> Unit,
    onCancelDownload: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleAutoNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit,
    onToggleMiniCompact: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    favorite: (@Composable (Song, hidden: Boolean) -> Unit)? = null,
    songFavorite: (@Composable (Song) -> Unit)? = null,
) {
    val song = state.song ?: return
    // Hacia dónde se desplaza la canción entrante: Siguiente sube desde abajo, Anterior baja desde arriba.
    var forward by remember { mutableStateOf(true) }
    // Tras cada cambio vuelve a "adelante": el avance automático y Siguiente desde la notificación también suben desde abajo.
    LaunchedEffect(song.url) { forward = true }
    val geo = remember { DetailGeometry() }
    // La lista se compone la primera vez que se tira de la hoja y se queda: componerla a mitad de gesto daba un tirón.
    val mixTouched by remember { derivedStateOf { mix() > 0f } }
    val listOpen by remember { derivedStateOf { mix() > 0.5f } }
    var showList by remember { mutableStateOf(false) }
    LaunchedEffect(mixTouched) { if (mixTouched) showList = true }
    var miniHeight by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val peekPx = with(density) { MixPeekHeight.toPx() } + WindowInsets.navigationBars.getBottom(density)
    val fade = MaterialTheme.colorScheme.background
    val error = state.details is DetailsState.Error
    Box(
        modifier
            .fillMaxSize()
            .onPlaced {
                geo.root = it
                geo.rootSize = it.size
            },
    ) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                // Se funde al subir la lista y deja de recibir toques: arriba queda el mini-player.
                HeaderBar(Modifier.padding(horizontal = 8.dp).fadePlaced { 1f - ((mix() - 1f) / 0.5f).coerceIn(0f, 1f) }) {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_down),
                            contentDescription = stringResource(R.string.player_hide),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    DownloadControls(downloadState, downloadArmed, onDownloadClick, onCancelDownload)
                    ThemeToggleButton(darkTheme, onToggleTheme)
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .padding(innerPadding)
                    // Mientras sube la lista, el reproductor se desvanece. Sin capa aparte (ModulateAlpha): la portada a
                    // todo el ancho se sale de la columna y una capa la recortaría.
                    .graphicsLayer {
                        alpha = 1f - ((mix() - 1f) / 0.6f).coerceIn(0f, 1f)
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
                    .fillMaxSize()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = MixPeekHeight + 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Portada y datos cambian con un desplazamiento vertical, como pasar de un video a otro en un feed.
                // Los controles quedan fijos: el dedo sigue sobre Siguiente para tocar varias veces seguidas.
                // La portada respira con la música: a tamaño completo mientras suena, un poco más pequeña en pausa.
                val scale by animateFloatAsState(
                    targetValue = if (state.isPlaying) 1f else 0.92f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow),
                    label = "artworkScale",
                )
                // Recorta el desplazamiento del cambio de canción, pero no la portada a todo el ancho.
                val swapModifier = Modifier.weight(1f).fillMaxWidth().graphicsLayer { clip = mix() == 0f }
                SongSwap(song, forward, animateSongChange, swapModifier) { shown ->
                    // Cada hueco mide lo suyo: durante un cambio de canción los dos se desplazan por separado.
                    val slot = remember { mutableStateListOf<Rect?>(null, null) } // portada, datos
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        // La portada ocupa el espacio que sobra: cuadrada, del lado más corto disponible.
                        // Los huecos se miden fuera de las capas que los mueven: así la capa no se persigue a sí misma.
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .onGloballyPositioned { slot[0] = geo.boundsOf(it) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Artwork(
                                url = shown.shownArtwork,
                                placeholderUrl = shown.shownThumbnail,
                                modifier = Modifier
                                    .aspectRatio(1f, matchHeightConstraintsFirst = true)
                                    .graphicsLayer {
                                        val m = mix().coerceIn(0f, 1f)
                                        // En pausa se encoge desde el centro; hacia la portada a todo el ancho la escala
                                        // pasa a ser la del ancho de la pantalla y la esquina va a (0, fin − ancho):
                                        // arriba queda bajo el header.
                                        val pause = lerpFloat(scale, 1f, m)
                                        var s = pause
                                        var tx = (1f - pause) * size.width / 2f
                                        var ty = (1f - pause) * size.height / 2f
                                        val box = if (m > 0f) slot[0] else null
                                        if (box != null) {
                                            val width = geo.width()
                                            s = lerpFloat(pause, width / size.width, m)
                                            tx = lerpFloat(tx, -(box.left + (box.width - size.width) / 2f), m)
                                            ty = lerpFloat(ty, geo.artBottom() - width - (box.top + (box.height - size.height) / 2f), m)
                                        }
                                        transformOrigin = TransformOrigin(0f, 0f)
                                        scaleX = s
                                        scaleY = s
                                        translationX = tx
                                        translationY = ty
                                        shape = RoundedCornerShape(lerp(24.dp, 0.dp, m))
                                        clip = true
                                    }
                                    // Fundidos al color del fondo: el header arriba y título y artista abajo se leen
                                    // en los dos temas sin cambiar de color.
                                    .drawWithContent {
                                        drawContent()
                                        val m = mix().coerceIn(0f, 1f)
                                        if (m > 0f) {
                                            val h = size.height
                                            drawRect(
                                                Brush.verticalGradient(
                                                    // Bajo el header: más opaco arriba para que sus iconos se lean.
                                                    0f to fade.copy(alpha = 0.9f * m),
                                                    0.2f to fade.copy(alpha = 0.55f * m),
                                                    0.4f to fade.copy(alpha = 0f),
                                                    endY = h,
                                                ),
                                            )
                                            drawRect(
                                                Brush.verticalGradient(
                                                    0.45f to fade.copy(alpha = 0f),
                                                    0.75f to fade.copy(alpha = 0.85f * m),
                                                    1f to fade.copy(alpha = m),
                                                    startY = 0f,
                                                    endY = h,
                                                ),
                                                topLeft = Offset.Zero,
                                            )
                                        }
                                    },
                            )
                        }
                        Spacer(Modifier.height(24.dp))
                        // Los detalles (likes) son de la canción actual: la saliente no los muestra.
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned { slot[1] = geo.boundsOf(it) },
                        ) {
                            SongInfo(
                                song = shown,
                                details = if (shown.url == song.url) state.details else DetailsState.Loading,
                                statsAlpha = { 1f - mix().coerceIn(0f, 1f) },
                                favorite = songFavorite,
                                // Con la portada a todo el ancho, título y artista bajan sobre su borde inferior.
                                modifier = Modifier.graphicsLayer {
                                    val m = mix().coerceIn(0f, 1f)
                                    val info = if (m > 0f) slot[1] else null
                                    translationY = if (info == null) 0f else m * (geo.artBottom() + ART_GAP.toPx() - info.bottom)
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
                // Barra y controles: con la portada a todo el ancho, las ondas se desvanecen y el resto sube justo bajo
                // la portada, para dejar sitio a la lista del mix.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { geo.lower = geo.boundsOf(it) },
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                translationY = mix().coerceIn(0f, 1f) * (geo.lowerShift(error, density) ?: 0f)
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (error) {
                            PlaybackIssueNotice(state.issue, state.recoveryStep, state.retryAt, onRetry)
                        } else {
                            Waveform(
                                levels,
                                state.isPlaying,
                                Modifier
                                    .onSizeChanged { geo.waveHeight = it.height }
                                    .graphicsLayer { alpha = 1f - (mix() / 0.5f).coerceIn(0f, 1f) },
                            )
                            Spacer(Modifier.height(WAVE_GAP))
                            Progress(positionMs, state.durationMs, onSeek)
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ModeToggle(R.drawable.ic_repeat, R.string.player_repeat, state.repeat, onToggleRepeat)
                            SkipButton(R.drawable.ic_skip_previous, R.string.player_previous, state.hasPrevious) {
                                forward = false
                                onPrevious()
                            }
                            PlayPauseButton(
                                isPlaying = state.isPlaying,
                                isLoading = state.isLoading && !state.isPlaying,
                                enabled = state.details !is DetailsState.Error,
                                onClick = onPlayPause,
                            )
                            SkipButton(R.drawable.ic_skip_next, R.string.player_next, state.hasNext) {
                                forward = true
                                onNext()
                            }
                            ModeToggle(
                                R.drawable.ic_auto_next,
                                R.string.player_auto_next,
                                state.autoNext,
                                onToggleAutoNext,
                                enabled = state.canAutoNext,
                            )
                        }
                    }
                }
            }
        }
        // Con la lista, arriba: el mismo mini-player de la barra. Tocarlo vuelve al reproductor.
        Box(
            Modifier
                .fillMaxWidth()
                .fadePlaced { ((mix() - 1.5f) / 0.5f).coerceIn(0f, 1f) }
                .onSizeChanged { miniHeight = it.height }
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .statusBarsPadding(),
        ) {
            MiniPlayer(
                song = song,
                isPlaying = state.isPlaying,
                isLoading = state.isLoading && !state.isPlaying,
                playEnabled = state.details !is DetailsState.Error,
                levels = levels,
                positionMs = positionMs,
                durationMs = state.durationMs,
                repeat = state.repeat,
                autoNext = state.autoNext,
                hasPrevious = state.hasPrevious,
                hasNext = state.hasNext,
                canAutoNext = state.canAutoNext,
                issue = state.issue,
                recoveryStep = state.recoveryStep,
                retryAt = state.retryAt,
                compact = state.miniPlayer?.compact ?: false,
                onExpand = { onMixAnchor(0) },
                onPlayPause = onPlayPause,
                onSeek = onSeek,
                onPrevious = onPrevious,
                onNext = onNext,
                onToggleRepeat = onToggleRepeat,
                onToggleAutoNext = onToggleAutoNext,
                onToggleCompact = onToggleMiniCompact,
                onClose = onClose,
            )
        }
        // La hoja: medida una vez bajo el mini-player y desplazada en su capa, sin volver a medir mientras se arrastra.
        // Reproductor: solo asoma el borde. Portada: su borde queda justo bajo los controles y la lista asoma.
        // Lista: llega al mini-player.
        MixSheet(
            mix = state.mix,
            mixIndex = state.mixIndex,
            seedTitle = state.mixSeedTitle,
            loading = state.mixLoading,
            showList = showList,
            open = listOpen,
            nestedScroll = mixNestedScroll,
            onOpen = { onMixAnchor(2) },
            onSongClick = onMixSongClick,
            favorite = favorite,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = with(density) { miniHeight.toDp() })
                .graphicsLayer {
                    val m = mix()
                    val listTop = miniHeight.toFloat()
                    // Recién medida puede ser más baja que su borde: nunca por encima de la lista.
                    val peekTop = maxOf(listTop, listTop + size.height - peekPx)
                    val coverTop = (geo.sheetTop(error, density) ?: ((listTop + peekTop) / 2f)).coerceIn(listTop, peekTop)
                    val top = if (m <= 1f) lerpFloat(peekTop, coverTop, m) else lerpFloat(coverTop, listTop, m - 1f)
                    translationY = top - listTop
                },
        )
        // La hoja siempre llega al borde inferior: tapa la franja de la barra de navegación del sistema para que la lista
        // nunca se vea bajo ella.
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsBottomHeight(WindowInsets.navigationBars)
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
        )
    }
}

/**
 * Dónde están, sin transformar, las piezas que viajan hacia la Portada: cada capa calcula con esto su destino. Las cajas
 * se miden en onGloballyPositioned (con todo ya colocado) fuera de las capas que las mueven, y se guardan como estado:
 * las capas solo leen números. Consultar coordenadas desde la capa, en mitad de la colocación, tumbaba la app
 * ("LayoutNode should be attached to an owner").
 */
private class DetailGeometry {
    /** Solo se guarda al colocarse; se consulta después, en [boundsOf]. */
    var root: LayoutCoordinates? = null
    var rootSize by mutableStateOf(IntSize.Zero)
    var lower by mutableStateOf<Rect?>(null)
    var waveHeight by mutableIntStateOf(0)

    fun boundsOf(of: LayoutCoordinates): Rect? {
        val r = root ?: return null
        if (!r.isAttached || !of.isAttached) return null
        return r.localBoundingBoxOf(of, clipBounds = false)
    }

    fun width(): Float = rootSize.width.toFloat()

    /** Fin de la portada a todo el ancho: cuadrada, como mucho media pantalla (en pantallas bajas se recorta por arriba). */
    fun artBottom(): Float = minOf(rootSize.width, rootSize.height / 2).toFloat()

    /** Cuánto sube la barra con los controles hasta quedar justo bajo la portada (las ondas se van). */
    fun lowerShift(error: Boolean, density: Density): Float? {
        val l = lower ?: return null
        val skipped = if (error) 0f else waveHeight + with(density) { WAVE_GAP.toPx() }
        return artBottom() + with(density) { ART_GAP.toPx() } - (l.top + skipped)
    }

    /** Borde de la hoja en la Portada: bajo los controles ya subidos. */
    fun sheetTop(error: Boolean, density: Density): Float? {
        val l = lower ?: return null
        val shift = lowerShift(error, density) ?: return null
        return l.bottom + shift + with(density) { 8.dp.toPx() }
    }
}

/** Espacio entre el final de la portada a todo el ancho y lo que sigue. */
private val ART_GAP = 16.dp
private val WAVE_GAP = 8.dp

/** Se coloca solo con [alpha] > 0 (así, invisible, no recibe toques) y se funde con ella; leerla solo recoloca. */
private fun Modifier.fadePlaced(alpha: () -> Float) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) {
        val a = alpha()
        if (a > 0f) placeable.placeWithLayer(0, 0) { this.alpha = a }
    }
}

@Composable
private fun SongInfo(
    song: Song,
    details: DetailsState,
    statsAlpha: () -> Float,
    modifier: Modifier = Modifier,
    favorite: (@Composable (Song) -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth()) {
        // El corazón a la derecha de título y artista; viaja con ellos sobre la portada a todo el ancho.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (favorite != null) {
                Spacer(Modifier.width(8.dp))
                favorite(song)
            }
        }
        Spacer(Modifier.height(12.dp))
        val ready = (details as? DetailsState.Ready)?.details
        val views = ready?.viewCount?.takeIf { it >= 0 } ?: song.viewCount.takeIf { it >= 0 }
        // Con la portada a todo el ancho, vistas y likes se apartan: título y artista quedan solos sobre ella.
        // Las vistas y likes son de la subida que suena, no de la original: la píldora lo deja claro.
        if (ready?.alternative == true) {
            AlternativeBadge(Modifier.graphicsLayer { alpha = statsAlpha() })
            Spacer(Modifier.height(10.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.graphicsLayer { alpha = statsAlpha() }) {
            if (views != null) Stat(R.drawable.ic_views, viewsLabel(views))
            // Los likes solo existen al abrir la canción: entran con un fundido cuando llegan.
            AnimatedVisibility(visible = ready != null && ready.likeCount >= 0, enter = fadeIn(tween(400))) {
                val likes = ready?.likeCount ?: 0
                Stat(
                    R.drawable.ic_like,
                    pluralStringResource(R.plurals.likes, likes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), formatCount(likes)),
                )
            }
        }
    }
}

@Composable
private fun Stat(icon: Int, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        // Una línea: sin sitio, partido letra a letra crecía en vertical y le quitaba el alto a la portada.
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/**
 * Cambio de canción con el eje compartido de Material: 30 dp de recorrido, la saliente se desvanece en el primer 30 %
 * y la entrante aparece en el resto. Dos huecos fijos se turnan: la canción nueva entra en el hueco ya compuesto
 * en vez de crear nodos nuevos (con AnimatedContent eso costaba ~60 ms en el primer frame de cada cambio).
 */
@Composable
private fun SongSwap(song: Song, forward: Boolean, animate: () -> Boolean, modifier: Modifier, content: @Composable (Song) -> Unit) {
    // El segundo hueco nace en el primer cambio: al abrir el detalle solo se compone una copia.
    val slots = remember { mutableStateListOf<Song?>(song, null) }
    var front by remember { mutableIntStateOf(0) }
    var direction by remember { mutableFloatStateOf(1f) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(song) {
        // Misma canción con datos nuevos: se actualiza en su sitio, sin animar.
        if (slots[front]?.url == song.url) return@LaunchedEffect run { slots[front] = song }
        direction = if (forward) 1f else -1f
        front = 1 - front
        slots[front] = song
        // Oculto, el cambio es inmediato: al abrir el detalle ya muestra la canción nueva.
        if (!animate()) return@LaunchedEffect progress.snapTo(1f)
        progress.snapTo(0f)
        progress.animateTo(1f, tween(SONG_CHANGE_MS, easing = FastOutSlowInEasing))
    }
    Box(modifier) {
        for (slot in 0..1) {
            val shown = slots[slot] ?: continue
            val isFront = slot == front
            Box(
                Modifier
                    .fillMaxSize()
                    .then(if (isFront) Modifier else Modifier.clearAndSetSemantics {}) // el hueco oculto no se anuncia
                    .graphicsLayer {
                        val p = progress.value
                        val shift = SONG_SHIFT.toPx() * direction
                        // Sin capa aparte al desvanecerse: recortaría la portada a todo el ancho.
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        if (isFront) {
                            alpha = ((p - 0.3f) / 0.7f).coerceIn(0f, 1f)
                            translationY = shift * (1f - p)
                        } else {
                            alpha = (1f - p / 0.3f).coerceIn(0f, 1f)
                            translationY = -shift * p
                        }
                    },
            ) { content(shown) }
        }
    }
}

private const val SONG_CHANGE_MS = 300
private val SONG_SHIFT = 30.dp

@Preview(name = "Oscuro", showSystemUi = true)
@Composable
private fun PlayerScreenDarkPreview() = PlayerScreenPreview(darkTheme = true, mix = 0f)

@Preview(name = "Claro", showSystemUi = true)
@Composable
private fun PlayerScreenLightPreview() = PlayerScreenPreview(darkTheme = false, mix = 0f)

@Preview(name = "Oscuro · lista del mix", showSystemUi = true)
@Composable
private fun PlayerScreenMixPreview() = PlayerScreenPreview(darkTheme = true, mix = 2f)

@Composable
private fun PlayerScreenPreview(darkTheme: Boolean, mix: Float) {
    val seed = Song("seed", "De música ligera", "Soda Stereo", 212, viewCount = 389_000_000)
    val state = PlayerUiState(
        song = seed,
        details = DetailsState.Ready(SongDetails("", likeCount = 2_100_000, viewCount = 389_000_000)),
        isPlaying = true,
        isLoading = false,
        positionMs = 74_000,
        durationMs = 212_000,
        levels = List(32) { (1f - it / 40f) * (0.5f + ((it * 37) % 10) / 20f) },
        autoNext = true,
        hasNext = true,
        canAutoNext = true,
        mix = listOf(seed) + List(6) { Song("url$it", "Canción $it", "Artista $it", 200L + it) },
        mixIndex = 0,
        mixSeedTitle = seed.title,
        mixLoading = true,
    )
    LiroTheme(darkTheme = darkTheme) {
        PlayerScreen(
            state = state,
            levels = { state.levels },
            positionMs = { state.positionMs },
            animateSongChange = { true },
            mix = { mix },
            mixNestedScroll = object : NestedScrollConnection {},
            onMixAnchor = {},
            onMixSongClick = {},
            darkTheme = darkTheme,
            onBack = {},
            onToggleTheme = {},
            downloadState = DownloadState.Downloading(0.6f),
            downloadArmed = false,
            onDownloadClick = {},
            onCancelDownload = {},
            onPlayPause = {},
            onPrevious = {},
            onNext = {},
            onToggleRepeat = {},
            onToggleAutoNext = {},
            onSeek = {},
            onRetry = {},
            onToggleMiniCompact = {},
            onClose = {},
        )
    }
}
