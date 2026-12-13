package com.liro.ui.feature.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liro.R
import com.liro.model.DownloadState
import com.liro.model.Song
import com.liro.model.SongDetails
import com.liro.ui.components.Artwork
import com.liro.ui.components.DownloadControls
import com.liro.ui.components.HeaderBar
import com.liro.ui.components.ModeToggle
import com.liro.ui.components.PlayPauseButton
import com.liro.ui.components.SkipButton
import com.liro.ui.components.Waveform
import com.liro.ui.components.ThemeToggleButton
import com.liro.ui.components.formatCount
import com.liro.ui.components.Progress
import com.liro.ui.components.viewsLabel
import com.liro.ui.theme.LiroTheme

@Composable
fun PlayerRoute(
    /** Fuera de pantalla sigue compuesto (así abre sin componer): no lee el espectro ni anima los cambios de canción. */
    visible: () -> Boolean,
    viewModel: PlayerViewModel,
    darkTheme: Boolean,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    downloadState: DownloadState?,
    downloadArmed: Boolean,
    onDownloadClick: () -> Unit,
    onCancelDownload: () -> Unit,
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
        darkTheme = darkTheme,
        hasPrevious = state.hasPrevious,
        hasNext = state.hasNext,
        canAutoNext = state.canAutoNext,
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
        modifier = modifier,
    )
}

/**
 * [hasPrevious]/[hasNext]: hay canción antes/después en la cola (hoy, la lista de la búsqueda).
 * [canAutoNext]: la canción sigue en la lista; si no, el avance automático no tendría a dónde ir.
 */
@Composable
fun PlayerScreen(
    state: PlayerUiState,
    levels: () -> List<Float>,
    positionMs: () -> Long,
    animateSongChange: () -> Boolean,
    darkTheme: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    canAutoNext: Boolean,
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
    modifier: Modifier = Modifier,
) {
    val song = state.song ?: return
    // Hacia dónde se desplaza la canción entrante: Siguiente sube desde abajo, Anterior baja desde arriba.
    var forward by remember { mutableStateOf(true) }
    // Tras cada cambio vuelve a "adelante": el avance automático y Siguiente desde la notificación también suben desde abajo.
    LaunchedEffect(song.url) { forward = true }
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            HeaderBar(Modifier.padding(horizontal = 8.dp)) {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.back),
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
                .fillMaxSize()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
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
            SongSwap(song, forward, animateSongChange, Modifier.weight(1f).fillMaxWidth().clipToBounds()) { shown ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // La portada ocupa el espacio que sobra: cuadrada, del lado más corto disponible.
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Artwork(
                            url = shown.shownArtwork,
                            placeholderUrl = shown.shownThumbnail,
                            modifier = Modifier
                                .aspectRatio(1f, matchHeightConstraintsFirst = true)
                                .graphicsLayer { scaleX = scale; scaleY = scale }
                                .clip(RoundedCornerShape(24.dp)),
                        )
                    }
                    Spacer(Modifier.height(24.dp))
                    // Los detalles (likes) son de la canción actual: la saliente no los muestra.
                    SongInfo(shown, if (shown.url == song.url) state.details else DetailsState.Loading)
                }
            }
            Spacer(Modifier.height(20.dp))
            if (state.details is DetailsState.Error) {
                PlaybackError(onRetry)
            } else {
                Waveform(levels, state.isPlaying)
                Spacer(Modifier.height(8.dp))
                Progress(positionMs, state.durationMs, onSeek)
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ModeToggle(R.drawable.ic_repeat, R.string.player_repeat, state.repeat, onToggleRepeat)
                SkipButton(R.drawable.ic_skip_previous, R.string.player_previous, hasPrevious) {
                    forward = false
                    onPrevious()
                }
                PlayPauseButton(
                    isPlaying = state.isPlaying,
                    isLoading = state.isLoading && !state.isPlaying,
                    enabled = state.details !is DetailsState.Error,
                    onClick = onPlayPause,
                )
                SkipButton(R.drawable.ic_skip_next, R.string.player_next, hasNext) {
                    forward = true
                    onNext()
                }
                ModeToggle(R.drawable.ic_auto_next, R.string.player_auto_next, state.autoNext, onToggleAutoNext, enabled = canAutoNext)
            }
        }
    }
}

@Composable
private fun SongInfo(song: Song, details: DetailsState) {
    Column(Modifier.fillMaxWidth()) {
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
        Spacer(Modifier.height(12.dp))
        val ready = (details as? DetailsState.Ready)?.details
        val views = ready?.viewCount?.takeIf { it >= 0 } ?: song.viewCount.takeIf { it >= 0 }
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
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
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

@Composable
private fun PlaybackError(onRetry: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 16.dp)) {
        Text(
            text = stringResource(R.string.player_error),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        FilledTonalButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
    }
}

@Preview(name = "Oscuro", showSystemUi = true)
@Composable
private fun PlayerScreenDarkPreview() = PlayerScreenPreview(darkTheme = true)

@Preview(name = "Claro", showSystemUi = true)
@Composable
private fun PlayerScreenLightPreview() = PlayerScreenPreview(darkTheme = false)

@Composable
private fun PlayerScreenPreview(darkTheme: Boolean) {
    val state = PlayerUiState(
        song = Song("", "De música ligera", "Soda Stereo", 212, viewCount = 389_000_000),
        details = DetailsState.Ready(SongDetails("", likeCount = 2_100_000, viewCount = 389_000_000)),
        isPlaying = true,
        isLoading = false,
        positionMs = 74_000,
        durationMs = 212_000,
        levels = List(32) { (1f - it / 40f) * (0.5f + ((it * 37) % 10) / 20f) },
        autoNext = true,
    )
    LiroTheme(darkTheme = darkTheme) {
        PlayerScreen(
            state = state,
            levels = { state.levels },
            positionMs = { state.positionMs },
            animateSongChange = { true },
            darkTheme = darkTheme,
            hasPrevious = false,
            hasNext = true,
            canAutoNext = true,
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
        )
    }
}
