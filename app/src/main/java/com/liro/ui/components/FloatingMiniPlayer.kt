package com.liro.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.model.MiniPlayerDock
import com.liro.model.MiniPlayerLayout
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Lo que el mini-player pide a la pantalla, en px. El hueco ocupa lo mismo arriba que abajo, así que el contenido
 * siempre lo deja abajo ([reserved], confirmado: cambia su medida solo al aparecer, cerrarse o cambiar de alto) y,
 * anclado arriba, baja [contentOffset] en su capa. Cambiar de anclaje solo anima ese desplazamiento.
 */
@Stable
class MiniPlayerSpace {
    var reserved by mutableIntStateOf(0)
    /** El hueco de arriba que el contenido aparenta, animado. */
    val topShown = Animatable(0f)
    /** Desplazamiento vertical de la tarjeta desde su anclaje mientras se desliza. */
    val shift = Animatable(0f)
    /** Mientras se desliza, la tarjeta empuja el contenido con ella: así no lo tapa. Al entrar en el otro anclaje no. */
    var pushing by mutableStateOf(false)

    /** Cuánto baja el contenido en su capa. */
    val contentOffset: Float get() = topShown.value + if (pushing) shift.value else 0f
}

/**
 * Coloca el mini-player en uno de sus dos anclajes del área que ocupa (bajo el header o sobre la barra de navegación).
 * Deslizarlo hacia el otro anclaje lo cambia: se aleja desvaneciéndose y aparece en el otro con un leve desplazamiento
 * en el mismo sentido. Pide su hueco en [space] para no tapar el contenido.
 */
@Composable
fun FloatingMiniPlayer(
    visible: Boolean,
    layout: MiniPlayerLayout,
    space: MiniPlayerSpace,
    onMoved: (MiniPlayerDock) -> Unit,
    modifier: Modifier = Modifier,
    player: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    // Los mismos márgenes que la tarjeta de almacenamiento de Biblioteca.
    val margin = with(density) { 16.dp.toPx() }
    val edge = with(density) { 8.dp.toPx() }
    // La tarjeta se mueve la mitad que el dedo: un desplazamiento leve que se desvanece del todo en [travel].
    val travel = with(density) { 48.dp.toPx() }
    val threshold = with(density) { 24.dp.toPx() }
    val enterShift = with(density) { 24.dp.toPx() }
    val flingVelocity = with(density) { 1000.dp.toPx() }

    var area by remember { mutableStateOf(IntSize.Zero) }
    var card by remember { mutableStateOf(IntSize.Zero) }
    var dock by remember { mutableStateOf(layout.dock) }
    var switching by remember { mutableStateOf(false) }
    // Desplazamiento vertical desde el anclaje (px, en [space] para que el contenido lo siga) y la entrada en el anclaje nuevo (0 → 1).
    val shift = space.shift
    val presence = remember { Animatable(1f) }
    val currentVisible by rememberUpdatedState(visible)
    LaunchedEffect(Unit) { space.pushing = true }

    // Sentido (en y) hacia el otro anclaje.
    fun toward() = if (dock == MiniPlayerDock.Bottom) -1f else 1f
    fun dockY() = if (dock == MiniPlayerDock.Top) edge else (area.height - edge - card.height).coerceAtLeast(edge)

    fun switchDock() {
        if (switching) return
        switching = true
        scope.launch {
            val dir = toward()
            // Sigue alejándose hasta desvanecerse, con el contenido detrás.
            shift.animateTo(dir * travel, tween(150))
            presence.snapTo(0f)
            // Lo empujado pasa a topShown, que lo lleva a su sitio sin saltos.
            space.topShown.snapTo(space.contentOffset)
            space.pushing = false
            dock = if (dock == MiniPlayerDock.Top) MiniPlayerDock.Bottom else MiniPlayerDock.Top
            onMoved(dock)
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            // Sigue en el mismo sentido: entra desde un poco antes de su sitio.
            shift.snapTo(-dir * enterShift)
            // Aparece cuando el contenido ya dejó libre buena parte del hueco (se desliza en 350 ms).
            delay(100)
            launch { shift.animateTo(0f, tween(250, easing = FastOutSlowInEasing)) }
            presence.animateTo(1f, tween(250, easing = FastOutSlowInEasing))
            space.pushing = true
            switching = false
        }
    }

    val dragState = rememberDraggableState { delta ->
        if (switching) return@rememberDraggableState
        // Hacia el otro anclaje sigue al dedo a medias; en sentido contrario apenas cede.
        val next = shift.value + delta
        val applied = if (next * toward() < 0) delta * 0.15f else delta * 0.5f
        scope.launch { shift.snapTo(shift.value + applied) }
    }

    // El hueco no depende del anclaje: sigue al alto de la tarjeta y, al cerrarse, espera a que termine de salir.
    // Minimizar o maximizar anima el alto en cada frame; cambiar el hueco en cada uno volvería a medir la lista ~15 veces.
    // Así que se reserva una vez la medida mayor (la final, si ya se vio ese modo) y la exacta al asentarse.
    val currentCompact by rememberUpdatedState(layout.compact)
    LaunchedEffect(Unit) {
        var reserved = 0
        val settled = mutableMapOf<Boolean, Int>() // hueco asentado de cada modo (minimizado o no)
        snapshotFlow { if (currentVisible && card.height > 0) card.height + edge.roundToInt() else 0 }
            .collectLatest { target ->
                if (target == 0 && reserved > 0) delay(SETTLE_MS)
                if (target > 0 && reserved > 0 && target != reserved) {
                    val ahead = maxOf(target, reserved, settled[currentCompact] ?: 0)
                    if (ahead != reserved) {
                        reserved = ahead
                        space.reserved = ahead
                    }
                    delay(RESIZE_SETTLE_MS)
                }
                reserved = target
                space.reserved = target
                if (target > 0) settled[currentCompact] = target
            }
    }
    // Arriba el contenido baja en su capa, sin volver a medirse.
    LaunchedEffect(Unit) {
        var last = 0
        snapshotFlow { if (currentVisible && dock == MiniPlayerDock.Top && card.height > 0) card.height + edge.roundToInt() else 0 }
            .collectLatest { target ->
                // Cambiar de anclaje, aparecer o cerrar se desliza; minimizar o maximizar sigue a la tarjeta fotograma a fotograma.
                val resize = last > 0 && target > 0
                last = target
                if (resize) space.topShown.snapTo(target.toFloat())
                else space.topShown.animateTo(target.toFloat(), tween(350, easing = FastOutSlowInEasing))
            }
    }

    val maxWidth = with(density) { (area.width - 2 * margin).coerceAtLeast(0f).toDp() }

    Box(modifier.fillMaxSize().onSizeChanged { area = it }) {
        if (area == IntSize.Zero) return@Box
        val topLabel = stringResource(R.string.player_dock_top)
        val bottomLabel = stringResource(R.string.player_dock)
        Box(
            Modifier
                .offset { IntOffset((area.width - card.width) / 2, (dockY() + shift.value).roundToInt()) }
                .widthIn(max = maxWidth)
                .onSizeChanged { card = it }
                .semantics {
                    customActions = listOf(
                        if (dock == MiniPlayerDock.Bottom) CustomAccessibilityAction(topLabel) { switchDock(); true }
                        else CustomAccessibilityAction(bottomLabel) { switchDock(); true },
                    )
                }
                // Los toques cortos siguen siendo de los botones; pasado el umbral de arrastre el gesto es de la tarjeta.
                .draggable(
                    state = dragState,
                    orientation = Orientation.Vertical,
                    onDragStopped = { velocity ->
                        if (switching) return@draggable
                        if (shift.value * toward() >= threshold || velocity * toward() >= flingVelocity) switchDock()
                        else shift.animateTo(0f, spring())
                    },
                )
                .graphicsLayer { alpha = presence.value * (1f - abs(shift.value) / travel).coerceIn(0f, 1f) },
        ) {
            AnimatedVisibility(
                visible = visible,
                // Entra y sale por el borde donde está anclado.
                enter = slideInVertically { if (dock == MiniPlayerDock.Top) -it else it } + fadeIn(),
                exit = slideOutVertically { if (dock == MiniPlayerDock.Top) -it else it } + fadeOut(),
            ) {
                player()
            }
        }
    }
}

private const val SETTLE_MS = 300L
private const val RESIZE_SETTLE_MS = 60L // sin frames nuevos del alto durante esto, la animación terminó
