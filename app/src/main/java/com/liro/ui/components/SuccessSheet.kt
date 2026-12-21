package com.liro.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import androidx.annotation.DrawableRes
import com.liro.R

/** Qué salió bien: define el icono del aviso para que se distinga de un vistazo. */
enum class SuccessKind(@DrawableRes val icon: Int, val brand: Boolean) {
    Deleted(R.drawable.ic_delete, brand = false),
    Folder(R.drawable.ic_folder, brand = true),
    Download(R.drawable.ic_download, brand = true),
    Playlist(R.drawable.ic_playlist, brand = true),
}

/**
 * Aviso breve que sube desde abajo (p. ej. "Se eliminaron 3 canciones"). No bloquea la pantalla:
 * se va solo a los [SUCCESS_SHEET_MS] o deslizándolo hacia abajo. [message] null = oculto.
 * [kind] pone delante un círculo: papelera tenue al borrar, carpeta en Mint al crear o mover, ↓ en Mint al descargar.
 */
@Composable
fun SuccessSheet(message: AnnotatedString?, kind: SuccessKind, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    // El último texto y estilo se conservan para que la salida no cambie ni quede vacía.
    var shown by remember { mutableStateOf(AnnotatedString("")) }
    var shownKind by remember { mutableStateOf(kind) }
    if (message != null) {
        shown = message
        shownKind = kind
    }
    LaunchedEffect(message) {
        if (message != null) {
            delay(SUCCESS_SHEET_MS)
            onDismiss()
        }
    }
    AnimatedVisibility(
        visible = message != null,
        enter = slideInVertically(tween(350, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(250, easing = EaseInOut)),
        exit = slideOutVertically(tween(300, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(250, easing = EaseInOut)),
        modifier = modifier,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(16.dp),
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .draggable(rememberDraggableState { delta -> if (delta > 8f) onDismiss() }, Orientation.Vertical)
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                val colors = MaterialTheme.colorScheme
                val created = shownKind.brand
                Box(
                    Modifier
                        .size(36.dp)
                        .background(if (created) colors.primaryContainer else colors.surfaceContainerHighest, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(shownKind.icon),
                        contentDescription = null,
                        tint = if (created) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    shown,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private const val SUCCESS_SHEET_MS = 2_500L

/**
 * [template] con el nombre sustituido por un marcador (\u0000): el nombre va en el acento y semibold. Se parte la
 * plantilla (no se busca el nombre en el texto) para que una carpeta llamada "Carpeta" se resalte en su sitio.
 */
@Composable
fun highlighted(template: String, name: String): AnnotatedString {
    val (before, after) = template.split("\u0000", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
    val accent = MaterialTheme.colorScheme.tertiary
    return buildAnnotatedString {
        append(before)
        withStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold)) { append(name) }
        append(after)
    }
}
