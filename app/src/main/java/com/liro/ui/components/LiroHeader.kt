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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.ui.theme.LiroTheme

/**
 * Cabecera: imagotipo, acceso a Ajustes y botón de tema (Sol en oscuro, Luna en claro).
 * Con algo marcado (Biblioteca o Buscar) entra delante de Ajustes el ⋮ de la selección. En Biblioteca, si no, el botón
 * de crear carpeta;
 * dentro de una carpeta, el imagotipo se funde a ← y su nombre.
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
    /** Buscar en el teclado. */
    onSearchSubmit: () -> Unit = {},
    /** Búsquedas recientes que coinciden con lo escrito: flotan bajo el campo. */
    suggestions: List<String> = emptyList(),
    onSuggestionClick: (String) -> Unit = {},
    showSelectionMenu: Boolean = false,
    /** Acción principal de la hoja del ⋮: "Eliminar" en la Biblioteca, "Descargar" en Buscar. */
    selectionAction: String = "",
    selectionTone: ConfirmTone = ConfirmTone.Danger,
    selectionArmed: Boolean = false,
    onSelectionAction: () -> Unit = {},
    showCreateFolder: Boolean = false,
    createFolderMenu: @Composable () -> Unit = {},
    moveTargets: List<MoveTarget> = emptyList(),
    onMoveTo: (Long) -> Unit = {},
    /** Biblioteca dentro de una carpeta: su nombre sustituye al imagotipo, con ← para subir. null = imagotipo. */
    folderTitle: String? = null,
    onFolderBack: () -> Unit = {},
    /** Dónde queda la ← (para soltar encima al arrastrar). */
    folderBackModifier: Modifier = Modifier,
    /** Arrastrando sobre la ←: cuánto falta para subir (0..1). Se lee al dibujar. */
    folderBackProgress: () -> Float = { 0f },
) {
    var selectionSheetOpen by remember { mutableStateOf(false) }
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
                AnimatedContent(
                    targetState = folderTitle,
                    transitionSpec = { fadeIn(tween(250, delayMillis = 50)) togetherWith fadeOut(tween(200)) },
                    contentAlignment = Alignment.CenterStart,
                    label = "headerTitle",
                    modifier = Modifier.weight(1f),
                ) { title ->
                    if (title == null) {
                        // wrapContentWidth: AnimatedContent impone todo el ancho y, con aspectRatio, el imagotipo crecería en alto.
                        Imagotipo(Modifier.wrapContentWidth(Alignment.Start).height(30.dp))
                    } else {
                        // El icono de ← queda donde empieza el imagotipo (el botón de 48 dp tiene 12 dp de aire).
                        val accent = MaterialTheme.colorScheme.tertiary
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.wrapContentWidth(Alignment.Start).offset(x = (-12).dp)) {
                            IconButton(onClick = onFolderBack, modifier = folderBackModifier.drawBehind { drawDropProgress(folderBackProgress(), accent) }) {
                                Icon(
                                    painterResource(R.drawable.ic_arrow_back),
                                    stringResource(R.string.folder_back),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Text(
                                title,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.semantics { heading() },
                            )
                        }
                    }
                }
                // Biblioteca: crear carpeta a la izquierda de Ajustes. Seleccionando cede su sitio al ⋮ (los dos se despliegan a la vez).
                AnimatedVisibility(
                    visible = showCreateFolder && !showSelectionMenu,
                    enter = fadeIn(tween(300)) + expandHorizontally(tween(300, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween(250)) + shrinkHorizontally(tween(300, easing = FastOutSlowInEasing)),
                ) {
                    createFolderMenu()
                }
                // Con algo marcado: el ⋮ entra a la izquierda de Ajustes y los desplaza, como la lupa.
                AnimatedVisibility(
                    visible = showSelectionMenu,
                    enter = fadeIn(tween(300)) + expandHorizontally(tween(300, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween(250)) + shrinkHorizontally(tween(300, easing = FastOutSlowInEasing)),
                ) {
                    SelectionMenuButton(onClick = { selectionSheetOpen = true })
                }
                // Fuera del AnimatedVisibility: al borrar, el ⋮ se va y la hoja debe poder bajar con su animación.
                SelectionSheet(
                    open = selectionSheetOpen,
                    title = stringResource(R.string.library_select_menu),
                    actionLabel = selectionAction,
                    actionTone = selectionTone,
                    actionArmed = selectionArmed,
                    onActionClick = onSelectionAction,
                    moveTargets = moveTargets,
                    onMoveTo = onMoveTo,
                    onDismiss = { selectionSheetOpen = false },
                )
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
                        PulsingIcon(painterResource(R.drawable.ic_nav_search), stringResource(R.string.search_open))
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
                SearchField(query, onQueryChange, onCloseSearch, onSearchSubmit, suggestions, onSuggestionClick)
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

/** Sol en oscuro, Luna en claro, con un cuarto de vuelta al cambiar. También lo usa la fila de Ajustes. */
@Composable
fun ThemeIcon(darkTheme: Boolean, tint: Color) {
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

/** Arrastrando sobre la ←: un círculo tenue y un arco que se completa cuando va a subir. */
private fun DrawScope.drawDropProgress(progress: Float, color: Color) {
    if (progress <= 0f) return
    val radius = 20.dp.toPx()
    drawCircle(color.copy(alpha = 0.12f), radius)
    val stroke = 2.5.dp.toPx()
    drawArc(
        color = color,
        startAngle = -90f,
        sweepAngle = 360f * progress,
        useCenter = false,
        topLeft = center - Offset(radius, radius),
        size = Size(radius * 2, radius * 2),
        style = Stroke(stroke, cap = StrokeCap.Round),
    )
}

/**
 * Icono que late entre el gris de los iconos y el acento de marca para que se note que existe (la lupa, el ⋮ de la selección).
 * Opacidad mínima 0.7: aun en el punto más tenue conserva ≥ 3:1. Sin animaciones del sistema, se queda en el acento.
 */
@Composable
internal fun PulsingIcon(painter: Painter, contentDescription: String) {
    val animationsOff = rememberAnimationsOff()
    val rest = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.tertiary // Mint en oscuro, Mint oscurecido en claro
    // Se lee solo al dibujar (TintedIcon y graphicsLayer): el latido no recompone en cada frame.
    val pulse: () -> Float = if (animationsOff) {
        { 1f }
    } else {
        val transition = rememberInfiniteTransition(label = "searchPulse")
        val value = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "searchPulseValue",
        )
        value::value
    }
    TintedIcon(
        painter = painter,
        contentDescription = contentDescription,
        tint = { lerp(rest, accent, pulse()) },
        modifier = Modifier.graphicsLayer { alpha = 0.7f + 0.3f * pulse() },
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

/**
 * Píldora con lupa, texto, borrador (con texto) y X. Al aparecer pide el foco para que salga el teclado.
 * Bajo ella flotan las búsquedas recientes que coinciden ([RecentSearchesMenu]).
 */
@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    onSubmit: () -> Unit,
    suggestions: List<String>,
    onSuggestionClick: (String) -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    val accent = MaterialTheme.colorScheme.tertiary
    val selection = TextSelectionColors(handleColor = accent, backgroundColor = accent.copy(alpha = 0.35f))
    val density = LocalDensity.current
    var fieldSize by remember { mutableStateOf(IntSize.Zero) }
    RecentSearchesMenu(
        suggestions = suggestions,
        query = query,
        width = with(density) { fieldSize.width.toDp() },
        top = fieldSize.height + with(density) { 6.dp.roundToPx() },
        onClick = onSuggestionClick,
    )
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().height(48.dp).onSizeChanged { fieldSize = it },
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
                    keyboardActions = KeyboardActions(onSearch = { onSubmit(); keyboard?.hide() }),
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
            // Borra lo escrito sin cerrar el campo: el foco y el teclado se quedan.
            AnimatedVisibility(
                visible = query.isNotEmpty(),
                enter = fadeIn(tween(200)) + expandHorizontally(tween(250, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(150)) + shrinkHorizontally(tween(250, easing = FastOutSlowInEasing)),
            ) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_eraser),
                        contentDescription = stringResource(R.string.search_clear),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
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
 * Empieza bajo la barra de estado (y fuera del recorte de cámara).
 */
@Composable
fun HeaderBar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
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
