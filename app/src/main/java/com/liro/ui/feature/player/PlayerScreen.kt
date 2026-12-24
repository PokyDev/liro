package com.liro.ui.feature.player

import android.view.TextureView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.liro.R
import com.liro.model.DownloadState
import com.liro.model.Song
import com.liro.model.SongDetails
import com.liro.ui.components.Artwork
import com.liro.ui.components.ClipHost
import com.liro.ui.components.ClipSurface
import com.liro.ui.components.ClipToggle
import com.liro.ui.components.ClipToggleWidth
import com.liro.ui.components.ClipErrorNotice
import com.liro.ui.components.DownloadControls
import com.liro.ui.components.HeaderBar
import com.liro.ui.components.ImmersiveButton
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
import com.liro.ui.theme.Charcoal
import com.liro.ui.theme.ImmersiveTheme
import com.liro.ui.theme.LiroTheme
import androidx.compose.ui.util.lerp as lerpFloat
import kotlin.math.abs

@Composable
fun PlayerRoute(
    /** Fuera de pantalla sigue compuesto (así abre sin componer): no lee el espectro ni anima los cambios de canción. */
    visible: () -> Boolean,
    /** Dónde se pinta el videoclip ahora. */
    clipHost: () -> ClipHost,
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
    val state by remember { derivedStateOf { live.value.copy(levels = emptyList(), positionMs = 0, clipProgress = null) } }
    // El videoclip solo se decodifica con la app en pantalla.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, viewModel) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.onAppVisible(true)
            try {
                snapshotFlow { visible() }.collect(viewModel::onDetailVisible)
            } finally {
                viewModel.onAppVisible(false)
            }
        }
    }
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
        onToggleImmersive = viewModel::onToggleImmersive,
        onVideoModeSelected = viewModel::onVideoModeSelected,
        clipHost = clipHost,
        clipProgress = { live.value.clipProgress },
        onAttachClip = viewModel::attachClip,
        onDetachClip = viewModel::detachClip,
        modifier = modifier,
    )
}

/**
 * El detalle tiene tres anclas, [mix] de 0 a 2. 0: el reproductor, con la portada o el videoclip a pantalla llena detrás de
 * todo (o enteros sobre el fondo, sin modo inmersivo), siempre oscuro, y el borde de la hoja del mix asomando abajo.
 * 1: la imagen se recoge en un cuadro a todo el ancho bajo el header y se funde con el fondo por arriba y por abajo; título y artista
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
    onToggleImmersive: () -> Unit = {},
    onVideoModeSelected: (Boolean) -> Unit = {},
    clipHost: () -> ClipHost = { ClipHost.DETAIL },
    clipProgress: () -> Float? = { null },
    onAttachClip: (TextureView) -> Unit = {},
    onDetachClip: (TextureView) -> Unit = {},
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
    val background = MaterialTheme.colorScheme.background
    // El reproductor se ve oscuro también con la app en claro. Los colores cambian a medio camino, con todo ello fundido; con
    // la app en oscuro ya valen, y cambiarlos recompondría la pantalla entera a mitad del gesto.
    val darkScheme by remember(darkTheme) { derivedStateOf { darkTheme || mix() < 0.5f } }
    val recolor = { if (darkTheme) 1f else (abs(mix() - 0.5f) / 0.15f).coerceIn(0f, 1f) }
    val sheetCover = { ((mix() - 0.35f) / 0.3f).coerceIn(0f, 1f) }
    val swap = rememberSongSwap(song, forward, animateSongChange)
    val error = state.details is DetailsState.Error
    Box(
        modifier
            .fillMaxSize()
            .onPlaced {
                geo.root = it
                geo.rootSize = it.size
            }
            .drawBehind { drawRect(lerpColor(Charcoal, background, mix().coerceIn(0f, 1f))) },
    ) {
        SongSwap(swap, Modifier.fillMaxSize(), image = true) { shown ->
            // El clip es de la canción actual: la saliente se va con su portada.
            val current = shown.url == song.url
            Backdrop(
                song = shown,
                state = state,
                current = current,
                geo = geo,
                mix = { mix().coerceIn(0f, 1f) },
                background = background,
                clipActive = { current && clipHost() == ClipHost.DETAIL },
                onAttachClip = onAttachClip,
                onDetachClip = onDetachClip,
            )
        }
        ImmersiveTheme(darkScheme) { Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                // Se funde al subir la lista y deja de recibir toques: arriba queda el mini-player.
                HeaderBar(Modifier.padding(horizontal = 8.dp).fadePlaced { recolor() * (1f - ((mix() - 1f) / 0.5f).coerceIn(0f, 1f)) }) {
                    var barWidth by remember { mutableIntStateOf(0) }
                    var actionsWidth by remember { mutableIntStateOf(0) }
                    Box(Modifier.fillMaxWidth().onSizeChanged { barWidth = it.width }) {
                        Row {
                            IconButton(onClick = onBack) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_arrow_down),
                                    contentDescription = stringResource(R.string.player_hide),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            // Al subir la hoja la imagen va siempre a su cuadro: ahí el modo no se nota.
                            ImmersiveButton(
                                state.immersive,
                                onToggleImmersive,
                                Modifier.fadePlaced { 1f - (mix() / 0.5f).coerceIn(0f, 1f) },
                            )
                        }
                        ClipToggle(
                            state = state.clipButton,
                            video = state.videoMode,
                            progress = clipProgress,
                            onSelect = onVideoModeSelected,
                            // Centrado; al descargar entra la X de cancelar y se aparta lo justo: con 360 dp cabe entre los
                            // botones de los dos lados sin hueco de sobra.
                            modifier = Modifier.align(Alignment.Center).offset {
                                val end = (barWidth + ClipToggleWidth.roundToPx()) / 2
                                IntOffset((barWidth - actionsWidth - end).coerceAtMost(0), 0)
                            },
                        )
                        Row(Modifier.align(Alignment.CenterEnd).onSizeChanged { actionsWidth = it.width }) {
                            DownloadControls(downloadState, downloadArmed, onDownloadClick, onCancelDownload)
                            ThemeToggleButton(darkTheme, onToggleTheme)
                        }
                    }
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .padding(innerPadding)
                    // Mientras sube la lista, el reproductor se desvanece. Sin capa aparte (ModulateAlpha): título y controles
                    // se salen de la columna al subir y una capa los recortaría.
                    .graphicsLayer {
                        alpha = recolor() * (1f - ((mix() - 1f) / 0.6f).coerceIn(0f, 1f))
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
                    .fillMaxSize()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = MixPeekHeight + 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Los datos cambian con un desplazamiento vertical, como pasar de un video a otro en un feed; la imagen, detrás,
                // se funde a la vez. Los controles quedan fijos: el dedo sigue sobre Siguiente para tocar varias veces seguidas.
                SongSwap(swap, Modifier.weight(1f).fillMaxWidth().graphicsLayer { clip = mix() == 0f }) { shown ->
                    // Cada copia mide lo suyo: durante un cambio de canción las dos se desplazan por separado.
                    var infoSlot by remember { mutableStateOf<Rect?>(null) }
                    val current = shown.url == song.url
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        // Entre el header y el título no hay nada: se ve la imagen.
                        ImageArea(
                            notice = state.clipNotice.takeIf { current },
                            onDoubleTap = { if (mix() == 0f) onToggleImmersive() }.takeIf { current },
                            alpha = { 1f - mix().coerceIn(0f, 1f) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .onGloballyPositioned { if (current) geo.free = geo.boundsOf(it) },
                        )
                        Spacer(Modifier.height(24.dp))
                        // Los detalles (likes) son de la canción actual: la saliente no los muestra.
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned { infoSlot = geo.boundsOf(it) },
                        ) {
                            SongInfo(
                                song = shown,
                                details = if (current) state.details else DetailsState.Loading,
                                statsAlpha = { 1f - mix().coerceIn(0f, 1f) },
                                favorite = songFavorite,
                                // Con la portada a todo el ancho, título y artista bajan sobre su borde inferior.
                                modifier = Modifier.graphicsLayer {
                                    val m = mix().coerceIn(0f, 1f)
                                    val info = if (m > 0f) infoSlot else null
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
        } }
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
                clip = if (state.clipWanted) {
                    { ClipSurface({ clipHost() == ClipHost.DETAIL_MINI }, onAttachClip, onDetachClip, it) }
                } else {
                    null
                },
                clipAspect = state.clipAspect,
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
            immersive = darkScheme,
            cover = sheetCover,
            edgeAlpha = recolor,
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
        val sheetColor = MaterialTheme.colorScheme.surfaceContainerLow
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsBottomHeight(WindowInsets.navigationBars)
                .drawBehind { drawRect(sheetColor, alpha = sheetCover()) },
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
    /** Lo que queda libre entre el header y el título de la canción actual. */
    var free by mutableStateOf<Rect?>(null)
    var lower by mutableStateOf<Rect?>(null)
    var waveHeight by mutableIntStateOf(0)

    fun boundsOf(of: LayoutCoordinates): Rect? {
        val r = root ?: return null
        if (!r.isAttached || !of.isAttached) return null
        return r.localBoundingBoxOf(of, clipBounds = false)
    }

    fun width(): Float = rootSize.width.toFloat()

    /** Lado del cuadro que cubre toda la pantalla. */
    fun side(): Float = maxOf(rootSize.width, rootSize.height).toFloat()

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

/** Espacio entre la portada y lo que tiene al lado: los datos si va a todo el ancho, el header si se ve entera. */
private val ART_GAP = 16.dp
private val WAVE_GAP = 8.dp

/**
 * La imagen de fondo del detalle: la portada y, detrás de ella, el videoclip. Vive en un cuadro tan ancho como la pantalla que
 * se amplía hasta cubrirla entera (los lados quedan fuera) y, con [mix] de 0 a 1, se recoge en su sitio bajo el header.
 * Sin modo inmersivo, los dos se ven enteros en el hueco entre el header y el título.
 * Apartar la portada es lo que enseña el video: en audio sigue corriendo debajo, y verlo es inmediato.
 */
@Composable
private fun Backdrop(
    song: Song,
    state: PlayerUiState,
    current: Boolean,
    geo: DetailGeometry,
    mix: () -> Float,
    background: Color,
    clipActive: () -> Boolean,
    onAttachClip: (TextureView) -> Unit,
    onDetachClip: (TextureView) -> Unit,
) {
    // Respira con la música: un poco más grande mientras suena. Llenando la pantalla nunca baja de 1: asomarían los bordes.
    // Entera, la portada respira desde su propio centro (desde el de la pantalla se metía bajo el header) y el video no.
    val breath by animateFloatAsState(
        targetValue = if (state.isPlaying) PLAYING_SCALE else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow),
        label = "artworkScale",
    )
    val clipAlpha by animateFloatAsState(if (current && state.clipShown) 1f else 0f, tween(CLIP_FADE_MS), label = "clip")
    // Al cambiar de canción, la saliente se va con su último fotograma: se queda hasta fundirse.
    val clipFading by remember { derivedStateOf { clipAlpha > 0f } }
    val fill by animateFloatAsState(if (state.immersive) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow), label = "imageFill")
    // El hueco cambia con las líneas del título: la canción saliente conserva el suyo.
    var free by remember { mutableStateOf<Rect?>(null) }
    if (current) free = geo.free
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .graphicsLayer {
                    val m = mix()
                    scaleX = lerpFloat(geo.side() / size.width * lerpFloat(1f, breath.coerceAtLeast(1f), fill), 1f, m)
                    scaleY = scaleX
                    translationY = m * (geo.artBottom() - size.height / 2f - geo.rootSize.height / 2f)
                    clip = true
                }
                // Con la imagen entera, header y título ya están sobre el fondo: sin velo.
                .fadeToBackground(background, mix) { fill },
            contentAlignment = Alignment.Center,
        ) {
            if ((current && state.clipReady) || clipFading) {
                // La canción saliente ya no tiene proporción ni franjas: conserva las suyas.
                var aspect by remember { mutableFloatStateOf(16f / 9f) }
                var bar by remember { mutableFloatStateOf(0f) }
                if (current && state.clipReady) {
                    state.clipAspect?.let { aspect = it }
                    bar = state.clipLetterbox
                }
                ClipSurface(
                    active = clipActive,
                    keepScreenOn = current && state.clipShown && state.isPlaying,
                    onAttach = onAttachClip,
                    onDetach = onDetachClip,
                    modifier = Modifier
                        .aspectRatio(aspect, matchHeightConstraintsFirst = aspect < 1f)
                        .graphicsLayer {
                            val m = mix()
                            val box = geo.width()
                            // Un píxel de la pantalla, en el cuadro sin ampliar.
                            val px = box / geo.side()
                            val cover = clipCover(size.width, size.height, bar, lerpFloat(box * px, box, m), box)
                            val area = free
                            val f = if (area == null) 1f else lerpFloat(fill, 1f, m)
                            val fit = if (area == null) cover else minOf(box / size.width, area.height / size.height) * px
                            scaleX = lerpFloat(fit, cover, f)
                            scaleY = scaleX
                            if (area != null) translationY = (1f - f) * (area.center.y - geo.rootSize.height / 2f) * px
                            alpha = if (f >= 1f) 1f else clipAlpha.coerceAtLeast(0.01f)
                            // En audio, una portada que no llena no lo taparía: se encoge detrás de ella. Sigue dibujándose
                            // (alpha nunca 0): si no, la TextureView deja de consumir fotogramas y alternar no sería inmediato.
                            if (area != null && f < 1f && clipAlpha == 0f) {
                                scaleX = artworkScale(area.width, area.height, geo.side(), f) / 2f
                                scaleY = scaleX
                            }
                            // Tampoco al verlo entero se enseñan las franjas: sobre el fondo se notaría el corte.
                            shape = WithoutBars(bar)
                            clip = bar > 0f
                        },
                )
            }
            // Su fondo mientras carga también es oscuro: con la app en claro asomaba un filo en las esquinas redondeadas.
            ImmersiveTheme(true) {
                Artwork(
                    // La de la red antes que la descargada: las guardadas hasta la 1.7 son pequeñas.
                    url = song.artworkUrl ?: song.shownArtwork,
                    placeholderUrl = song.shownThumbnail,
                    px = LocalWindowInfo.current.containerSize.let { maxOf(it.width, it.height, 1) },
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        alpha = 1f - clipAlpha
                        val area = free ?: return@graphicsLayer
                        val f = lerpFloat(fill, 1f, mix())
                        if (f >= 1f) return@graphicsLayer
                        val side = geo.side()
                        val gap = ART_GAP.toPx() // aire bajo el header; hacia el título ya lo hay
                        scaleX = artworkScale(area.width, area.height - gap, side, f) * lerpFloat(breath / PLAYING_SCALE, 1f, f)
                        scaleY = scaleX
                        val px = size.width / side
                        translationY = (1f - f) * (area.center.y + gap / 2f - geo.rootSize.height / 2f) * px
                        // El radio se ve de 24 dp aunque la capa esté escalada.
                        shape = RoundedCornerShape(24.dp.toPx() * (1f - f) * px / scaleX)
                        clip = true
                    },
                )
            }
        }
    }
}

/**
 * Cuánto ampliar un video de [width] × [height] para que cubra [needWidth] × [needHeight] sin enseñar las franjas negras que
 * ya trae ([bar] del alto, arriba y abajo).
 */
internal fun clipCover(width: Float, height: Float, bar: Float, needWidth: Float, needHeight: Float): Float =
    maxOf(needWidth / width, needHeight / (height * (1f - 2 * bar)))

/**
 * Escala de la portada, que a 1 cubre un cuadro de [side]: con [fill] 0 cabe entera en [width] × [height]; con 1, llena.
 */
internal fun artworkScale(width: Float, height: Float, side: Float, fill: Float): Float =
    lerpFloat(minOf(width, height) / side, 1f, fill)

/** Rectángulo y no un trazado (GenericShape): recortar un video con un trazado cuesta una pasada más en cada fotograma. */
private class WithoutBars(private val bar: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
        Outline.Rectangle(Rect(0f, size.height * bar, size.width, size.height * (1f - bar)))
}

/** Lo que queda libre sobre la imagen: el doble toque que alterna el modo inmersivo (TalkBack tiene el botón del header) y, si el clip falla, el aviso. */
@Composable
private fun ImageArea(notice: ClipNotice?, onDoubleTap: (() -> Unit)?, alpha: () -> Float, modifier: Modifier) {
    // Se recuerda para que el fundido de salida conserve el texto.
    var lastNotice by remember { mutableStateOf<ClipNotice?>(null) }
    if (notice != null) lastNotice = notice
    val noticeAlpha by animateFloatAsState(
        if (notice != null) 1f else 0f,
        tween(CLIP_FADE_MS),
        label = "clipNotice",
        finishedListener = { if (it == 0f) lastNotice = null },
    )
    val toggle by rememberUpdatedState(onDoubleTap)
    val gesture = if (onDoubleTap == null) Modifier else Modifier.pointerInput(Unit) { detectTapGestures(onDoubleTap = { toggle?.invoke() }) }
    Box(modifier.then(gesture), contentAlignment = Alignment.Center) {
        lastNotice?.let {
            ClipErrorNotice(
                it.error,
                it.until,
                Modifier.aspectRatio(1f, matchHeightConstraintsFirst = true).graphicsLayer {
                    this.alpha = noticeAlpha * alpha()
                    shape = RoundedCornerShape(24.dp)
                    clip = true
                },
            )
        }
    }
}

/**
 * El velo que deja leer lo que va encima de la imagen. A pantalla llena ([mix] 0) es oscuro: bajo el header y del título hacia
 * abajo, con fuerza [strength]. En el cuadro bajo el header (1), un fundido al fondo del tema. Entre los dos se interpola uno
 * solo: cruzando dos, a medio camino se veía el borde de la imagen.
 */
private fun Modifier.fadeToBackground(background: Color, mix: () -> Float, strength: () -> Float) = drawWithContent {
    drawContent()
    val m = mix()
    val color = lerpColor(Charcoal, background, m)
    // Cada parada: posición y opacidad a pantalla llena, y en el cuadro.
    fun stop(at: Float, alpha: Float, atSlide: Float, alphaSlide: Float) =
        lerpFloat(at, atSlide, m) to color.copy(alpha = lerpFloat(alpha, alphaSlide, m))
    val s = strength()
    drawRect(
        Brush.verticalGradient(
            // Medidos sobre blanco: iconos y título pasan de 3:1; del artista hacia abajo, de 4,5:1.
            stop(0f, 0.65f * s, 0f, 0.9f),
            stop(0.115f, 0.52f * s, 0.24f, 0.8f),
            stop(0.26f, 0f, 0.45f, 0f),
            stop(0.41f, 0.52f * s, 0.6f, 0.425f),
            stop(0.52f, 0.76f * s, 0.75f, 0.85f),
            stop(1f, 0.9f * s, 1f, 1f),
            endY = size.height,
        ),
    )
}

private const val PLAYING_SCALE = 1.04f
private const val CLIP_FADE_MS = 300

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
        // Con el hueco reservado: al llegar los datos, ni el título ni la portada (sin modo inmersivo) saltan.
        Row(
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.heightIn(min = 20.dp).graphicsLayer { alpha = statsAlpha() },
        ) {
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
private fun rememberSongSwap(song: Song, forward: Boolean, animate: () -> Boolean): SongSwapState {
    val swap = remember { SongSwapState(song) }
    LaunchedEffect(song) {
        // Misma canción con datos nuevos: se actualiza en su sitio, sin animar.
        if (swap.slots[swap.front]?.url == song.url) return@LaunchedEffect run { swap.slots[swap.front] = song }
        swap.direction = if (forward) 1f else -1f
        swap.front = 1 - swap.front
        swap.slots[swap.front] = song
        // Oculto, el cambio es inmediato: al abrir el detalle ya muestra la canción nueva.
        if (!animate()) return@LaunchedEffect swap.progress.snapTo(1f)
        swap.progress.snapTo(0f)
        swap.progress.animateTo(1f, tween(SONG_CHANGE_MS, easing = FastOutSlowInEasing))
    }
    return swap
}

/** La imagen y los datos se pintan aparte, pero cambian a la vez. */
@Stable
private class SongSwapState(song: Song) {
    // El segundo hueco nace en el primer cambio: al abrir el detalle solo se compone una copia.
    val slots = mutableStateListOf<Song?>(song, null)
    var front by mutableIntStateOf(0)
    var direction by mutableFloatStateOf(1f)
    val progress = Animatable(1f)
}

/** [image]: la nueva se funde encima de la anterior sin moverse; desplazada, dejaría ver el fondo en los bordes. */
@Composable
private fun SongSwap(swap: SongSwapState, modifier: Modifier, image: Boolean = false, content: @Composable (Song) -> Unit) {
    Box(modifier) {
        for (slot in 0..1) {
            val shown = swap.slots[slot] ?: continue
            val isFront = slot == swap.front
            Box(
                Modifier
                    .fillMaxSize()
                    .zIndex(if (isFront) 1f else 0f)
                    .then(if (isFront) Modifier else Modifier.clearAndSetSemantics {}) // el hueco oculto no se anuncia
                    .graphicsLayer {
                        val p = swap.progress.value
                        if (image) {
                            alpha = if (isFront) p else if (p < 1f) 1f else 0f
                            return@graphicsLayer
                        }
                        val shift = SONG_SHIFT.toPx() * swap.direction
                        // Sin capa aparte al desvanecerse: recortaría el título sobre la portada a todo el ancho.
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
        clipButton = ClipButtonState.AVAILABLE,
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
