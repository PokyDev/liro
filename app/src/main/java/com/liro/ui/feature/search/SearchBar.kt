package com.liro.ui.feature.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.ui.theme.LiroTheme

/**
 * Barra de Buscar, siempre bajo el header. Vacía, la pista es tu última búsqueda. Escribiendo, detrás del cursor se lee
 * en gris lo que la completa ([completion], de tus recientes): tocarlo o pulsar Buscar en el teclado lo acepta.
 *
 * El texto vive aquí ([TextFieldValue]) para poder dejar el cursor al final al completar o borrar; la barra es la única
 * que cambia la query.
 */
@Composable
fun SearchBar(
    query: String,
    lastSearch: String?,
    completion: String?,
    onQueryChange: (String) -> Unit,
    /** Buscar en el teclado, ya con lo que completa aceptado: guarda la búsqueda. */
    onSearchSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(query, TextRange(query.length)))
    }
    var focused by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    // Solo si sigue encajando con lo escrito ahora (la query del estado llega un instante después).
    val rest = completion
        ?.takeIf { focused && it.length > field.text.length && it.startsWith(field.text, ignoreCase = true) }
        ?.substring(field.text.length)
    val setText: (String) -> Unit = { text ->
        field = TextFieldValue(text, TextRange(text.length))
        onQueryChange(text)
    }

    val accent = MaterialTheme.colorScheme.tertiary
    val hintColor = MaterialTheme.colorScheme.onSurfaceVariant
    val textStyle = MaterialTheme.typography.bodyLarge
    val selection = TextSelectionColors(handleColor = accent, backgroundColor = accent.copy(alpha = 0.35f))
    val hint = lastSearch ?: stringResource(R.string.search_placeholder)
    val hintDescription = lastSearch?.let { stringResource(R.string.search_last_hint, it) } ?: hint
    val completeLabel = stringResource(R.string.search_complete)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth().height(48.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(16.dp))
            Icon(
                painter = painterResource(R.drawable.ic_nav_search),
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            CompositionLocalProvider(LocalTextSelectionColors provides selection) {
                BasicTextField(
                    value = field,
                    onValueChange = {
                        val changed = it.text != field.text
                        field = it
                        if (changed) onQueryChange(it.text)
                    },
                    singleLine = true,
                    textStyle = textStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        if (rest != null) setText(completion!!)
                        onSearchSubmit()
                        keyboard?.hide()
                    }),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .onFocusChanged { focused = it.isFocused }
                        .semantics { if (field.text.isEmpty()) contentDescription = hintDescription },
                    decorationBox = { inner ->
                        Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                            // BasicTextField da al campo un ancho mínimo de 10 «H»: se recorta a lo escrito para que el gris vaya pegado.
                            val fit = if (rest == null) Modifier else with(density) {
                                Modifier.widthIn(max = measurer.measure(field.text, textStyle).size.width.toDp() + 2.dp)
                            }
                            // Sin peso: la Row mide primero lo escrito, que siempre se ve; el gris se lleva solo lo que sobra.
                            Box(fit, contentAlignment = Alignment.CenterStart) {
                                if (field.text.isEmpty()) {
                                    Text(hint, style = textStyle, color = hintColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                inner()
                            }
                            if (rest != null) {
                                // A todo el alto de la barra: el toque no tiene que acertar en la línea de texto.
                                Text(
                                    text = rest,
                                    style = textStyle,
                                    color = hintColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .clickable(onClickLabel = completeLabel) { setText(completion!!) }
                                        .fillMaxHeight()
                                        .wrapContentHeight(Alignment.CenterVertically),
                                )
                            }
                        }
                    },
                )
            }
            // Borra lo escrito: el foco y el teclado se quedan.
            AnimatedVisibility(
                visible = field.text.isNotEmpty(),
                enter = fadeIn(tween(200)) + expandHorizontally(tween(250, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(150)) + shrinkHorizontally(tween(250, easing = FastOutSlowInEasing)),
            ) {
                IconButton(onClick = { setText("") }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_eraser),
                        contentDescription = stringResource(R.string.search_clear),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
        }
    }
}

@Preview(name = "Oscuro · pista con la última búsqueda")
@Composable
private fun SearchBarHintPreview() {
    LiroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            SearchBar("", "Soda Stereo", null, {}, {})
        }
    }
}

@Preview(name = "Claro · sin historial")
@Composable
private fun SearchBarEmptyPreview() {
    LiroTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            SearchBar("", null, null, {}, {})
        }
    }
}
