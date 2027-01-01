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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.wrapContentHeight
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
import androidx.compose.ui.geometry.lerp as lerpRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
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
import com.liro.model.LyricLine
import com.liro.model.Lyrics
import com.liro.model.Song
import com.liro.model.SongDetails
import com.liro.ui.components.Artwork
import com.liro.ui.components.ClipHost
import com.liro.ui.components.ClipSurface
import com.liro.ui.components.ClipToggle
import com.liro.ui.components.ClipErrorNotice
import com.liro.ui.components.DownloadControls
import com.liro.ui.components.FavoriteButton
import com.liro.ui.components.FullscreenButton
import com.liro.ui.components.HeaderBar
import com.liro.ui.components.ImmersiveButton
import com.liro.ui.components.LyricsButton
import com.liro.ui.components.MiniPlayer
import com.liro.ui.components.ModeToggle
import com.liro.ui.components.PlayPauseButton
import com.liro.ui.components.SkipButton
import com.liro.ui.components.Waveform
import com.liro.ui.components.AlternativeBadge
import com.liro.ui.components.PlaybackIssueNotice
import com.liro.ui.components.Progress
import com.liro.ui.components.Stat
import com.liro.ui.components.shrinkToFit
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
    /** El usuario pidió pantalla completa; [landscape]: la pantalla ya giró y el layout es el horizontal. */
    fullscreen: Boolean,
    landscape: Boolean,
    onToggleFullscreen: () -> Unit,
    /** El corazón de las filas del mix; recibe si se oculta. */
    favorite: (@Composable (Song, hidden: Boolean) -> Unit)? = null,
    /** Descargar y el corazón, en la fila de vistas y likes. */
    songActions: @Composable (Song, iconSize: Dp) -> Unit = { _, _ -> },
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
        onSheetTravel = { mixSheet.stepPx = it / 2f },
        onMixSongClick = viewModel::onMixSongClick,
        onMixReorder = viewModel::onReorder,
        darkTheme = darkTheme,
        onBack = onBack,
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
        songActions = songActions,
        onToggleImmersive = viewModel::onToggleImmersive,
        fullscreen = fullscreen,
        landscape = landscape,
        onToggleFullscreen = onToggleFullscreen,
        onVideoModeSelected = viewModel::onVideoModeSelected,
        onToggleLyrics = viewModel::onToggleLyrics,
        onRetryLyrics = viewModel::onRetryLyrics,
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
 * En pantalla completa ([landscape]) la imagen y la hoja son las mismas y no se vuelven a crear (el video no se corta): cambia
 * lo que va encima ([FullscreenControls]) y de 0 se pasa a 2, sin la portada en medio.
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
    onMixReorder: (List<String>) -> Unit = {},
    darkTheme: Boolean,
    onBack: () -> Unit,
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
    songActions: @Composable (Song, iconSize: Dp) -> Unit = { _, _ -> },
    onToggleImmersive: () -> Unit = {},
    fullscreen: Boolean = false,
    landscape: Boolean = false,
    onToggleFullscreen: () -> Unit = {},
    /** Cuánto recorre la hoja en pantalla completa, para que siga al dedo. */
    onSheetTravel: (Float) -> Unit = {},
    /** Devuelve si se acepta: si no, la imagen vuelve a su sitio. */
    onVideoModeSelected: (Boolean) -> Boolean = { false },
    onToggleLyrics: () -> Unit = {},
    onRetryLyrics: () -> Unit = {},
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
    // En pantalla completa el borde se posa sobre la banda de controles; en vertical, abajo del todo.
    var bandHeight by remember { mutableIntStateOf(0) }
    val peekBase = with(density) {
        if (landscape) (MixPeekHeightWide + FullscreenBottomGap).toPx()
        else MixPeekHeight.toPx() + WindowInsets.navigationBars.getBottom(density)
    }
    // La banda cambia de alto en cada fotograma mientras entra la letra: nunca se lee al componer.
    val peekPx = { if (landscape) peekBase + bandHeight else peekBase }
    if (landscape) LaunchedEffect(peekBase) {
        snapshotFlow { (geo.rootSize.height - miniHeight - peekPx()).coerceAtLeast(1f) }.collect { onSheetTravel(it) }
    }
    val background = MaterialTheme.colorScheme.background
    // El reproductor se ve oscuro también con la app en claro. Los colores cambian a medio camino, con todo ello fundido; con
    // la app en oscuro ya valen, y cambiarlos recompondría la pantalla entera a mitad del gesto.
    val darkScheme by remember(darkTheme) { derivedStateOf { darkTheme || mix() < 0.5f } }
    val recolor = { if (darkTheme) 1f else (abs(mix() - 0.5f) / 0.15f).coerceIn(0f, 1f) }
    val sheetCover = { ((mix() - 0.35f) / 0.3f).coerceIn(0f, 1f) }
    val swap = rememberSongSwap(song, forward, animateSongChange)
    val error = state.details is DetailsState.Error
    // Al girar, lo de encima de la imagen es otro layout: entra con un fundido (al abrir el detalle, no).
    val turned = remember { booleanArrayOf(false) }
    val enter = remember(landscape) { Animatable(if (turned[0]) 0f else 1f).also { turned[0] = true } }
    LaunchedEffect(enter) { enter.animateTo(1f, tween(TURN_FADE_MS)) }
    val controls = rememberFullscreenVisibility(
        clipShown = landscape && state.clipShown,
        error = error,
        sheetOpen = mixTouched,
        playing = state.isPlaying,
    )
    // Lo que se ve de los controles en pantalla completa: ocultos, vuelven a la vista al tirar de la hoja.
    val controlsAlpha = { enter.value * controls.alpha.value }
    // 0: los controles; 1: la letra en su sitio. Una sola animación para los dos layouts: al girar sigue como estaba.
    val lyricsAnim = remember { Animatable(if (state.lyricsShown) 1f else 0f) }
    LaunchedEffect(state.lyricsShown) {
        lyricsAnim.animateTo(if (state.lyricsShown) 1f else 0f, tween(LYRICS_MS, easing = FastOutSlowInEasing))
    }
    val lyrics = { if (landscape) 0f else lyricsAnim.value }
    // En pantalla completa no tapa los controles: los aparta a la derecha.
    val wideLyrics = { if (landscape) lyricsAnim.value else 0f }
    // Donde empieza la letra. Se queda donde estaba el título al abrirla: si la siguiente canción lo tiene más largo, no salta.
    var lyricsTop by remember { mutableStateOf<Float?>(null) }
    val fill = animateFloatAsState(if (state.immersive) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow), label = "imageFill")
    val slide = rememberClipSlide(state.videoMode)
    val slideModifier = Modifier.clipSlideGesture(
        slide = slide,
        // Con la hoja subida la imagen está en su cuadro y lo horizontal no es de ella.
        enabled = !mixTouched && (state.clipButton == ClipButtonState.AVAILABLE || state.clipButton == ClipButtonState.LOADING),
        ready = state.clipReady && state.clipAspect != null,
        video = state.videoMode,
        width = geo::width,
        onSelect = onVideoModeSelected,
    )
    // Lo que sale se va en la primera mitad y lo que entra llega en el resto: los textos no se pisan.
    val controlsShown = { 1f - (lyrics() / 0.5f).coerceIn(0f, 1f) }
    // Fuera de la capa que se funde: dentro, recortaría lo que baja.
    val lyricsShift = Modifier.graphicsLayer { translationY = lyrics() * LYRICS_SHIFT.toPx() }
    val waveLevels = { if (controlsShown() > 0f) levels() else emptyList() } // tapadas por la letra, las ondas no se animan
    val lyricsComposed by remember { derivedStateOf { lyricsAnim.value > 0f } }
    val toggleLyrics = {
        if (mix() > 0f) onMixAnchor(0) // desde la portada con la lista asomando
        onToggleLyrics()
    }
    val header = @Composable {
        PlayerHeader(
            state = state,
            fullscreen = fullscreen,
            landscape = landscape,
            // Al subir la hoja la imagen va siempre a su cuadro: ahí el modo no se nota, y a pantalla completa no se entra.
            modesAlpha = { if (landscape) 1f else 1f - (mix() / 0.5f).coerceIn(0f, 1f) },
            clipProgress = clipProgress,
            clipPosition = { slide.value },
            onBack = onBack,
            onToggleImmersive = onToggleImmersive,
            onToggleFullscreen = onToggleFullscreen,
            onVideoModeSelected = { onVideoModeSelected(it) },
            onToggleLyrics = toggleLyrics,
        )
    }
    val buttons = @Composable { size: ButtonsSize ->
        PlayerButtons(
            state = state,
            size = size,
            onPlayPause = onPlayPause,
            onPrevious = {
                forward = false
                onPrevious()
            },
            onNext = {
                forward = true
                onNext()
            },
            onToggleRepeat = onToggleRepeat,
            onToggleAutoNext = onToggleAutoNext,
        )
    }
    Box(
        modifier
            .fillMaxSize()
            .then(if (landscape) Modifier.watchTouches(controls) else Modifier)
            .then(slideModifier)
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
                mix = { if (landscape) 0f else mix().coerceIn(0f, 1f) },
                landscape = landscape,
                background = background,
                fill = { fill.value },
                slide = slide,
                // Con la letra abierta la imagen entera acaba antes que ella.
                bottom = { full ->
                    val top = lyricsTop
                    if (top == null) full else lerpFloat(full, top - with(density) { (LYRICS_LIFT + ART_GAP).toPx() }, lyrics())
                },
                lyrics = wideLyrics,
                clipActive = { current && clipHost() == ClipHost.DETAIL },
                onAttachClip = onAttachClip,
                onDetachClip = onDetachClip,
            )
        }
        if (landscape) ImmersiveTheme(true) {
            FullscreenControls(
                state = state,
                swap = swap,
                // La hoja las tapa al subir.
                alpha = { controlsAlpha() * (1f - mix().coerceIn(0f, 1f)) },
                lyrics = wideLyrics,
                positionMs = positionMs,
                onImageArea = { geo.free = geo.boundsOf(it) },
                onBandHeight = { bandHeight = it },
                onTap = { if (controls.hideable) controls.toggle() },
                onDoubleTap = { if (mix() == 0f) onToggleImmersive() },
                onSeek = onSeek,
                onRetry = onRetry,
                songActions = songActions,
                header = header,
                buttons = { buttons(ButtonsSize.SMALL) },
            )
        } else ImmersiveTheme(darkScheme) { Scaffold(
            modifier = Modifier.graphicsLayer { alpha = enter.value },
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                // Se funde al subir la lista y deja de recibir toques: arriba queda el mini-player.
                FadePlaced({ recolor() * (1f - ((mix() - 1f) / 0.5f).coerceIn(0f, 1f)) }) {
                    header()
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
                                .onGloballyPositioned { if (current) geo.free = geo.boundsOf(it) }
                                // La letra empieza más arriba que el título: el aviso sube con la imagen.
                                .padding(bottom = if (state.lyricsShown) LYRICS_LIFT + ART_GAP - INFO_GAP else 0.dp),
                        )
                        Spacer(Modifier.height(INFO_GAP))
                        // Los detalles (likes) son de la canción actual: la saliente no los muestra.
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned {
                                    infoSlot = geo.boundsOf(it)
                                    if (current) geo.info = infoSlot
                                },
                        ) { FadePlaced(controlsShown, lyricsShift) {
                            SongInfo(
                                song = shown,
                                details = if (current) state.details else DetailsState.Loading,
                                actions = { songActions(it, 24.dp) },
                                // Con la portada a todo el ancho, título y artista bajan sobre su borde inferior.
                                modifier = Modifier.graphicsLayer {
                                    val m = mix().coerceIn(0f, 1f)
                                    val info = if (m > 0f) infoSlot else null
                                    translationY = if (info == null) 0f else m * (geo.artBottom() + ART_GAP.toPx() - info.bottom)
                                },
                            )
                        } }
                    }
                }
                Spacer(Modifier.height(8.dp)) // los botones de la fila de arriba ya traen su aire
                // Barra y controles: con la portada a todo el ancho, las ondas se desvanecen y el resto sube justo bajo
                // la portada, para dejar sitio a la lista del mix.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { geo.lower = geo.boundsOf(it) },
                ) { FadePlaced(controlsShown, lyricsShift) {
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
                                waveLevels,
                                state.isPlaying,
                                Modifier
                                    .onSizeChanged { geo.waveHeight = it.height }
                                    .graphicsLayer { alpha = 1f - (mix() / 0.5f).coerceIn(0f, 1f) },
                            )
                            Spacer(Modifier.height(WAVE_GAP))
                            Progress(positionMs, state.durationMs, onSeek)
                        }
                        Spacer(Modifier.height(12.dp))
                        buttons(ButtonsSize.LARGE)
                    }
                } }
            }
        } }
        if (!lyricsComposed || landscape) {
            lyricsTop = null
        } else {
            if (lyricsTop == null) lyricsTop = geo.info?.top
            lyricsTop?.let { titleTop ->
                ImmersiveTheme(true) {
                    FadePlaced({ ((lyrics() - 0.5f) / 0.5f).coerceIn(0f, 1f) }) {
                        LyricsPanel(
                            state = state,
                            positionMs = positionMs,
                            onSeek = onSeek,
                            onRetryLyrics = onRetryLyrics,
                            onRetryPlayback = onRetry,
                            buttons = { buttons(ButtonsSize.COMPACT) },
                            veil = { fill.value },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = with(density) { titleTop.toDp() - LYRICS_LIFT - LyricsVeilRise }.coerceAtLeast(0.dp)),
                        )
                    }
                }
            }
        }
        // No depende de los controles: viendo el videoclip, ellos se ocultan y la letra se queda.
        if (landscape && lyricsComposed) ImmersiveTheme(true) {
            val entered = { ((wideLyrics() - 0.5f) / 0.5f).coerceIn(0f, 1f) }
            FadePlaced({ enter.value * entered() * (1f - mix().coerceIn(0f, 1f)) }) {
                LyricsSide(
                    state = state,
                    positionMs = positionMs,
                    onSeek = onSeek,
                    onRetryLyrics = onRetryLyrics,
                    onRetryPlayback = onRetry,
                    onTap = { if (controls.hideable) controls.toggle() },
                    progress = entered,
                    veil = { fill.value },
                )
            }
        }
        // Con la lista, arriba: el mismo mini-player de la barra. Tocarlo vuelve al reproductor.
        FadePlaced({ ((mix() - 1.5f) / 0.5f).coerceIn(0f, 1f) }) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .onSizeChanged { miniHeight = it.height }
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    // En pantalla completa no hay barra de estado que respetar.
                    .then(if (landscape) Modifier else Modifier.statusBarsPadding()),
            ) {
                MiniPlayer(
                    song = song,
                    isPlaying = state.isPlaying,
                    isLoading = state.isLoading && !state.isPlaying,
                    playEnabled = state.details !is DetailsState.Error,
                    levels = waveLevels,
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
                    wide = landscape,
                )
            }
        }
        // La hoja: medida una vez bajo el mini-player y desplazada en su capa, sin volver a medir mientras se arrastra.
        // Reproductor: solo asoma el borde. Portada: su borde queda justo bajo los controles y la lista asoma.
        // Lista: llega al mini-player.
        FadePlaced(controlsShown) { MixSheet(
            mix = state.mix,
            mixIndex = state.mixIndex,
            seedTitle = state.mixSeedTitle,
            loading = state.mixLoading,
            showList = showList,
            open = listOpen,
            nestedScroll = mixNestedScroll,
            onOpen = { onMixAnchor(2) },
            onSongClick = onMixSongClick,
            localCount = state.localCount,
            sourceName = state.sourceName,
            onReorder = onMixReorder,
            favorite = favorite,
            immersive = darkScheme,
            cover = sheetCover,
            edgeAlpha = {
                // Con los controles ocultos, el borde vuelve al tirar de él.
                recolor() * if (landscape) maxOf(controlsAlpha(), (mix() / 0.3f).coerceAtMost(1f)) else enter.value
            },
            wide = landscape,
            lyrics = { wideLyrics() * (1f - mix().coerceIn(0f, 1f)) },
            listPlaced = { !landscape || mix() > 0f },
            edgeEnabled = controls.shown,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = with(density) { miniHeight.toDp() })
                .graphicsLayer {
                    val m = mix()
                    val listTop = miniHeight.toFloat()
                    // Recién medida puede ser más baja que su borde: nunca por encima de la lista.
                    val peekTop = maxOf(listTop, listTop + size.height - peekPx())
                    if (landscape) {
                        translationY = lerpFloat(peekTop, listTop, m / 2f) - listTop
                        return@graphicsLayer
                    }
                    val coverTop = (geo.sheetTop(error, density) ?: ((listTop + peekTop) / 2f)).coerceIn(listTop, peekTop)
                    val top = if (m <= 1f) lerpFloat(peekTop, coverTop, m) else lerpFloat(coverTop, listTop, m - 1f)
                    translationY = top - listTop
                },
        ) }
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
internal class DetailGeometry {
    /** Solo se guarda al colocarse; se consulta después, en [boundsOf]. */
    var root: LayoutCoordinates? = null
    var rootSize by mutableStateOf(IntSize.Zero)
    /** Lo que queda libre entre el header y el título de la canción actual. */
    var free by mutableStateOf<Rect?>(null)
    /** Título, artista y botones de la canción actual. */
    var info by mutableStateOf<Rect?>(null)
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
/** Entre la imagen y el título. */
private val INFO_GAP = 24.dp
private val WAVE_GAP = 8.dp

/**
 * La imagen de fondo del detalle: la portada y, detrás de ella, el videoclip. Vive en un cuadro tan ancho como la pantalla que
 * se amplía hasta cubrirla entera (los lados quedan fuera) y, con [mix] de 0 a 1, se recoge en su sitio bajo el header.
 * Sin modo inmersivo, los dos se ven enteros en el hueco entre el header y el título.
 * En pantalla completa el video, si no llena, se ve entero en toda la pantalla: los controles van encima.
 * Apartar la portada es lo que enseña el video: en audio sigue corriendo debajo, y verlo es inmediato. Con el clip listo son dos
 * páginas que se deslizan juntas ([slide]); si el clip llega con el modo Video ya puesto, o cambia la canción, se funden.
 */
@Composable
private fun Backdrop(
    song: Song,
    state: PlayerUiState,
    current: Boolean,
    geo: DetailGeometry,
    mix: () -> Float,
    landscape: Boolean,
    background: Color,
    /** 1: la imagen llena la pantalla; 0: se ve entera. */
    fill: () -> Float,
    slide: ClipSlide,
    /** Hasta dónde llega la imagen entera, a partir del final de su hueco. */
    bottom: (Float) -> Float,
    /** En pantalla completa, 1 con la letra abierta: el video entero se recoge en el hueco que le deja. */
    lyrics: () -> Float,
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
    // Si hay video que enseñar; quién se ve lo dice [slide].
    val clipAlpha by animateFloatAsState(
        if (current && state.clipReady && state.clipAspect != null) 1f else 0f, tween(CLIP_FADE_MS), label = "clip",
    )
    // Al cambiar de canción, la saliente se va con su último fotograma: se queda hasta fundirse.
    val clipFading by remember { derivedStateOf { clipAlpha > 0f } }
    // El hueco cambia con las líneas del título: la canción saliente conserva el suyo.
    // Se lee solo en las capas: al entrar la letra cambia en cada fotograma.
    val free = remember { arrayOfNulls<Rect>(1) }
    val hole = {
        if (current) free[0] = geo.free
        free[0]?.let { it.copy(bottom = bottom(it.bottom)) }
    }
    // El ancho de la pantalla, en el cuadro sin ampliar: lo que recorre cada página.
    val page = { lerpFloat(geo.width() * geo.width() / geo.side(), geo.width(), mix()) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxWidth()
                // Cuadrada también en horizontal, donde sobresale por arriba y por abajo.
                .wrapContentHeight(unbounded = true)
                .aspectRatio(1f)
                .graphicsLayer {
                    val m = mix()
                    scaleX = lerpFloat(geo.side() / size.width * lerpFloat(1f, breath.coerceAtLeast(1f), fill()), 1f, m)
                    scaleY = scaleX
                    translationY = m * (geo.artBottom() - size.height / 2f - geo.rootSize.height / 2f)
                    clip = true
                }
                // Con la imagen entera, header y título ya están sobre el fondo: sin velo. En pantalla completa lo ponen los
                // controles, para irse con ellos.
                .fadeToBackground(background, mix) { if (landscape) 0f else fill() },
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
                            val root = geo.rootSize
                            val cover = clipCover(
                                size.width, size.height, bar, lerpFloat(root.width * px, box, m), lerpFloat(root.height * px, box, m),
                            )
                            val hole = hole()
                            val s = slide.value
                            val area = if (landscape) {
                                val full = Rect(0f, 0f, box, root.height.toFloat())
                                if (hole == null) full else lerpRect(full, hole, lyrics())
                            } else {
                                hole?.copy(left = 0f, right = box)
                            }
                            val f = if (area == null) 1f else lerpFloat(fill(), 1f, m)
                            val fit = if (area == null) cover else clipFit(size.width, size.height, bar, area.width, area.height) * px
                            scaleX = lerpFloat(fit, cover, f)
                            scaleY = scaleX
                            fun centerOn(at: Rect) {
                                translationX = (1f - f) * (at.center.x - box / 2f) * px
                                translationY = (1f - f) * (at.center.y - root.height / 2f) * px
                            }
                            if (area != null) centerOn(area)
                            alpha = if (f >= 1f) 1f else if (s > 0f) clipAlpha.coerceAtLeast(0.01f) else 0.01f
                            // En audio, una portada que no llena no lo taparía: se encoge detrás de ella. Sigue dibujándose
                            // (alpha nunca 0): si no, la TextureView deja de consumir fotogramas y alternar no sería inmediato.
                            if (hole != null && f < 1f && s == 0f) {
                                scaleX = artworkScale(hole.width, hole.height, geo.side(), f) / 2f
                                scaleY = scaleX
                                centerOn(hole)
                            }
                            // Tampoco al verlo entero se enseñan las franjas: sobre el fondo se notaría el corte.
                            val sliding = clipAlpha == 1f && s > 0f && s < 1f
                            // Solo mientras se desliza: en reposo, en audio, espera detrás de la portada (fuera de pantalla se pararía).
                            if (sliding) translationX += (1f - s) * page()
                            shape = Window(bar, if (sliding) page() / scaleX else Float.POSITIVE_INFINITY)
                            clip = bar > 0f || sliding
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
                        val s = slide.value
                        val apart = clipAlpha == 1f // ya hay video al lado: se desliza; si no, se funde
                        alpha = if (apart) (if (s < 1f) 1f else 0f) else 1f - clipAlpha * s
                        translationX = (slide.tug - if (apart) s else 0f) * page()
                        val area = hole()
                        val f = if (area == null) 1f else lerpFloat(fill(), 1f, mix())
                        if (area == null || f >= 1f) {
                            // Llenando la pantalla es más ancha que ella: sin recortarla, al irse taparía el video.
                            if (apart && s > 0f && s < 1f) {
                                shape = Window(0f, page())
                                clip = true
                            }
                            return@graphicsLayer
                        }
                        val side = geo.side()
                        val gap = if (landscape) 0f else ART_GAP.toPx() // aire bajo el header; hacia el título ya lo hay
                        scaleX = artworkScale(area.width, area.height - gap, side, f) * lerpFloat(breath / PLAYING_SCALE, 1f, f)
                        scaleY = scaleX
                        val px = size.width / side
                        translationX += (1f - f) * (area.center.x - geo.width() / 2f) * px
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

/** Cuánto ampliar un video para que quepa entero, sin contar sus franjas, en [width] × [height] disponibles. */
internal fun clipFit(width: Float, height: Float, bar: Float, maxWidth: Float, maxHeight: Float): Float =
    minOf(maxWidth / width, maxHeight / (height * (1f - 2 * bar)))

/**
 * Escala de la portada, que a 1 cubre un cuadro de [side]: con [fill] 0 cabe entera en [width] × [height]; con 1, llena.
 */
internal fun artworkScale(width: Float, height: Float, side: Float, fill: Float): Float =
    lerpFloat(minOf(width, height) / side, 1f, fill)

/**
 * Sin las franjas ([bar] del alto, arriba y abajo) y, centrado, no más ancho que [width].
 * Rectángulo y no un trazado (GenericShape): recortar un video con un trazado cuesta una pasada más en cada fotograma.
 */
private class Window(private val bar: Float, private val width: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val side = ((size.width - width) / 2f).coerceAtLeast(0f)
        return Outline.Rectangle(Rect(side, size.height * bar, size.width - side, size.height * (1f - bar)))
    }
}

/** Lo que queda libre sobre la imagen: el doble toque que alterna el modo inmersivo (TalkBack tiene el botón del header) y, si el clip falla, el aviso. */
@Composable
internal fun ImageArea(
    notice: ClipNotice?,
    onDoubleTap: (() -> Unit)?,
    alpha: () -> Float,
    modifier: Modifier,
    onTap: (() -> Unit)? = null,
) {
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
    val tap by rememberUpdatedState(onTap)
    val gesture = if (onDoubleTap == null) {
        Modifier
    } else {
        Modifier.pointerInput(Unit) { detectTapGestures(onDoubleTap = { toggle?.invoke() }, onTap = { tap?.invoke() }) }
    }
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
private const val TURN_FADE_MS = 250
private const val LYRICS_MS = 400
/** Lo que bajan los controles al dejar sitio a la letra. */
private val LYRICS_SHIFT = 24.dp
/** La letra empieza algo por encima del título: si es de dos líneas, apenas cabrían cuatro frases. */
private val LYRICS_LIFT = 40.dp

/**
 * Coloca [content] (un solo elemento) solo con [alpha] > 0 (así, invisible, no recibe toques) y lo funde con ella; leerla
 * solo recoloca. No puede ser un modificador: el nodo se quedaría sin colocar y, si [alpha] cambia con el detalle fuera de
 * pantalla, Compose no lo repasa al reabrirlo y seguía oculto.
 */
@Composable
internal fun FadePlaced(alpha: () -> Float, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val placeable = measurables.single().measure(constraints)
        layout(placeable.width, placeable.height) {
            val a = alpha()
            if (a > 0f) placeable.placeWithLayer(0, 0) { this.alpha = a }
        }
    }
}

/** Título y artista a todo el ancho y, debajo, una fila: vistas y likes a la izquierda, [actions] a la derecha. */
@Composable
private fun SongInfo(
    song: Song,
    details: DetailsState,
    actions: @Composable (Song) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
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
        val ready = (details as? DetailsState.Ready)?.details
        // Las vistas y likes son de la subida que suena, no de la original: la píldora lo deja claro.
        if (ready?.alternative == true) {
            Spacer(Modifier.height(12.dp))
            AlternativeBadge()
        }
        // Los botones de 48 dp dan el alto: al llegar los datos, ni el título ni la portada (sin modo inmersivo) saltan.
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            SongStats(song, ready, Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) { actions(song) }
        }
    }
}

/** Vistas y likes, con los iconos a la medida de descargar y favorito, que van al lado. */
@Composable
internal fun SongStats(song: Song, ready: SongDetails?, modifier: Modifier = Modifier, iconSize: Dp = 24.dp) {
    val views = ready?.viewCount?.takeIf { it >= 0 } ?: song.viewCount
    Box(modifier) {
        Row(Modifier.shrinkToFit(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val style = if (iconSize < 24.dp) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge
            if (views >= 0) Stat(R.drawable.ic_views, R.plurals.views, views, style, iconSize)
            // Los likes solo existen al abrir la canción: entran con un fundido cuando llegan.
            AnimatedVisibility(visible = ready != null && ready.likeCount >= 0, enter = fadeIn(tween(400))) {
                Stat(R.drawable.ic_like, R.plurals.likes, ready?.likeCount ?: 0, style, iconSize)
            }
        }
    }
}

/** Ocultar, inmersivo, audio/video (siempre centrado), pantalla completa y letra (en pantalla completa, al revés). */
@Composable
private fun PlayerHeader(
    state: PlayerUiState,
    fullscreen: Boolean,
    landscape: Boolean,
    /** La de los dos modos de ver la imagen: inmersivo y pantalla completa. */
    modesAlpha: () -> Float,
    clipProgress: () -> Float?,
    clipPosition: () -> Float,
    onBack: () -> Unit,
    onToggleImmersive: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onVideoModeSelected: (Boolean) -> Unit,
    onToggleLyrics: () -> Unit,
) {
    // En horizontal, a los bordes: ni barra de estado ni franja de la cámara. Los iconos quedan alineados con la banda.
    val content = @Composable {
        Box(Modifier.fillMaxWidth()) {
            Row {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_down),
                        contentDescription = stringResource(R.string.player_hide),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                FadePlaced(modesAlpha) { ImmersiveButton(state.immersive, onToggleImmersive, small = landscape) }
            }
            ClipToggle(
                state = state.clipButton,
                video = state.videoMode,
                position = clipPosition,
                progress = clipProgress,
                onSelect = onVideoModeSelected,
                modifier = Modifier.align(Alignment.Center),
                small = landscape,
            )
            Row(Modifier.align(Alignment.CenterEnd)) {
                if (landscape) LyricsButton(state.lyricsShown, onToggleLyrics, small = true)
                FadePlaced(modesAlpha) { FullscreenButton(fullscreen, onToggleFullscreen, small = landscape) }
                if (!landscape) LyricsButton(state.lyricsShown, onToggleLyrics)
            }
        }
    }
    if (landscape) {
        HeaderBar(Modifier.padding(horizontal = 12.dp), insets = WindowInsets(0), height = FullscreenHeaderHeight) { content() }
    } else {
        HeaderBar(Modifier.padding(horizontal = 8.dp)) { content() }
    }
}

/** El reproductor en vertical, con la letra, y en pantalla completa. Lo que se toca mide al menos 48 dp en los tres. */
private enum class ButtonsSize(val play: Dp, val playIcon: Dp, val skip: Dp, val skipIcon: Dp, val mode: Dp) {
    LARGE(72.dp, 32.dp, 52.dp, 26.dp, 24.dp),
    COMPACT(56.dp, 28.dp, 48.dp, 26.dp, 24.dp),
    SMALL(40.dp, 22.dp, 34.dp, 20.dp, 20.dp),
}

/** Repetir, anterior, play, siguiente y avance automático. */
@Composable
private fun PlayerButtons(
    state: PlayerUiState,
    size: ButtonsSize,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleAutoNext: () -> Unit,
) {
    Row(
        modifier = if (size == ButtonsSize.LARGE) Modifier.fillMaxWidth() else Modifier,
        horizontalArrangement = when (size) {
            ButtonsSize.LARGE -> Arrangement.SpaceBetween
            ButtonsSize.COMPACT -> Arrangement.spacedBy(8.dp)
            ButtonsSize.SMALL -> Arrangement.Start // los modos ya llevan aire alrededor; el play lo añade abajo
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ModeToggle(R.drawable.ic_repeat, R.string.player_repeat, state.repeat, onToggleRepeat, iconSize = size.mode)
        SkipButton(R.drawable.ic_skip_previous, R.string.player_previous, state.hasPrevious, size.skip, size.skipIcon, onClick = onPrevious)
        Box(Modifier.padding(horizontal = if (size == ButtonsSize.SMALL) 16.dp else 0.dp)) {
            PlayPauseButton(
                isPlaying = state.isPlaying,
                isLoading = state.isLoading && !state.isPlaying,
                enabled = state.details !is DetailsState.Error,
                onClick = onPlayPause,
                size = size.play,
                iconSize = size.playIcon,
            )
        }
        SkipButton(R.drawable.ic_skip_next, R.string.player_next, state.hasNext, size.skip, size.skipIcon, onClick = onNext)
        ModeToggle(R.drawable.ic_auto_next, R.string.player_auto_next, state.autoNext, onToggleAutoNext, enabled = state.canAutoNext, iconSize = size.mode)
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
internal class SongSwapState(song: Song) {
    // El segundo hueco nace en el primer cambio: al abrir el detalle solo se compone una copia.
    val slots = mutableStateListOf<Song?>(song, null)
    var front by mutableIntStateOf(0)
    var direction by mutableFloatStateOf(1f)
    val progress = Animatable(1f)
}

/** [image]: la nueva se funde encima de la anterior sin moverse; desplazada, dejaría ver el fondo en los bordes. */
@Composable
internal fun SongSwap(swap: SongSwapState, modifier: Modifier, image: Boolean = false, content: @Composable (Song) -> Unit) {
    Box(modifier) {
        for (slot in 0..1) {
            val shown = swap.slots[slot] ?: continue
            val isFront = slot == swap.front
            FadePlaced(
                // Ni recibe toques: sus botones (la X de cancelar) quedarían, invisibles, bajo los de la canción nueva.
                alpha = { if (image || isFront || swap.progress.value < 1f) 1f else 0f },
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(if (isFront) 1f else 0f)
                    .then(if (isFront) Modifier else Modifier.clearAndSetSemantics {}) // el hueco oculto no se anuncia
            ) {
                Box(
                    Modifier.graphicsLayer {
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

@Preview(name = "Pantalla completa", widthDp = 800, heightDp = 360)
@Composable
private fun PlayerScreenFullscreenPreview() = PlayerScreenPreview(darkTheme = true, mix = 0f, landscape = true)

@Preview(name = "Pantalla completa · letra", widthDp = 800, heightDp = 360)
@Composable
private fun PlayerScreenFullscreenLyricsPreview() = PlayerScreenPreview(darkTheme = true, mix = 0f, landscape = true, lyricsShown = true)

@Preview(name = "Pantalla completa · letra, pantalla pequeña", widthDp = 640, heightDp = 360)
@Composable
private fun PlayerScreenFullscreenLyricsSmallPreview() = PlayerScreenPreview(darkTheme = true, mix = 0f, landscape = true, lyricsShown = true)

@Preview(name = "Pantalla completa · lista del mix", widthDp = 800, heightDp = 360)
@Composable
private fun PlayerScreenFullscreenMixPreview() = PlayerScreenPreview(darkTheme = false, mix = 2f, landscape = true)

@Composable
private fun PlayerScreenPreview(darkTheme: Boolean, mix: Float, landscape: Boolean = false, lyricsShown: Boolean = false) {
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
        lyricsShown = lyricsShown,
        lyrics = LyricsState.Ready(Lyrics(List(20) { LyricLine(it * 10_000L, "Una frase de ejemplo, la número $it") }, synced = true)),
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
            fullscreen = landscape,
            landscape = landscape,
            onBack = {},
            onPlayPause = {},
            onPrevious = {},
            onNext = {},
            onToggleRepeat = {},
            onToggleAutoNext = {},
            onSeek = {},
            onRetry = {},
            onToggleMiniCompact = {},
            onClose = {},
            songActions = { _, iconSize ->
                DownloadControls(DownloadState.Downloading(0.6f), armed = false, onDownloadClick = {}, onCancelClick = {}, iconSize = iconSize)
                FavoriteButton(favorite = true, onClick = {}, iconSize = iconSize)
            },
        )
    }
}
