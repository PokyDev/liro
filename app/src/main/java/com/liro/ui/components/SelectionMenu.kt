package com.liro.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.annotation.DrawableRes
import com.liro.R
import com.liro.ui.theme.LiroTheme
import kotlinx.coroutines.launch

/** ⋮ del modo selección (Biblioteca y Buscar): late para que se note y abre [SelectionSheet]. */
@Composable
fun SelectionMenuButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier.keepOnTap()) {
        PulsingIcon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.library_select_menu))
    }
}

/**
 * Hoja inferior con el estilo de la de crear carpeta: [title], "Mover a" (las carpetas posibles, como árbol; solo si hay)
 * y la acción principal a todo el ancho, con relleno siempre visible. La usan el ⋮ de selección ("Eliminar" en la
 * Biblioteca, "Descargar" en Buscar) y el corazón ("¿Eliminar de favoritos?", que abre ya armada).
 * Mover es un solo toque y baja la hoja: se deshace moviendo otra vez.
 * La acción pide dos toques: el primero la cambia a "¿Seguro?" con un velo que se retira en [DOWNLOAD_CONFIRM_MS];
 * si se acaba, el ViewModel la desarma (o cierra la hoja) y no pasa nada. El segundo la hace y baja la hoja.
 * Se cierra también tocando el velo, deslizando el asa hacia abajo o con Back. Si [open] pasa a false desde fuera,
 * baja con su animación en vez de desaparecer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionSheet(
    open: Boolean,
    title: String,
    actionLabel: String,
    actionTone: ConfirmTone,
    actionArmed: Boolean,
    onActionClick: () -> Unit,
    onDismiss: () -> Unit,
    moveTargets: List<MoveTarget> = emptyList(),
    onMoveTo: (Long) -> Unit = {},
    armedLabel: String = stringResource(R.string.delete_sure),
    /** Título de la sección de destinos: "Mover a" (carpetas) o "Añadir a" (listas). */
    moveTitle: String = stringResource(R.string.move_to),
    /** Icono de los destinos con nombre (la raíz, sin nombre, lleva el de la Biblioteca). */
    @DrawableRes targetIcon: Int = R.drawable.ic_folder,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(open) {
        if (open) {
            shown = true
        } else if (shown) {
            sheetState.hide()
            shown = false
        }
    }
    if (!open && !shown) return
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        SelectionSheetContent(
            title = title,
            actionLabel = actionLabel,
            armedLabel = armedLabel,
            actionTone = actionTone,
            actionArmed = actionArmed,
            moveTargets = moveTargets,
            moveTitle = moveTitle,
            targetIcon = targetIcon,
            onMoveTo = { id ->
                onMoveTo(id)
                scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
            },
            onActionClick = {
                val confirms = actionArmed // el segundo toque la hace: el aviso de abajo lo confirma
                onActionClick()
                if (confirms) scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
            },
        )
    }
}

@Composable
private fun SelectionSheetContent(
    title: String,
    actionLabel: String,
    actionTone: ConfirmTone,
    actionArmed: Boolean,
    onActionClick: () -> Unit,
    armedLabel: String = stringResource(R.string.delete_sure),
    moveTargets: List<MoveTarget> = emptyList(),
    onMoveTo: (Long) -> Unit = {},
    moveTitle: String = stringResource(R.string.move_to),
    @DrawableRes targetIcon: Int = R.drawable.ic_folder,
) {
    Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
        if (moveTargets.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            MoveTargets(moveTargets, moveTitle, targetIcon, onMoveTo)
        }
        Spacer(Modifier.height(20.dp))
        ConfirmButton(
            label = actionLabel,
            armedLabel = armedLabel,
            armed = actionArmed,
            onClick = onActionClick,
            modifier = Modifier.fillMaxWidth(),
            tone = actionTone,
            filled = true,
        )
    }
}

/** Destino de "Mover a": [name] null es la raíz de la Biblioteca. [depth] sangra la fila para que se lea el árbol. */
data class MoveTarget(val id: Long, val name: String?, val depth: Int)

/** "Mover a" (o "Añadir a") y los destinos posibles, con scroll propio a partir de unas 5 filas para que "Eliminar" siga a la vista. */
@Composable
private fun MoveTargets(targets: List<MoveTarget>, title: String, @DrawableRes icon: Int, onMoveTo: (Long) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = colors.onSurfaceVariant,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(4.dp))
    Column(Modifier.heightIn(max = 264.dp).verticalScroll(rememberScrollState())) {
        targets.forEach { target ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button) { onMoveTo(target.id) }
                    .padding(start = 8.dp + 20.dp * target.depth, end = 8.dp),
            ) {
                Icon(
                    painterResource(if (target.name == null) R.drawable.ic_nav_library else icon),
                    contentDescription = null,
                    tint = colors.tertiary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(16.dp))
                Text(
                    target.name ?: stringResource(R.string.library_root),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Peligro: borra algo (rojo). Marca: crea o descarga algo (Mint). */
enum class ConfirmTone { Danger, Brand }

/**
 * Píldora de dos toques. El primero la arma: pasa a [armedLabel] sobre un relleno fijo con un velo que se retira en
 * [DOWNLOAD_CONFIRM_MS]. El segundo, dentro de plazo, confirma; si se acaba, el ViewModel la desarma.
 * [filled]: el relleno se ve también en reposo (botón principal de una hoja); deshabilitado, gris como en Material.
 */
@Composable
fun ConfirmButton(
    label: String,
    armedLabel: String,
    armed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: ConfirmTone = ConfirmTone.Danger,
    enabled: Boolean = true,
    filled: Boolean = false,
) {
    val remaining = rememberArmedCountdown(armed)
    val fillAlpha by animateFloatAsState(if (armed || filled) 1f else 0f, tween(200, easing = EaseInOut), label = "confirmFillAlpha")
    val colors = MaterialTheme.colorScheme
    val fillTarget = when {
        filled && !enabled -> colors.onSurface.copy(alpha = 0.12f)
        tone == ConfirmTone.Danger -> colors.errorContainer
        else -> colors.primaryContainer
    }
    // Gris ↔ Mint (al escribir o vaciar el nombre) cambia con un fundido, no de golpe.
    val fill by animateColorAsState(fillTarget, tween(250, easing = EaseInOut), label = "confirmFill")
    // El velo y el texto armado se leen sobre el relleno; el texto en reposo, sobre el menú o el fondo.
    val onFill = if (tone == ConfirmTone.Danger) colors.onErrorContainer else colors.onPrimaryContainer
    val restTarget = when {
        filled && !enabled -> colors.onSurfaceVariant // legible sobre el gris: el botón se entiende aunque no se pueda usar
        !enabled -> colors.onSurface.copy(alpha = 0.38f)
        filled -> onFill
        tone == ConfirmTone.Danger -> colors.error
        else -> colors.tertiary // Mint en oscuro, Mint oscurecido en claro: Mint no se lee como texto sobre claro
    }
    val rest by animateColorAsState(restTarget, tween(250, easing = EaseInOut), label = "confirmRest")
    // Botón propio en vez de DropdownMenuItem: forma de píldora y el relleno recortado a ella.
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .widthIn(min = 144.dp)
            .heightIn(min = 48.dp)
            .clip(PillShape)
            // La píldora queda llena; la cuenta atrás es un velo algo más oscuro que se retira encima.
            // Se lee solo al dibujar: la cuenta atrás no recompone en cada frame.
            .drawBehind {
                drawRect(fill.copy(alpha = fill.alpha * fillAlpha)) // multiplica: el gris deshabilitado ya trae su opacidad
                drawRect(onFill.copy(alpha = 0.14f * fillAlpha), size = Size(size.width * remaining.value, size.height))
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        AnimatedContent(
            targetState = armed,
            transitionSpec = { fadeIn(tween(200, easing = EaseInOut)) togetherWith fadeOut(tween(200, easing = EaseInOut)) },
            contentAlignment = Alignment.Center,
            label = "confirmLabel",
        ) { shownArmed ->
            Text(
                if (shownArmed) armedLabel else label,
                style = MaterialTheme.typography.titleSmall,
                color = if (shownArmed) onFill else rest,
            )
        }
    }
}

/** 1 → 0 en [DOWNLOAD_CONFIRM_MS] cada vez que se arma; con las animaciones del sistema desactivadas se queda en 1. */
@Composable
private fun rememberArmedCountdown(armed: Boolean): Animatable<Float, AnimationVector1D> {
    val animationsOff = rememberAnimationsOff()
    val remaining = remember { Animatable(1f) }
    LaunchedEffect(armed) {
        if (!armed) return@LaunchedEffect
        remaining.snapTo(1f)
        if (!animationsOff) remaining.animateTo(0f, tween(DOWNLOAD_CONFIRM_MS, easing = LinearEasing))
    }
    return remaining
}

private val PillShape = RoundedCornerShape(percent = 50)

@Preview(name = "Oscuro")
@Composable
private fun SelectionSheetPreview() {
    LiroTheme {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            SelectionSheetContent(
                title = stringResource(R.string.library_select_menu),
                actionLabel = stringResource(R.string.delete),
                actionTone = ConfirmTone.Danger,
                actionArmed = false,
                onActionClick = {},
                moveTargets = listOf(MoveTarget(0, null, 0), MoveTarget(1, "Gym", 1), MoveTarget(2, "Rock", 2), MoveTarget(3, "Para el bus", 1)),
            )
        }
    }
}

@Preview(name = "Claro · armado")
@Composable
private fun SelectionSheetArmedPreview() {
    LiroTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            SelectionSheetContent(stringResource(R.string.library_select_menu), stringResource(R.string.delete), ConfirmTone.Danger, actionArmed = true, onActionClick = {})
        }
    }
}

@Preview(name = "Oscuro · Buscar")
@Composable
private fun SelectionSheetDownloadPreview() {
    LiroTheme {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            SelectionSheetContent(stringResource(R.string.library_select_menu), stringResource(R.string.download), ConfirmTone.Brand, actionArmed = false, onActionClick = {})
        }
    }
}

@Preview(name = "Oscuro · Favoritos")
@Composable
private fun SelectionSheetFavoritePreview() {
    LiroTheme {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            val sure = stringResource(R.string.favorite_remove_sure)
            SelectionSheetContent("Tití me preguntó", sure, ConfirmTone.Danger, actionArmed = true, onActionClick = {}, armedLabel = sure)
        }
    }
}
