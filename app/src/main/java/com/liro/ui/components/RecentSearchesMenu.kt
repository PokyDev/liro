package com.liro.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.liro.R

/**
 * Búsquedas recientes que coinciden con lo escrito, flotando bajo el campo del buscador: no desplazan nada.
 * Sin foco propio (el teclado sigue). Entra y sale desplegándose desde el campo y cambia de alto con suavidad.
 * [width]: el del campo; [top]: dónde empieza, en px desde el campo.
 */
@Composable
internal fun RecentSearchesMenu(
    suggestions: List<String>,
    query: String,
    width: Dp,
    top: Int,
    onClick: (String) -> Unit,
) {
    val visible = remember { MutableTransitionState(false) }
    visible.targetState = suggestions.isNotEmpty()
    // Al cerrarse conserva la última lista y lo escrito con ella: se encoge entera, no vacía.
    val shown = remember { object { var items = suggestions; var typed = query } }
    if (suggestions.isNotEmpty()) {
        shown.items = suggestions
        shown.typed = query
    }
    if (!visible.currentState && !visible.targetState) return

    val items = shown.items
    val typed = shown.typed.trim()
    Popup(offset = IntOffset(0, top), properties = PopupProperties(focusable = false)) {
        AnimatedVisibility(
            visibleState = visible,
            enter = fadeIn(tween(200)) + expandVertically(tween(250, easing = FastOutSlowInEasing), expandFrom = Alignment.Top),
            exit = fadeOut(tween(150)) + shrinkVertically(tween(200, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Top),
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 6.dp,
                modifier = Modifier.width(width),
            ) {
                Column(Modifier.animateContentSize(tween(250, easing = FastOutSlowInEasing)).padding(vertical = 6.dp)) {
                    items.forEach { recent -> key(recent) { RecentSearchRow(recent, typed, onClick) } }
                }
            }
        }
    }
}

/** Reloj y la búsqueda, con lo escrito resaltado. Mismos márgenes que la lupa y el texto del campo, para que alineen. */
@Composable
private fun RecentSearchRow(recent: String, typed: String, onClick: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val text = remember(recent, typed, colors) {
        val start = recent.indexOf(typed, ignoreCase = true)
        buildAnnotatedString {
            if (start < 0 || typed.isEmpty()) return@buildAnnotatedString append(recent)
            append(recent.substring(0, start))
            withStyle(SpanStyle(color = colors.onSurface, fontWeight = FontWeight.SemiBold)) {
                append(recent.substring(start, start + typed.length))
            }
            append(recent.substring(start + typed.length))
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable(onClickLabel = stringResource(R.string.search_recent_action)) { onClick(recent) }
            .padding(start = 16.dp, end = 16.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_history),
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
