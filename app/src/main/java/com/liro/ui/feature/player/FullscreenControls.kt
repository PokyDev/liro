package com.liro.ui.feature.player

import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liro.model.Song
import com.liro.ui.components.AlternativeBadge
import com.liro.ui.components.PlaybackIssueNotice
import com.liro.ui.components.Progress
import com.liro.ui.theme.Charcoal
import kotlinx.coroutines.delay

/**
 * Lo que va sobre la imagen en pantalla completa: el header y, abajo, una banda con el progreso y una fila (título y artista,
 * controles, datos y acciones). Es la misma con portada y con videoclip: al alternar nada cambia de sitio.
 * Entre la imagen y la banda queda el hueco del borde de la hoja del mix. Todo va a lo ancho de la pantalla, sin apartarse de la
 * cámara: reservar su franja dejaba un lado vacío.
 */
@Composable
internal fun FullscreenControls(
    state: PlayerUiState,
    swap: SongSwapState,
    /** A 0 no se colocan: los toques llegan a la imagen. */
    alpha: () -> Float,
    positionMs: () -> Long,
    /** Dónde cabe la portada entera. */
    onImageArea: (LayoutCoordinates) -> Unit,
    /** Alto de la banda: encima se posa el borde de la hoja del mix. */
    onBandHeight: (Int) -> Unit,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit,
    songActions: @Composable (Song) -> Unit,
    header: @Composable () -> Unit,
    buttons: @Composable () -> Unit,
) {
    val url = state.song?.url
    val error = state.details is DetailsState.Error
    val ready = (state.details as? DetailsState.Ready)?.details
    // La portada entera, sin modo inmersivo, ya está entre el header y la banda: oscurecerla sobra.
    val scrim by animateFloatAsState(if (state.immersive || state.clipShown) 1f else 0f, tween(FADE_MS), label = "fullscreenScrim")
    // Sin el toggle de audio y video, el centro del header está libre: la portada crece hasta ahí.
    val imageTop by animateDpAsState(
        if (state.clipButton == ClipButtonState.HIDDEN) 16.dp else 60.dp,
        tween(FADE_MS),
        label = "fullscreenImageTop",
    )
    Box(Modifier.fillMaxSize()) {
        ImageArea(notice = null, onDoubleTap = onDoubleTap, alpha = { 1f }, modifier = Modifier.fillMaxSize(), onTap = onTap)
        FadePlaced(alpha) {
            Box(Modifier.fillMaxSize().scrim { scrim }) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(start = 24.dp, end = 24.dp, bottom = FullscreenBottomGap),
                ) {
                    Spacer(Modifier.height(imageTop))
                    Box(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned(onImageArea), contentAlignment = Alignment.Center) {
                        if (error) {
                            PlaybackIssueNotice(
                                state.issue, state.recoveryStep, state.retryAt, onRetry,
                                Modifier
                                    .widthIn(max = 420.dp)
                                    .background(Charcoal.copy(alpha = 0.85f), RoundedCornerShape(24.dp))
                                    .padding(horizontal = 24.dp),
                            )
                        } else {
                            ImageArea(state.clipNotice, onDoubleTap = null, alpha = { 1f }, modifier = Modifier.fillMaxSize())
                        }
                    }
                    Spacer(Modifier.height(MixPeekHeightWide))
                    Column(Modifier.onSizeChanged { onBandHeight(it.height) }) {
                        Progress(positionMs, state.durationMs, onSeek, compact = true)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            // Los dos lados miden igual: el play queda en el centro de la pantalla.
                            val sideHeight = with(LocalDensity.current) { maxOf(48.dp, 44.sp.toDp() + 4.dp) }
                            SongSwap(swap, Modifier.weight(1f).height(sideHeight).clipToBounds()) { shown ->
                                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                                    Text(
                                        text = shown.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = shown.artist,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (ready?.alternative == true && shown.url == url) AlternativeBadge()
                                    }
                                }
                            }
                            Box(Modifier.padding(horizontal = 8.dp)) { buttons() }
                            SongSwap(swap, Modifier.weight(1f).height(sideHeight).clipToBounds()) { shown ->
                                // Los likes son de la canción actual: la saliente no los muestra.
                                Row(
                                    Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    SongStats(shown, ready.takeIf { shown.url == url }, Modifier.weight(1f, fill = false).padding(end = 8.dp))
                                    songActions(shown)
                                }
                            }
                        }
                    }
                }
                header()
            }
        }
    }
}

/** El velo que deja leer header y banda. Va con ellos: al ocultarse, el video queda limpio. */
private fun Modifier.scrim(strength: () -> Float) = drawBehind {
    val s = strength()
    drawRect(
        Brush.verticalGradient(
            0f to Charcoal.copy(alpha = 0.65f * s),
            0.3f to Charcoal.copy(alpha = 0f),
            0.38f to Charcoal.copy(alpha = 0f),
            0.56f to Charcoal.copy(alpha = 0.76f * s),
            1f to Charcoal.copy(alpha = 0.9f * s),
        ),
    )
}

/** Solo se ocultan viendo el videoclip: sin él, con un error o con la hoja subida hay algo que leer o tocar. */
internal fun canHideControls(clipShown: Boolean, error: Boolean, sheetOpen: Boolean, touchExploration: Boolean): Boolean =
    clipShown && !error && !sheetOpen && !touchExploration

/** Si los controles de la pantalla completa se ven, y si se pueden ocultar ([hideable]: viendo el videoclip). */
@Stable
internal class FullscreenVisibility(val alpha: State<Float>, private val shownState: MutableState<Boolean>) {
    val shown: Boolean by shownState
    var hideable by mutableStateOf(false)
    /** Hay un dedo en la pantalla: la cuenta para ocultarse espera. */
    var touching by mutableStateOf(false)

    fun toggle() {
        shownState.value = !shownState.value
    }
}

/**
 * Sonando un videoclip, los controles se ocultan solos tras [HIDE_MS] sin tocar la pantalla. En pausa o cargando vuelven y se
 * quedan, salvo que se oculten con un toque. Con TalkBack no se ocultan nunca: no habría cómo encontrarlos.
 */
@Composable
internal fun rememberFullscreenVisibility(clipShown: Boolean, error: Boolean, sheetOpen: Boolean, playing: Boolean): FullscreenVisibility {
    val context = LocalContext.current
    val accessibility = LocalAccessibilityManager.current
    val shown = remember { mutableStateOf(true) }
    val alpha = animateFloatAsState(if (shown.value) 1f else 0f, tween(FADE_MS), label = "fullscreenControls")
    val visibility = remember { FullscreenVisibility(alpha, shown) }
    val touchExploration = remember(clipShown) {
        context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
    }
    val canHide = canHideControls(clipShown, error, sheetOpen, touchExploration)
    visibility.hideable = canHide
    val autoHides = canHide && playing
    LaunchedEffect(canHide, playing) { if (!autoHides) shown.value = true }
    LaunchedEffect(autoHides, shown.value, visibility.touching) {
        if (!autoHides || !shown.value || visibility.touching) return@LaunchedEffect
        delay(accessibility?.calculateRecommendedTimeoutMillis(HIDE_MS, containsIcons = true, containsControls = true) ?: HIDE_MS)
        shown.value = false
    }
    return visibility
}

/** Mira los toques sin quedárselos, antes que nadie. */
internal fun Modifier.watchTouches(visibility: FullscreenVisibility) = pointerInput(visibility) {
    try {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            visibility.touching = true
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
            } while (event.changes.any { it.pressed })
            visibility.touching = false
        }
    } finally {
        visibility.touching = false
    }
}

/** Aire bajo la banda. */
internal val FullscreenBottomGap = 12.dp

private const val HIDE_MS = 3_000L
private const val FADE_MS = 250
