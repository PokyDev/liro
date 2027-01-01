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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.unit.dp
import com.liro.R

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
 * Cambiar de puesto una fila arrastrándola (Biblioteca, listas de Favoritos y cola del reproductor): la que se lleva ocupa el
 * puesto bajo el dedo y las demás se apartan. El orden es provisional hasta [finish]. Las filas se identifican por su clave.
 */
@Stable
class ReorderState(private val onMove: () -> Unit = {}) {
    /** La fila que se lleva; null si no se está reordenando. */
    var key by mutableStateOf<String?>(null)
        private set
    private val order = mutableStateListOf<String>()
    private var initial = emptyList<String>()
    private val rows = HashMap<String, Rect>()

    /** Dónde está cada fila, en coordenadas de la raíz. */
    fun place(key: String, bounds: Rect) {
        rows[key] = bounds
    }

    fun forget(key: String) {
        rows.remove(key)
    }

    fun start(key: String, keys: List<String>) {
        initial = keys
        order.clear()
        order.addAll(keys)
        this.key = key
    }

    /** El dedo está en [position]. Por debajo de la última fila, es el último puesto. */
    fun dragTo(position: Offset) {
        val from = order.indexOf(key ?: return)
        val over = order.indexOfFirst { rows[it]?.let { row -> position.y >= row.top && position.y < row.bottom } == true }
        // Una fila fuera de la pantalla consta vacía: no dice nada.
        val past = rows[order.lastOrNull()]?.let { !it.isEmpty && position.y >= it.bottom } == true
        if (from < 0 || over < 0 && !past) return
        // Solo al pasar la mitad de la otra fila: mientras se aparta sigue bajo el dedo, y si no los dos puestos bailarían.
        val middle = rows[order.getOrNull(over)]?.center?.y ?: position.y
        val to = when {
            over < 0 -> order.lastIndex
            over > from && position.y < middle -> over - 1
            over < from && position.y > middle -> over + 1
            else -> over
        }
        if (from == to) return
        order.add(to, order.removeAt(from))
        onMove()
    }

    fun cancel() {
        key = null
    }

    /** Al soltar: el orden nuevo, o null si quedó como estaba. */
    fun finish(): List<String>? {
        if (key == null) return null
        key = null
        return order.toList().takeIf { it != initial }
    }

    /** [items] como se ven ahora. Lo que llegó a mitad del arrastre va al final. */
    fun <T> sorted(items: List<T>, keyOf: (T) -> String): List<T> {
        if (key == null) return items
        val byKey = items.associateBy(keyOf)
        return order.mapNotNull { byKey[it] } + items.filter { keyOf(it) !in order }
    }
}

/** Vibra con cada cambio de puesto. */
@Composable
fun rememberReorderState(): ReorderState {
    val haptic = LocalHapticFeedback.current
    return remember(haptic) { ReorderState { haptic.performHapticFeedback(HapticFeedbackType.SegmentTick) } }
}

/** "Subir" y "Bajar" para TalkBack, que no arrastra: [onReorder] recibe [keys] con la de [index] un puesto más allá. */
@Composable
fun reorderActions(keys: List<String>, index: Int, onReorder: (List<String>) -> Unit): List<CustomAccessibilityAction> {
    fun move(label: String, to: Int) = CustomAccessibilityAction(label) {
        onReorder(keys.toMutableList().apply { add(to, removeAt(index)) })
        true
    }.takeIf { to in keys.indices }
    return listOfNotNull(
        move(stringResource(R.string.playlist_move_up), index - 1),
        move(stringResource(R.string.playlist_move_down), index + 1),
    )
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
    /** El destino en ese punto de la raíz, o null. Puede tener efectos (sobre la ←, o cambiar de puesto una fila). */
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
