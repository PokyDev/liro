package com.liro.ui.components

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.ui.theme.LiroTheme

/**
 * Cabecera: imagotipo, acceso a Ajustes y botón de tema (Sol en oscuro, Luna en claro).
 * En Buscar se suma la lupa a la derecha (empuja a los otros botones) y, al tocarla, el campo de búsqueda
 * se despliega desde la lupa y cubre la cabecera.
 */
@Composable
fun LiroHeader(
    darkTheme: Boolean,
    onSettingsClick: () -> Unit,
    onToggleTheme: () -> Unit,
    modifier: Modifier = Modifier,
    showSearchButton: Boolean = false,
    isSearchOpen: Boolean = false,
    query: String = "",
    onOpenSearch: () -> Unit = {},
    onQueryChange: (String) -> Unit = {},
    onCloseSearch: () -> Unit = {},
) {
    HeaderBar(modifier.padding(start = 20.dp, end = 8.dp)) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            val rowAlpha by animateFloatAsState(if (isSearchOpen) 0f else 1f, tween(200), label = "headerRowAlpha")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = rowAlpha }
                    // Oculta bajo el campo: ni toques ni TalkBack.
                    .then(if (isSearchOpen) Modifier.clearAndSetSemantics {} else Modifier),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Imagotipo(Modifier.height(30.dp))
                Spacer(Modifier.weight(1f))
                val tint = MaterialTheme.colorScheme.onSurfaceVariant
                IconButton(onClick = onSettingsClick, enabled = !isSearchOpen) {
                    Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings), tint = tint)
                }
                ThemeToggleButton(darkTheme, onToggleTheme, enabled = !isSearchOpen)
                // Al crecer su ancho, Ajustes y Tema se desplazan a la izquierda; al irse, vuelven a su sitio.
                AnimatedVisibility(
                    visible = showSearchButton,
                    enter = fadeIn(tween(300)) + expandHorizontally(tween(300, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween(250)) + shrinkHorizontally(tween(300, easing = FastOutSlowInEasing)),
                ) {
                    IconButton(onClick = onOpenSearch, enabled = !isSearchOpen) {
                        PulsingSearchIcon()
                    }
                }
            }
            // El campo nace donde está la lupa y se abre hacia la izquierda. (Sin el RowScope de HeaderBar: está dentro de un Box.)
            androidx.compose.animation.AnimatedVisibility(
                visible = isSearchOpen,
                enter = fadeIn(tween(250, delayMillis = 50)) +
                    expandHorizontally(tween(350, easing = FastOutSlowInEasing), expandFrom = Alignment.End),
                exit = fadeOut(tween(200)) +
                    shrinkHorizontally(tween(300, easing = FastOutSlowInEasing), shrinkTowards = Alignment.End),
            ) {
                SearchField(query, onQueryChange, onCloseSearch)
            }
        }
    }
}

/** Cambia de tema: Sol en oscuro, Luna en claro. Lo comparten el header principal y el detalle de una canción. */
@Composable
fun ThemeToggleButton(darkTheme: Boolean, onToggle: () -> Unit, enabled: Boolean = true) {
    IconButton(onClick = onToggle, enabled = enabled) {
        ThemeIcon(darkTheme, MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ThemeIcon(darkTheme: Boolean, tint: Color) {
    AnimatedContent(
        targetState = darkTheme,
        transitionSpec = {
            (fadeIn(tween(250)) + scaleIn(tween(250), initialScale = 0.6f)) togetherWith fadeOut(tween(150))
        },
        label = "themeIcon",
    ) { dark ->
        // El icono entrante gira desde +90° y el saliente se va hacia -90°: un cuarto de vuelta.
        val rotation by transition.animateFloat({ tween(250) }, label = "themeIconRotation") { state ->
            when (state) {
                EnterExitState.PreEnter -> 90f
                EnterExitState.Visible -> 0f
                EnterExitState.PostExit -> -90f
            }
        }
        Icon(
            painter = painterResource(if (dark) R.drawable.ic_theme_sun else R.drawable.ic_theme_moon),
            contentDescription = stringResource(if (dark) R.string.theme_to_light else R.string.theme_to_dark),
            tint = tint,
            modifier = Modifier.graphicsLayer { rotationZ = rotation },
        )
    }
}

/**
 * Lupa que late entre el gris de los iconos y el acento de marca para que se note que existe.
 * Opacidad mínima 0.7: aun en el punto más tenue conserva ≥ 3:1. Sin animaciones del sistema, se queda en el acento.
 */
@Composable
private fun PulsingSearchIcon() {
    val animationsOff = rememberAnimationsOff()
    val rest = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.tertiary // Mint en oscuro, Mint oscurecido en claro
    val pulse = if (animationsOff) {
        1f
    } else {
        val transition = rememberInfiniteTransition(label = "searchPulse")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "searchPulseValue",
        )
        value
    }
    Icon(
        painter = painterResource(R.drawable.ic_nav_search),
        contentDescription = stringResource(R.string.search_open),
        tint = lerp(rest, accent, pulse),
        modifier = Modifier.graphicsLayer { alpha = 0.7f + 0.3f * pulse },
    )
}

/** El usuario desactivó las animaciones del sistema: lo que late o cuenta se queda quieto. */
@Composable
fun rememberAnimationsOff(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** Píldora con lupa, texto y X. Al aparecer pide el foco para que salga el teclado. */
@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit, onClose: () -> Unit) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    val accent = MaterialTheme.colorScheme.tertiary
    val selection = TextSelectionColors(handleColor = accent, backgroundColor = accent.copy(alpha = 0.35f))
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().height(48.dp),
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
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    modifier = Modifier.weight(1f).focusRequester(focusRequester),
                    decorationBox = { field ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.search_placeholder),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            field()
                        }
                    },
                )
            }
            IconButton(onClick = onClose) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.search_close),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Barra superior común (header principal y Ajustes): misma altura y mismo margen con el borde del dispositivo.
 * Sin el inset del recorte de cámara: con la barra de estado oculta reservaba ~37dp; en su lugar, un margen fijo.
 */
@Composable
fun HeaderBar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Sin systemBars: MainActivity las oculta y su inset solo existe en el primer frame (el header saltaba al abrir).
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .padding(top = 16.dp)
            .height(64.dp)
            .then(modifier),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Flor con colores de marca fijos + wordmark teñido para que se lea en ambos temas. Las dos capas comparten viewport. */
@Composable
private fun Imagotipo(modifier: Modifier = Modifier) {
    Box(modifier.aspectRatio(4000f / 1550f)) {
        Image(painterResource(R.drawable.ic_imagotipo_flower), null, Modifier.matchParentSize())
        Image(
            painter = painterResource(R.drawable.ic_imagotipo_wordmark),
            contentDescription = stringResource(R.string.app_name),
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onBackground),
            modifier = Modifier.matchParentSize(),
        )
    }
}

@Preview(name = "Oscuro")
@Composable
private fun LiroHeaderDarkPreview() = LiroHeaderPreview(darkTheme = true)

@Preview(name = "Claro")
@Composable
private fun LiroHeaderLightPreview() = LiroHeaderPreview(darkTheme = false)

@Preview(name = "Buscando")
@Composable
private fun LiroHeaderSearchPreview() = LiroHeaderPreview(darkTheme = true, searching = true)

@Composable
private fun LiroHeaderPreview(darkTheme: Boolean, searching: Boolean = false) {
    LiroTheme(darkTheme = darkTheme) {
        Surface(color = MaterialTheme.colorScheme.background) {
            LiroHeader(
                darkTheme = darkTheme,
                onSettingsClick = {},
                onToggleTheme = {},
                showSearchButton = true,
                isSearchOpen = searching,
                query = if (searching) "Soda Stereo" else "",
            )
        }
    }
}
