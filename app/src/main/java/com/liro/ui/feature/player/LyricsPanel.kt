package com.liro.ui.feature.player

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.model.INSTRUMENTAL
import com.liro.model.LyricLine
import com.liro.model.Lyrics
import com.liro.model.indexAt
import com.liro.ui.components.PlaybackIssueNotice
import com.liro.ui.components.Progress
import com.liro.ui.theme.Charcoal
import com.liro.ui.theme.ImmersiveTheme
import com.liro.ui.theme.LiroTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** Lo que el velo sube por encima de la letra, para que la imagen no acabe de golpe. */
val LyricsVeilRise = 72.dp

/**
 * La letra, en el sitio de los datos y los controles: las frases y, abajo, la barra en una línea y los botones en pequeño.
 */
@Composable
fun LyricsPanel(
    state: PlayerUiState,
    positionMs: () -> Long,
    onSeek: (Long) -> Unit,
    onRetryLyrics: () -> Unit,
    onRetryPlayback: () -> Unit,
    buttons: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    /** Fuerza del velo: sin modo inmersivo la imagen acaba antes y no hay nada que oscurecer. */
    veil: () -> Float = { 1f },
) {
    Column(
        modifier
            .drawBehind {
                drawRect(
                    alpha = veil(),
                    brush = Brush.verticalGradient(
                        0f to Color.Transparent,
                        LyricsVeilRise.toPx() / size.height to Charcoal.copy(alpha = 0.62f),
                        1f to Charcoal.copy(alpha = 0.8f),
                    ),
                )
            }
            .padding(top = LyricsVeilRise)
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LyricsBody(state, positionMs, onSeek, onRetryLyrics, onRetryPlayback, Modifier.weight(1f))
        Progress(positionMs, state.durationMs, onSeek, Modifier.padding(horizontal = 24.dp), compact = true)
        Spacer(Modifier.height(4.dp))
        buttons()
        Spacer(Modifier.height(16.dp))
    }
}

/**
 * La letra en pantalla completa: la mitad izquierda, bajo el header. El velo es suyo y no de los controles: cuando se ocultan
 * sobre el videoclip, la letra se queda y se sigue leyendo.
 */
@Composable
internal fun LyricsSide(
    state: PlayerUiState,
    positionMs: () -> Long,
    onSeek: (Long) -> Unit,
    onRetryLyrics: () -> Unit,
    onRetryPlayback: () -> Unit,
    /** Un toque fuera de las frases. */
    onTap: () -> Unit,
    /** 0: entrando; 1: en su sitio. */
    progress: () -> Float,
    veil: () -> Float,
) {
    val tap by rememberUpdatedState(onTap)
    // Solo el texto se aparta de la cámara: taparía el principio de las frases. Ya traen 24 dp de margen.
    val cutout = WindowInsets.displayCutout.asPaddingValues().calculateLeftPadding(LayoutDirection.Ltr)
    Box(
        Modifier.fillMaxSize().drawBehind {
            drawRect(
                alpha = veil(),
                brush = Brush.horizontalGradient(
                    0f to Charcoal.copy(alpha = 0.8f),
                    0.48f to Charcoal.copy(alpha = 0.72f),
                    0.72f to Charcoal.copy(alpha = 0f),
                ),
            )
        },
    ) {
        Box(
            Modifier
                .padding(top = FullscreenHeaderHeight)
                .fillMaxHeight()
                .fillMaxWidth(LYRICS_SHARE)
                .graphicsLayer { translationX = (progress() - 1f) * LYRICS_ENTER.toPx() }
                .pointerInput(Unit) { detectTapGestures { tap() } }
                .padding(start = (cutout + 8.dp - 24.dp).coerceAtLeast(0.dp)),
        ) {
            LyricsBody(state, positionMs, onSeek, onRetryLyrics, onRetryPlayback, Modifier.fillMaxSize())
        }
    }
}

/** Las frases, o por qué no están. */
@Composable
private fun LyricsBody(
    state: PlayerUiState,
    positionMs: () -> Long,
    onSeek: (Long) -> Unit,
    onRetryLyrics: () -> Unit,
    onRetryPlayback: () -> Unit,
    modifier: Modifier,
) {
    // Suena otra subida: la letra es la de la original, sus tiempos no.
    val alternative = (state.details as? DetailsState.Ready)?.details?.alternative == true
    val found = (state.lyrics as? LyricsState.Ready)?.lyrics?.let { if (alternative) it.copy(synced = false, syncing = false) else it }
    // Sin [syncing]: al terminar la búsqueda de tiempos sin encontrarlos, la lista no cambia ni se mueve.
    val lyrics = found?.let { LyricsState.Ready(it.copy(syncing = false)) } ?: state.lyrics
    Column(modifier) {
        val label = when {
            found == null || found.synced || state.details is DetailsState.Error -> null
            found.syncing -> R.string.lyrics_syncing
            else -> R.string.lyrics_unsynced
        }
        // Al sincronizarse, la línea se pliega a la vez que entra la letra nueva.
        AnimatedContent(label, transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(300)) using SizeTransform() }, label = "lyricsLabel") {
            Text(
                text = if (it != null) stringResource(it) else return@AnimatedContent Spacer(Modifier.fillMaxWidth()),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            )
        }
        if (state.details is DetailsState.Error) {
            // Sin canción que seguir, su sitio es para el motivo.
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                PlaybackIssueNotice(state.issue, state.recoveryStep, state.retryAt, onRetryPlayback)
            }
        } else {
            Crossfade(lyrics, Modifier.weight(1f).fillMaxWidth(), tween(300), label = "lyrics") { shown ->
                when (shown) {
                    LyricsState.Loading -> LyricsPlaceholder()
                    LyricsState.Missing -> LyricsMessage(R.string.lyrics_missing, R.string.lyrics_missing_detail)
                    LyricsState.Error -> LyricsMessage(R.string.lyrics_error, R.string.lyrics_error_detail, onRetryLyrics)
                    is LyricsState.Ready -> LyricsList(shown.lyrics, state.isPlaying, positionMs, onSeek)
                }
            }
        }
    }
}

/**
 * Sigue a la canción: la frase que suena se queda a un tercio del alto. Arrastrarla la suelta; vuelve sola a los 4 s de dejarla
 * quieta (en pausa no: se está leyendo) o al tocar una frase. Sin tiempos, solo se desplaza.
 */
@Composable
private fun LyricsList(lyrics: Lyrics, isPlaying: Boolean, positionMs: () -> Long, onSeek: (Long) -> Unit) {
    val position by rememberUpdatedState(positionMs)
    // Siempre sale de la posición: al abrir, al volver a la app o tras un salto ya está en su sitio.
    val current by remember(lyrics) { derivedStateOf { if (lyrics.synced) lyrics.lines.indexAt(position()) else -1 } }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = remember(lyrics) { current.coerceAtLeast(0) })
    var following by remember(lyrics) { mutableStateOf(true) }
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { if (it is DragInteraction.Start) following = false }
    }
    LaunchedEffect(following, isPlaying) {
        if (following || !isPlaying) return@LaunchedEffect
        snapshotFlow { listState.isScrollInProgress }.collectLatest { moving ->
            if (moving) return@collectLatest
            delay(FOLLOW_AGAIN_MS)
            following = true
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val anchor = maxHeight * 0.3f
        LaunchedEffect(current, following) {
            if (!lyrics.synced || !following) return@LaunchedEffect
            val index = current.coerceAtLeast(0)
            val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
            // El relleno de arriba ya es el ancla: ahí el desplazamiento es 0. Lejos (al abrir o tras un salto), directo: recorrer
            // media canción marearía.
            if (item == null) listState.scrollToItem(index)
            else listState.animateScrollBy(item.offset.toFloat(), tween(FOLLOW_MS, easing = FastOutSlowInEasing))
        }
        LazyColumn(
            state = listState,
            // Arriba, el hueco del ancla: la primera frase también cabe en su sitio; abajo, el resto, para la última.
            contentPadding = if (lyrics.synced) PaddingValues(top = anchor, bottom = maxHeight - anchor) else PaddingValues(top = 16.dp, bottom = 64.dp),
            modifier = Modifier.fillMaxSize().fadeEdges(),
        ) {
            itemsIndexed(lyrics.lines) { index, line ->
                LyricRow(
                    text = line.text,
                    current = index == current,
                    synced = lyrics.synced,
                    onClick = {
                        following = true
                        onSeek(line.startMs)
                    },
                )
            }
        }
    }
}

@Composable
private fun LyricRow(text: String, current: Boolean, synced: Boolean, onClick: () -> Unit) {
    // Solo opacidad y escala: al cambiar de frase no se mide nada otra vez.
    val on by animateFloatAsState(if (current || !synced) 1f else 0f, tween(FOLLOW_MS, easing = FastOutSlowInEasing), label = "lyricLine")
    Box(
        Modifier
            .fillMaxWidth()
            .then(
                if (synced) {
                    Modifier
                        .clickable(onClickLabel = stringResource(R.string.lyrics_seek), onClick = onClick)
                        .semantics { selected = current }
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 24.dp, vertical = if (synced) 10.dp else 5.dp)
            .graphicsLayer {
                alpha = DIM + (1f - DIM) * on
                scaleX = REST_SCALE + (1f - REST_SCALE) * on
                scaleY = scaleX
                transformOrigin = TransformOrigin(0f, 0.5f)
            },
    ) {
        if (text == INSTRUMENTAL) {
            Icon(
                painterResource(R.drawable.ic_music),
                contentDescription = stringResource(R.string.lyrics_instrumental),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(28.dp),
            )
        } else {
            Text(
                text = text,
                style = if (synced) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                fontWeight = if (synced) FontWeight.SemiBold else FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun LyricsMessage(@StringRes title: Int, @StringRes detail: Int, onRetry: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp).semantics(mergeDescendants = onRetry == null) { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(detail),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (onRetry != null) {
            Spacer(Modifier.height(16.dp))
            FilledTonalButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
        }
    }
}

@Composable
private fun LyricsPlaceholder() {
    val color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        for (width in listOf(0.8f, 0.55f, 0.7f, 0.4f)) {
            Box(Modifier.fillMaxWidth(width).height(22.dp).clip(RoundedCornerShape(6.dp)).background(color))
        }
    }
}

/** Las frases entran y salen por los bordes fundiéndose. */
private fun Modifier.fadeEdges() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    drawRect(
        Brush.verticalGradient(0f to Color.Transparent, 0.12f to Color.Black, 0.8f to Color.Black, 1f to Color.Transparent),
        blendMode = BlendMode.DstIn,
    )
}

/** Lo que recorre al entrar en pantalla completa. */
private val LYRICS_ENTER = 24.dp
private const val FOLLOW_MS = 450
private const val FOLLOW_AGAIN_MS = 4_000L
/** Blanco a esta opacidad sobre el velo: más de 4,5:1. */
private const val DIM = 0.5f
private const val REST_SCALE = 0.94f

@Preview(name = "Sincronizada", heightDp = 480)
@Composable
private fun LyricsPanelSyncedPreview() = LyricsPanelPreview(LyricsState.Ready(Lyrics(PREVIEW_LINES, synced = true)))

@Preview(name = "Sin sincronizar", heightDp = 480)
@Composable
private fun LyricsPanelPlainPreview() = LyricsPanelPreview(LyricsState.Ready(Lyrics(PREVIEW_LINES, synced = false)))

@Preview(name = "Sincronizando", heightDp = 480)
@Composable
private fun LyricsPanelSyncingPreview() = LyricsPanelPreview(LyricsState.Ready(Lyrics(PREVIEW_LINES, synced = false, syncing = true)))

@Preview(name = "Sin letra", heightDp = 480)
@Composable
private fun LyricsPanelMissingPreview() = LyricsPanelPreview(LyricsState.Missing)

@Preview(name = "Error", heightDp = 480)
@Composable
private fun LyricsPanelErrorPreview() = LyricsPanelPreview(LyricsState.Error)

private val PREVIEW_LINES = List(12) { LyricLine(it * 4_000L, if (it == 0) INSTRUMENTAL else "Una frase de ejemplo, la número $it") }

@Composable
private fun LyricsPanelPreview(lyrics: LyricsState) = LiroTheme(darkTheme = true) {
    ImmersiveTheme(true) {
        Surface(color = Charcoal) {
            LyricsPanel(
                state = PlayerUiState(isPlaying = true, isLoading = false, lyricsShown = true, lyrics = lyrics),
                positionMs = { 13_000 },
                onSeek = {},
                onRetryLyrics = {},
                onRetryPlayback = {},
                buttons = {},
            )
        }
    }
}
