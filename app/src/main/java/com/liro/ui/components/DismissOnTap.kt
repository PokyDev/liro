package com.liro.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

/**
 * "Tocar fuera cierra": mientras hay algo abierto (selección de la Biblioteca, su 🗑), un toque en cualquier sitio
 * salvo lo marcado con [keepOnTap] lo cierra y no hace nada más (el toque se consume antes de llegar a los hijos).
 * Arrastrar o desplazar no cuenta: solo un toque que no pasa del touch slop.
 */
class DismissOnTapState {
    internal val kept = mutableMapOf<Any, LayoutCoordinates>()
    internal var root: LayoutCoordinates? = null

    /** El último cierre vino de un toque fuera: el 🗑 se va con un fundido en vez de deslizarse. Lo consume quien lo use. */
    var fadeHide = false

    internal fun isKept(position: Offset): Boolean {
        val point = root?.takeIf { it.isAttached }?.localToRoot(position) ?: return false
        return kept.values.any { it.isAttached && it.boundsInRoot().contains(point) }
    }
}

val LocalDismissOnTap = compositionLocalOf<DismissOnTapState?> { null }

/** En la raíz de la pantalla. [onDismiss] se llama con el toque que cierra. */
@Composable
fun Modifier.dismissOnTap(state: DismissOnTapState, enabled: Boolean, onDismiss: () -> Unit): Modifier {
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    return onGloballyPositioned { state.root = it }.pointerInput(enabled) {
        if (!enabled) return@pointerInput
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            // Initial: la raíz lo ve antes que los hijos y puede quedárselo.
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (state.isKept(down.position)) return@awaitEachGesture
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                if ((change.position - down.position).getDistance() > slop) return@awaitEachGesture // es un arrastre
                if (!change.pressed) {
                    change.consume()
                    currentOnDismiss()
                    return@awaitEachGesture
                }
            }
        }
    }
}

/** Lo que sí responde a su toque mientras hay algo abierto (el ⋮, su menú, el 🗑, las filas al seleccionar). */
@Composable
fun Modifier.keepOnTap(): Modifier {
    val state = LocalDismissOnTap.current ?: return this
    val key = remember { Any() }
    DisposableEffect(state) { onDispose { state.kept.remove(key) } }
    return onGloballyPositioned { state.kept[key] = it }
}
