package com.liro.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.model.Song

/**
 * Fila que se marca manteniéndola pulsada (vibra). Con algo marcado, el toque de la fila marca o desmarca (lo decide
 * su contenido) y no cuenta como "tocar fuera". Sin gestos horizontales: no compiten con deslizar entre pestañas.
 * TalkBack tiene la acción "Seleccionar"/"Quitar selección".
 */
@Composable
fun SelectableRow(
    selected: Boolean,
    selecting: Boolean,
    /** null: no se marca, solo se arrastra (la cola del reproductor). */
    onToggle: (() -> Unit)?,
    /** Pulsación larga, con el dedo en coordenadas de la raíz (la Biblioteca empieza ahí el arrastre). */
    onLongPress: (Offset) -> Unit,
    modifier: Modifier = Modifier,
    /** Se está arrastrando esta fila: se atenúa (leído solo al dibujar). */
    dimmed: () -> Boolean = { false },
    /** Más acciones de TalkBack además de "Seleccionar" (p. ej. "Subir" y "Bajar" en una lista). */
    actions: List<CustomAccessibilityAction> = emptyList(),
    content: @Composable () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val selectLabel = stringResource(if (selected) R.string.library_unselect else R.string.library_select)
    Box(
        modifier
            .then(if (selecting) Modifier.keepOnTap() else Modifier)
            .semantics { customActions = listOfNotNull(onToggle?.let { CustomAccessibilityAction(selectLabel) { it(); true } }) + actions }
            .onGloballyPositioned { coordinates = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val longPress = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    coordinates?.let { currentOnLongPress(it.localToRoot(longPress.position)) }
                    // Hasta soltar, el dedo ya no es de la fila: si no, el toque del contenido desmarcaría lo recién marcado.
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                }
            }
            .graphicsLayer { alpha = if (dimmed()) 0.45f else 1f },
    ) { content() }
}

/**
 * Marca de seleccionada sobre la portada o el cuadro de la carpeta. No recibe toques.
 * Canción: Mint con ✓ Charcoal (11.6:1 en los dos temas). Carpeta: inverso (blanco con ✓ Charcoal en oscuro,
 * Charcoal con ✓ blanco en claro), para que se distinga de un vistazo qué tipo de selección es.
 */
@Composable
fun BoxScope.SelectedMark(
    visible: Boolean,
    color: Color = MaterialTheme.colorScheme.primaryContainer,
    onColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.matchParentSize(),
        enter = fadeIn(tween(200, easing = EaseInOut)) + scaleIn(tween(200, easing = EaseInOut), initialScale = 0.8f),
        exit = fadeOut(tween(250, easing = EaseInOut)), // solo opacidad, también al limpiar la selección tocando fuera
    ) {
        Box(Modifier.fillMaxSize().background(color.copy(alpha = 0.88f)), contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null, // el estado lo anuncia la fila (selected)
                tint = onColor,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}
/**
 * Fila de canción (Buscar, Inicio) con la selección de la Biblioteca ([SelectableRow]), sin arrastre: mantenerla pulsada la
 * marca; seleccionando, tocarla marca o desmarca en vez de reproducir.
 */
@Composable
fun SelectableSongRow(
    song: Song,
    selected: Boolean,
    selecting: Boolean,
    onToggle: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    /** Recibe si se oculta (seleccionando). */
    favorite: (@Composable (hidden: Boolean) -> Unit)? = null,
) {
    SelectableRow(
        selected = selected,
        selecting = selecting,
        onToggle = onToggle,
        onLongPress = { if (!selected) onToggle() },
        modifier = modifier.semantics { if (selecting) this.selected = selected },
    ) {
        SongItem(
            song = song,
            onClick = { if (selecting) onToggle() else onClick() },
            trailing = trailing,
            artworkOverlay = { SelectedMark(selected) },
            favorite = favorite?.let { { it(selecting) } },
        )
    }
}

