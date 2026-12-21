package com.liro.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp

/** A esta distancia del borde de la lista, arrastrar la desplaza. */
private val AutoScrollEdge = 64.dp

/**
 * Lo que se arrastra (Biblioteca y Favoritos): dónde está el dedo (en coordenadas de la raíz) y sobre qué se soltaría.
 * La pantalla registra su lista en [list] y [listBounds] para que se desplace sola cerca de los bordes.
 */
open class DragDropState {
    var active by mutableStateOf(false)
    var position by mutableStateOf(Offset.Zero)
    /** El destino bajo el dedo (lo que signifique para la pantalla: carpeta, lista, puesto). null = ninguno. */
    var target by mutableStateOf<Long?>(null)
    var list by mutableStateOf<LazyListState?>(null)
    var listBounds by mutableStateOf(Rect.Zero)

    /** true: la lista no se desplaza sola (el dedo espera sobre otra cosa, como la ← del header). */
    open val holdScroll: Boolean get() = false

    internal var retarget: () -> Unit = {}

    /** Vuelve a mirar qué hay bajo el dedo (la lista cambió sin que el dedo se moviera). */
    fun updateTarget() = retarget()

    /** Lo llama la fila con la pulsación larga; a partir de ahí el dedo lo sigue [DragDropBox]. */
    fun start(at: Offset) {
        position = at
        active = true // el destino espera al primer movimiento: la fila aún no consta como marcada
    }

    /** Al soltar. Quien herede limpia aquí lo suyo. */
    open fun end() {
        active = false
        target = null
    }
}

/**
 * Contenedor de una pantalla donde se arrastra: mientras [DragDropState.active], el dedo es suyo antes que de la lista
 * (pase Initial, así no hay scroll ni toques debajo y no se pierde si el auto-scroll desecha la fila que lo empezó).
 * Cambiar de destino vibra; cerca del borde de la lista, se desplaza sola (más rápido cuanto más cerca). Encima de todo,
 * sin recibir toques, [badge] sigue al dedo un poco por encima para que no lo tape. Soltar llama a [onDrop] con el destino.
 */
@Composable
fun DragDropBox(
    state: DragDropState,
    /** El destino en ese punto de la raíz, o null. Puede tener efectos (la Biblioteca mira ahí si está sobre la ←). */
    findTarget: (Offset) -> Long?,
    onDrop: (target: Long?) -> Unit,
    badge: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val currentFind by rememberUpdatedState(findTarget)
    val currentDrop by rememberUpdatedState(onDrop)
    var origin by remember { mutableStateOf(Offset.Zero) }
    SideEffect {
        state.retarget = {
            val target = currentFind(state.position)
            if (target != state.target && target != null) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            state.target = target
        }
    }
    LaunchedEffect(state.active) {
        if (!state.active) return@LaunchedEffect
        val edge = with(density) { AutoScrollEdge.toPx() }
        val maxStep = with(density) { 12.dp.toPx() }
        while (true) {
            withFrameNanos { }
            val y = state.position.y
            val bounds = state.listBounds
            val step = when {
                state.holdScroll -> 0f
                y < bounds.top + edge -> -maxStep * (1f - ((y - bounds.top) / edge).coerceIn(0f, 1f))
                y > bounds.bottom - edge -> maxStep * (1f - ((bounds.bottom - y) / edge).coerceIn(0f, 1f))
                else -> 0f
            }
            if (step != 0f && state.list?.scrollBy(step) != 0f) state.updateTarget()
        }
    }
    Box(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot() }
            .pointerInput(state) {
                awaitPointerEventScope {
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.first()
                        if (!state.active) continue
                        change.consume()
                        if (change.pressed) {
                            state.position = origin + change.position
                            state.updateTarget()
                        } else {
                            val target = state.target
                            state.end()
                            currentDrop(target)
                        }
                    }
                }
            },
    ) {
        content()
        AnimatedVisibility(
            visible = state.active,
            enter = fadeIn(tween(150)) + scaleIn(tween(200, easing = FastOutSlowInEasing), initialScale = 0.6f),
            exit = fadeOut(tween(200, easing = EaseInOut)) + scaleOut(tween(200), targetScale = 0.6f),
            modifier = Modifier.graphicsLayer {
                translationX = state.position.x - origin.x - size.width / 2
                translationY = state.position.y - origin.y - size.height - 24.dp.toPx()
            },
        ) {
            badge()
        }
    }
}

/**
 * Ficha que sigue al dedo: la portada genérica de lo que se mueve ([icon]), apilada si son varias, con el número en un
 * círculo Mint (Charcoal encima, 11.6:1 en los dos temas).
 */
@Composable
fun DragBadge(count: Int, @DrawableRes icon: Int) {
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
        DragTile(icon)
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
