package com.liro.ui.feature.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liro.R
import com.liro.model.Song
import com.liro.ui.components.DragBadge
import com.liro.ui.components.DragDropBox
import com.liro.ui.components.DragDropState
import com.liro.ui.components.SelectableRow
import com.liro.ui.components.SongItem
import com.liro.ui.components.SongListPlaceholder
import com.liro.ui.components.highlighted
import com.liro.ui.components.rememberReorderState
import com.liro.ui.components.reorderActions
import com.liro.ui.theme.ImmersiveTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Las tres anclas del detalle: 0 Reproductor, 1 Portada (a todo el ancho, con la lista asomando), 2 Lista del mix. El
 * arrastre la mueve siguiendo al dedo ([drag], [stepPx] por ancla) y al soltar siempre acaba en un ancla ([settle]):
 * un gesto recorre como mucho una, nunca se queda a medias.
 */
@Stable
class MixSheetState(private val scope: CoroutineScope, private val flingVelocityPx: Float) {
    private val anim = Animatable(0f)
    val value: Float get() = anim.value
    /** Pantalla completa: del reproductor a la lista, sin la portada en medio. */
    var singleStep = false
    private val step: Int get() = if (singleStep) LIST else 1
    /** El ancla en la que está o a la que va. */
    val target: Int get() = (anim.targetValue / step).roundToInt() * step
    var stepPx = 1f
    /** Hay un gesto en curso, empezado en el ancla [from]: hasta soltarlo, todo el arrastre es de la hoja. */
    var dragging = false
        private set
    private var from = 0

    fun drag(delta: Float) {
        if (!dragging) {
            dragging = true
            from = target
        }
        val v = (anim.value - delta / stepPx).coerceIn((from - step).coerceAtLeast(0).toFloat(), (from + step).coerceAtMost(LIST).toFloat())
        // Sin despachar, como el arrastre del detalle: cada paso se aplica ya y en orden.
        scope.launch(start = CoroutineStart.UNDISPATCHED) { anim.snapTo(v) }
    }

    /** Rápido o pasado el umbral: al ancla siguiente en esa dirección. Si no, vuelve a la de partida. */
    suspend fun settle(velocity: Float) {
        if (!dragging) return
        dragging = false
        val moved = (anim.value - from) / step
        val threshold = if (singleStep) THRESHOLD_SINGLE else THRESHOLD
        val anchor = when {
            velocity < -flingVelocityPx || (velocity <= flingVelocityPx && moved > threshold) -> from + step
            velocity > flingVelocityPx || moved < -threshold -> from - step
            else -> from
        }.coerceIn(0, LIST)
        anim.animateTo(anchor.toFloat(), SPRING)
    }

    fun animateTo(anchor: Int) {
        dragging = false
        scope.launch { anim.animateTo(anchor.toFloat(), SPRING) }
    }

    /** Back: baja un ancla. */
    fun back() = animateTo((target - step).coerceAtLeast(0))

    suspend fun reset() {
        dragging = false
        anim.snapTo(0f)
    }

    /**
     * La lista se desplaza sola (también en la Portada, donde asoma); con la lista al principio, bajar mueve la hoja.
     * Si el dedo vuelve a subir, la hoja regresa primero a su ancla antes de que la lista se desplace otra vez.
     */
    val nestedScroll = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (!dragging || available.y >= 0f) return Offset.Zero
            val room = (from - anim.value) * stepPx
            if (room <= 0f) return Offset.Zero
            val y = available.y.coerceAtLeast(-room)
            drag(y)
            return Offset(0f, y)
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (available.y <= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
            drag(available.y)
            return Offset(0f, available.y)
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (!dragging) return Velocity.Zero
            settle(available.y)
            return available
        }
    }

    private companion object {
        const val LIST = 2
        /** Fracción del paso entre anclas que basta para pasar a la siguiente. */
        const val THRESHOLD = 0.15f
        /** En pantalla completa el recorrido es corto: con menos, un roce la abriría. */
        const val THRESHOLD_SINGLE = 0.3f
        val SPRING = spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.001f)
    }
}

/** Lo que asoma de la hoja bajo los controles del reproductor. */
val MixPeekHeight = 64.dp
/** En pantalla completa, donde falta alto: el asa y una línea de texto pequeño, que crece con la letra del sistema. */
val MixPeekHeightWide: Dp
    @Composable get() = with(LocalDensity.current) { 16.sp.toDp() } + 12.dp

/**
 * La hoja del mix: su borde (asa y "Mix de …") asoma bajo el reproductor y tocarlo la abre; abierta, la lista de la cola
 * con la canción que suena resaltada. Desde la Biblioteca o Favoritos, las [localCount] primeras son la lista (su nombre en el borde) y
 * se ordenan arrastrando; el mix de la última va detrás, separado. [showList]: la lista se compone solo cuando hace falta.
 */
@Composable
fun MixSheet(
    mix: List<Song>,
    mixIndex: Int,
    seedTitle: String?,
    loading: Boolean,
    showList: Boolean,
    open: Boolean,
    nestedScroll: NestedScrollConnection,
    onOpen: () -> Unit,
    onSongClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    localCount: Int = 0,
    /** null = la raíz de la Biblioteca. */
    sourceName: String? = null,
    /** Las de la lista, en su orden nuevo. */
    onReorder: (List<String>) -> Unit = {},
    /** El borde asoma sobre la imagen a pantalla llena: textos claros en los dos temas. */
    immersive: Boolean = false,
    /** 0: transparente sobre la imagen; 1: con su color y la lista a la vista. */
    cover: () -> Float = { 1f },
    /** Se funde al cambiar de [immersive]. */
    edgeAlpha: () -> Float = { 1f },
    /** Pantalla completa: el borde es más bajo y solo se toca en el asa y el texto; a los lados está la imagen. */
    wide: Boolean = false,
    /** En pantalla completa, 1 con la letra abierta: el borde se centra en la mitad que le queda. */
    lyrics: () -> Float = { 0f },
    /** En pantalla completa la hoja en reposo cubre los controles: sin colocar, la lista no les quita los toques. */
    listPlaced: () -> Boolean = { true },
    /** Con los controles ocultos el borde tampoco se ve: deja pasar los toques al video. */
    edgeEnabled: Boolean = true,
    favorite: (@Composable (Song, hidden: Boolean) -> Unit)? = null,
) {
    val color = MaterialTheme.colorScheme.surfaceContainerLow
    // Sin esquinas redondeadas: recta como el mini-player.
    Column(modifier.drawBehind { drawRect(color, alpha = cover()) }) {
        ImmersiveTheme(immersive) {
            // Mientras suena la lista, el borde dice cuál es; al pasar al mix, de quién es.
            val title = if (mixIndex < localCount) {
                AnnotatedString(sourceName ?: stringResource(R.string.player_library_title))
            } else {
                seedTitle?.let { mixTitle(it) } ?: AnnotatedString(stringResource(R.string.player_mix_next))
            }
            MixSheetEdge(title, onOpen, wide, lyrics, edgeEnabled, Modifier.graphicsLayer { alpha = edgeAlpha() })
        }
        if (showList) {
            // Sin capa aparte mientras se funde: la lista ocupa media pantalla.
            val fade = Modifier.graphicsLayer {
                alpha = cover()
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            FadePlaced({ if (listPlaced()) 1f else 0f }) {
                Box(fade) { MixList(mix, mixIndex, localCount, seedTitle, loading, open, nestedScroll, onSongClick, onReorder, favorite) }
            }
        }
    }
}

@Composable
private fun mixTitle(seed: String): AnnotatedString = highlighted(stringResource(R.string.player_mix_title, "\u0000"), seed)

@Composable
private fun MixSheetEdge(title: AnnotatedString, onOpen: () -> Unit, wide: Boolean, lyrics: () -> Float, enabled: Boolean, modifier: Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .height(if (wide) MixPeekHeightWide else MixPeekHeight)
            .then(if (wide) Modifier.padding(horizontal = 24.dp).reserveStart(lyrics).wrapContentWidth().clip(RoundedCornerShape(24.dp)) else Modifier)
            // Sin el modificador, y no solo desactivado: así el toque llega a lo que hay debajo.
            .then(if (enabled) Modifier.clickable(onClickLabel = stringResource(R.string.player_mix_open), onClick = onOpen) else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(if (wide) 4.dp else 12.dp))
        Box(
            Modifier
                .size(width = if (wide) 24.dp else 32.dp, height = if (wide) 3.dp else 4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)),
        )
        Spacer(Modifier.height(if (wide) 3.dp else 14.dp))
        Text(
            text = title,
            style = if (wide) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
}

@Composable
private fun MixList(
    mix: List<Song>,
    mixIndex: Int,
    localCount: Int,
    seedTitle: String?,
    loading: Boolean,
    open: Boolean,
    nestedScroll: NestedScrollConnection,
    onSongClick: (Int) -> Unit,
    onReorder: (List<String>) -> Unit,
    favorite: (@Composable (Song, hidden: Boolean) -> Unit)?,
) {
    val listState = rememberLazyListState()
    // Al asomar la lista se ve la que suena (con la anterior arriba). En el mix de una lista cuenta también el divisor.
    LaunchedEffect(open) {
        if (open) listState.scrollToItem((if (localCount in 1..mixIndex) mixIndex else mixIndex - 1).coerceAtLeast(0))
    }
    val drag = remember { DragDropState() }
    SideEffect { drag.list = listState }
    val reorder = rememberReorderState()
    val local = reorder.sorted(mix.take(localCount)) { it.url }
    val rest = mix.drop(localCount)
    // La última de la lista ya suena y no hay nada detrás: se busca su mix, o no se pudo.
    val mixFailed = !loading && if (localCount == 0) mix.size <= 1 else rest.isEmpty() && mixIndex == localCount - 1
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 8.dp
    DragDropBox(
        state = drag,
        // Más allá de la última de la lista no hay sitio: se queda en el último puesto, nunca entra en el mix.
        findTarget = { p ->
            reorder.dragTo(p)
            null
        },
        onDrop = { reorder.finish()?.let(onReorder) },
        badge = { DragBadge(count = 1, icon = R.drawable.ic_nav_library) },
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = bottom),
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { drag.listBounds = it.boundsInRoot() }
                .nestedScroll(nestedScroll),
        ) {
            itemsIndexed(local, key = { _, song -> "local:${song.url}" }) { index, song ->
                DisposableEffect(song.url) { onDispose { reorder.forget(song.url) } }
                SelectableRow(
                    selected = false,
                    selecting = false,
                    onToggle = null,
                    onLongPress = { position ->
                        reorder.start(song.url, local.map { it.url })
                        drag.start(position)
                    },
                    dimmed = { drag.active && reorder.key == song.url },
                    actions = reorderActions(local.map { it.url }, index, onReorder),
                    modifier = Modifier
                        .animateItem()
                        .onGloballyPositioned { reorder.place(song.url, it.boundsInRoot()) },
                ) {
                    SongItem(
                        song = song,
                        onClick = { onSongClick(index) },
                        current = mixIndex < localCount && song.url == mix.getOrNull(mixIndex)?.url,
                        favorite = favorite?.let { { it(song, false) } },
                    )
                }
            }
            if (localCount > 0 && (rest.isNotEmpty() || loading || mixFailed)) {
                item(key = "mixDivider") { MixDivider(seedTitle ?: local.last().title) }
            }
            itemsIndexed(rest) { i, song ->
                val index = localCount + i
                // Por posición: si la misma canción aparece dos veces, solo se resalta la que suena.
                SongItem(
                    song = song,
                    onClick = { onSongClick(index) },
                    current = index == mixIndex,
                    favorite = favorite?.let { { it(song, false) } },
                )
            }
            when {
                loading -> item { SongListPlaceholder(4) }
                // Nada más que añadir: sin red y sin más descargas.
                mixFailed -> item {
                    Text(
                        text = stringResource(R.string.player_mix_error),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp),
                    )
                }
            }
        }
    }
}

/** Aquí acaban las canciones de la lista y empieza el mix de la última: lo de abajo no se ordena. */
@Composable
private fun MixDivider(seedTitle: String) {
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = mixTitle(seedTitle),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 16.dp).semantics { heading() },
        )
    }
}
