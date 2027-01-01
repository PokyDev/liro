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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import com.liro.model.Song
import com.liro.ui.components.AlternativeBadge
import com.liro.ui.components.PlaybackIssueNotice
import com.liro.ui.components.Progress
import com.liro.ui.theme.Charcoal
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Lo que va sobre la imagen en pantalla completa: el header y, abajo, una banda con el progreso y una fila (título y artista,
 * controles, datos y acciones). Es la misma con portada y con videoclip: al alternar nada cambia de sitio.
 * Con la letra abierta ([LyricsSide]), imagen y banda se recogen en la mitad derecha.
 * Entre la imagen y la banda queda el hueco del borde de la hoja del mix. Todo va a lo ancho de la pantalla, sin apartarse de la
 * cámara: reservar su franja dejaba un lado vacío.
 */
@Composable
internal fun FullscreenControls(
    state: PlayerUiState,
    swap: SongSwapState,
    /** A 0 no se colocan: los toques llegan a la imagen. */
    alpha: () -> Float,
    /** 0: sin letra; 1: la letra en su sitio. Solo se lee al medir y al dibujar. */
    lyrics: () -> Float,
    positionMs: () -> Long,
    /** Dónde cabe la portada entera. */
    onImageArea: (LayoutCoordinates) -> Unit,
    /** Alto de la banda: encima se posa el borde de la hoja del mix. */
    onBandHeight: (Int) -> Unit,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit,
    songActions: @Composable (Song, iconSize: Dp) -> Unit,
    header: @Composable () -> Unit,
    buttons: @Composable () -> Unit,
) {
    val url = state.song?.url
    val error = state.details is DetailsState.Error
    val ready = (state.details as? DetailsState.Ready)?.details
    // La portada entera, sin modo inmersivo, ya está entre el header y la banda: oscurecerla sobra.
    val scrim by animateFloatAsState(if (state.immersive || state.clipShown) 1f else 0f, tween(FADE_MS), label = "fullscreenScrim")
    // Sin el toggle de audio y video, el centro del header está libre: la portada crece hasta ahí. Con la letra está a la derecha,
    // bajo los otros botones.
    val imageTop = animateDpAsState(
        if (state.clipButton == ClipButtonState.HIDDEN && !state.lyricsShown) 12.dp else FullscreenHeaderHeight + 8.dp,
        tween(FADE_MS),
        label = "fullscreenImageTop",
    )
    Box(Modifier.fillMaxSize()) {
        ImageArea(notice = null, onDoubleTap = onDoubleTap, alpha = { 1f }, modifier = Modifier.fillMaxSize(), onTap = onTap)
        FadePlaced(alpha) {
            Box(Modifier.fillMaxSize().scrim(lyrics) { scrim }) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(start = 24.dp, end = 24.dp, bottom = FullscreenBottomGap),
                ) {
                    Spacer(
                        Modifier.layout { measurable, _ ->
                            val height = imageTop.value.roundToPx()
                            measurable.measure(Constraints.fixed(0, height))
                            layout(0, height) {}
                        },
                    )
                    Box(
                        Modifier.weight(1f).fillMaxWidth().reserveStart(lyrics).onGloballyPositioned(onImageArea),
                        contentAlignment = Alignment.Center,
                    ) {
                        // Con la letra abierta, el motivo sale en su sitio.
                        if (error && !state.lyricsShown) {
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
                    // El alto justo para título y artista, también con la letra del sistema grande.
                    val textHeight = with(LocalDensity.current) { 36.sp.toDp() + 4.dp }
                    val side = Modifier.height(maxOf(48.dp, textHeight)).clipToBounds()
                    FullscreenBand(
                        lyrics = lyrics,
                        titleRow = maxOf(BandRowHeight, textHeight),
                        modifier = Modifier.onSizeChanged { onBandHeight(it.height) },
                        progress = { Progress(positionMs, state.durationMs, onSeek, compact = true, thin = true) },
                        title = {
                            SongSwap(swap, side) { shown ->
                                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                                    Text(
                                        text = shown.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = shown.artist,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (ready?.alternative == true && shown.url == url) AlternativeBadge()
                                    }
                                }
                            }
                        },
                        actions = {
                            SongSwap(swap, side) { shown ->
                                Row(
                                    Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    // Con la letra no caben: se van antes de que los botones cambien de fila.
                                    FadePlaced({ 1f - lyrics() * 2f }, Modifier.weight(1f, fill = false)) {
                                        // Los likes son de la canción actual: la saliente no los muestra.
                                        SongStats(
                                            shown,
                                            ready.takeIf { shown.url == url },
                                            Modifier.padding(end = 8.dp),
                                            iconSize = FullscreenIconSize,
                                        )
                                    }
                                    songActions(shown, FullscreenIconSize)
                                }
                            }
                        },
                        buttons = buttons,
                    )
                }
                header()
            }
        }
    }
}

/**
 * La banda de abajo, entre dos repartos según [lyrics]. Sin letra: la barra a todo el ancho y, debajo, título, botones (centrados
 * en la pantalla) y datos con acciones. Con ella, en la mitad derecha: título y acciones, la barra y los botones.
 * Barra y botones viajan; título y acciones cruzarían la barra, así que se funden en un sitio y vuelven en el otro.
 * Se interpola al medir, sin recomponer: solo la barra y el hueco cambian de tamaño en cada fotograma.
 */
@Composable
private fun FullscreenBand(
    lyrics: () -> Float,
    /** Alto de la fila del título cuando va encima de la barra. */
    titleRow: Dp,
    modifier: Modifier,
    progress: @Composable () -> Unit,
    title: @Composable () -> Unit,
    actions: @Composable () -> Unit,
    buttons: @Composable () -> Unit,
) {
    Layout(contents = listOf(progress, title, actions, buttons), modifier = modifier) { (progressSlot, titleSlot, actionsSlot, buttonsSlot), constraints ->
        val p = lyrics()
        val width = constraints.maxWidth
        // Los botones se tocan en 48 dp, que se salen de la fila: dibujados son más pequeños.
        val buttonsPlaceable = buttonsSlot.single().measure(Constraints(maxWidth = width))
        val slots = bandSlots(width, buttonsPlaceable.width, 8.dp.roundToPx(), BandActionsWidth.roundToPx(), p)
        val bar = progressSlot.single().measure(Constraints.fixedWidth(width - slots.start))
        val titlePlaceable = titleSlot.single().measure(Constraints.fixedWidth(slots.titleWidth))
        val actionsPlaceable = actionsSlot.single().measure(Constraints.fixedWidth(slots.actionsWidth))
        val row = BandRowHeight.roundToPx()
        val barTop = (titleRow.toPx() * p).roundToInt()
        val rowCenter = barTop + bar.height + row / 2
        layout(width, barTop + bar.height + row) {
            bar.place(slots.start, barTop)
            buttonsPlaceable.place(slots.buttonsX, rowCenter - buttonsPlaceable.height / 2)
            val center = if (slots.moved) titleRow.roundToPx() / 2 else rowCenter
            val shown = abs(2f * p - 1f)
            if (shown > 0f) {
                titlePlaceable.placeWithLayer(slots.titleX, center - titlePlaceable.height / 2) { alpha = shown }
                actionsPlaceable.placeWithLayer(width - slots.actionsWidth, center - actionsPlaceable.height / 2) { alpha = shown }
            }
        }
    }
}

/** El reparto a lo ancho de [FullscreenBand]. [moved]: título y acciones ya van en la fila de encima de la barra. */
internal class BandSlots(
    val start: Int,
    val buttonsX: Int,
    val moved: Boolean,
    val titleX: Int,
    val titleWidth: Int,
    val actionsWidth: Int,
)

internal fun bandSlots(width: Int, buttons: Int, gap: Int, actions: Int, lyrics: Float): BandSlots {
    val start = lyricsReserve(width, lyrics)
    val buttonsX = start + (width - start - buttons) / 2
    if (lyrics < 0.5f) {
        // Los dos lados miden igual: el play queda en el centro de la pantalla.
        val side = ((width - buttons) / 2 - gap).coerceAtLeast(0)
        return BandSlots(start, buttonsX, moved = false, titleX = 0, titleWidth = side, actionsWidth = side)
    }
    // Ya en su sitio final: no se mueven mientras aparecen.
    val left = lyricsReserve(width, 1f)
    val right = minOf(actions, (width - left) / 2)
    return BandSlots(start, buttonsX, moved = true, titleX = left, titleWidth = width - left - right, actionsWidth = right)
}

/** Lo que la letra ocupa de [width], que va centrado en la pantalla. */
private fun lyricsReserve(width: Int, lyrics: Float): Int = (width * LYRICS_SHARE * lyrics).roundToInt()

/** Deja a la izquierda el sitio de la letra. Se lee al medir. */
internal fun Modifier.reserveStart(lyrics: () -> Float) = layout { measurable, constraints ->
    val start = lyricsReserve(constraints.maxWidth, lyrics())
    val placeable = measurable.measure(constraints.offset(horizontal = -start))
    layout(placeable.width + start, placeable.height) { placeable.place(start, 0) }
}

/** El velo que deja leer header y banda. Va con ellos: al ocultarse, el video queda limpio. Con la letra, la banda es más alta. */
private fun Modifier.scrim(lyrics: () -> Float, strength: () -> Float) = drawBehind {
    val s = strength()
    val rise = 0.12f * lyrics()
    drawRect(
        Brush.verticalGradient(
            0f to Charcoal.copy(alpha = 0.65f * s),
            0.26f to Charcoal.copy(alpha = 0f),
            0.52f - rise to Charcoal.copy(alpha = 0f),
            0.72f - rise to Charcoal.copy(alpha = 0.76f * s),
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
internal val FullscreenBottomGap = 8.dp
internal val FullscreenHeaderHeight = 48.dp
/** Lo que ocupa la letra a lo ancho, desde la izquierda. */
internal const val LYRICS_SHARE = 0.5f
private val BandRowHeight = 40.dp
/** Cancelar, descargar y favorito. */
private val BandActionsWidth = 144.dp
/** Repetir, avance, datos y acciones. */
internal val FullscreenIconSize = 20.dp

private const val HIDE_MS = 3_000L
private const val FADE_MS = 250
