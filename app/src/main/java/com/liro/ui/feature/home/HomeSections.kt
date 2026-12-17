package com.liro.ui.feature.home

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.liro.R
import com.liro.model.CommunityPlaylist
import com.liro.model.Song
import com.liro.ui.components.Artwork
import com.liro.ui.components.SelectableSongRow
import com.liro.ui.components.SongItemPlaceholder
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/** Filas por página de los carruseles de canciones. */
private const val ROWS_PER_PAGE = 4

/** Lo que cada fila necesita para marcarse y reproducirse; igual en todas las secciones. */
class SongRowActions(
    val selected: Map<String, Song>,
    val onToggleSelected: (Song) -> Unit,
    /** El corazón de favoritas; recibe si se oculta (seleccionando). */
    val favorite: (@Composable (Song, hidden: Boolean) -> Unit)? = null,
    /** La lista de la sección y la posición tocada: suena desde ahí, en orden. */
    val onPlay: (List<Song>, Int) -> Unit,
)

/**
 * Título de sección con la voz de Buscar (negrita, versalitas), su subtítulo debajo y, a la derecha, la acción de la
 * sección. [icon] va delante del título.
 */
@Composable
fun SectionHeader(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 32.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(
                        painterResource(icon),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.5.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (action != null) {
            Spacer(Modifier.width(12.dp))
            action()
        }
    }
}

/** ▶ circular Mint con contenido Charcoal (en los dos temas, como el play del reproductor). */
@Composable
fun PlayButton(sectionTitle: String, onClick: () -> Unit) {
    val description = stringResource(R.string.home_play_section, sectionTitle)
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.size(48.dp).semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.size(24.dp))
        }
    }
}

/** Cómo se ve un carrusel de canciones: el de "Para ti" va a sangre con puntos; el de tus mixes, en tarjeta con píldoras. */
enum class CarouselStyle { Dots, Card }

/**
 * Carrusel de canciones: hasta 5 páginas de [ROWS_PER_PAGE] filas que se deslizan con el dedo, con el indicador y las
 * flechas debajo. Todas las páginas miden lo mismo (la última rellena con huecos): cambiar de página no mueve la lista.
 * [plays]: escuchas por URL, para las que ya escuchaste.
 */
@Composable
fun SongCarousel(
    songs: List<Song>,
    style: CarouselStyle,
    actions: SongRowActions,
    modifier: Modifier = Modifier,
    plays: Map<String, Int> = emptyMap(),
) {
    val pages = songs.chunked(ROWS_PER_PAGE)
    val pagerState = rememberPagerState { pages.size }
    val card = style == CarouselStyle.Card
    Column(
        modifier
            .then(
                if (card) {
                    Modifier
                        .padding(horizontal = 12.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(vertical = 8.dp)
                } else {
                    Modifier
                },
            ),
    ) {
        HorizontalPager(state = pagerState, key = { it }, verticalAlignment = Alignment.Top) { page ->
            Column {
                pages[page].forEachIndexed { row, song ->
                    SelectableSongRow(
                        song = song,
                        selected = song.url in actions.selected,
                        selecting = actions.selected.isNotEmpty(),
                        onToggle = { actions.onToggleSelected(song) },
                        onClick = { actions.onPlay(songs, page * ROWS_PER_PAGE + row) },
                        plays = plays[song.url],
                        favorite = actions.favorite?.let { f -> { hidden -> f(song, hidden) } },
                    )
                }
                // Invisibles: conservan el alto de una página llena, también con letra grande.
                repeat(ROWS_PER_PAGE - pages[page].size) { SongItemPlaceholder(alpha = { 0f }) }
            }
        }
        if (pages.size > 1) PagerControls(pagerState, pill = card)
    }
}

/** ‹ indicador ›. Las flechas pasan de página y se apagan en los extremos. */
@Composable
private fun PagerControls(state: PagerState, pill: Boolean) {
    val scope = rememberCoroutineScope()
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = { scope.launch { state.animateScrollToPage(state.currentPage - 1) } },
            enabled = state.canScrollBackward,
        ) {
            Icon(
                painterResource(R.drawable.ic_expand_more),
                contentDescription = stringResource(R.string.home_page_previous),
                modifier = Modifier.rotate(90f),
            )
        }
        PageIndicator(state, pill, Modifier.padding(horizontal = 8.dp))
        IconButton(
            onClick = { scope.launch { state.animateScrollToPage(state.currentPage + 1) } },
            enabled = state.canScrollForward,
        ) {
            Icon(
                painterResource(R.drawable.ic_expand_more),
                contentDescription = stringResource(R.string.home_page_next),
                modifier = Modifier.rotate(-90f),
            )
        }
    }
}

/**
 * Una marca por página; la de la página que se ve se enciende en el acento (y, con [pill], se alarga). Sigue al dedo:
 * todo se lee al dibujar, así deslizar no recompone.
 */
@Composable
private fun PageIndicator(state: PagerState, pill: Boolean, modifier: Modifier = Modifier) {
    val active = MaterialTheme.colorScheme.tertiary
    val inactive = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    val count = state.pageCount
    val dot = 8.dp
    val gap = 8.dp
    val longest = if (pill) 24.dp else dot
    val description = stringResource(R.string.home_page, state.currentPage + 1, count)
    Canvas(
        modifier
            .size(width = dot * (count - 1) + longest + gap * (count - 1), height = dot)
            .semantics { contentDescription = description },
    ) {
        val position = state.currentPage + state.currentPageOffsetFraction
        var x = 0f
        repeat(count) { i ->
            // 1 en la página que se ve, 0 a una página o más de distancia.
            val t = 1f - (i - position).absoluteValue.coerceAtMost(1f)
            val color = lerp(inactive, active, t)
            if (pill) {
                val w = lerp(dot.toPx(), longest.toPx(), t)
                drawRoundRect(color, Offset(x, 0f), Size(w, size.height), CornerRadius(size.height / 2))
                x += w + gap.toPx()
            } else {
                val r = lerp(size.height / 2 * 0.75f, size.height / 2, t)
                drawCircle(color, r, Offset(x + size.height / 2, size.height / 2))
                x += dot.toPx() + gap.toPx()
            }
        }
    }
}

/**
 * Playlists de la comunidad: tarjetas grandes que se asoman por los lados (la vecina se ve más pequeña y tenue), sin
 * puntos ni flechas: se distingue de los carruseles de canciones de un vistazo.
 */
@Composable
fun CommunityCarousel(playlists: List<CommunityPlaylist>, actions: SongRowActions, modifier: Modifier = Modifier) {
    val pagerState = rememberPagerState { playlists.size }
    HorizontalPager(
        state = pagerState,
        // Alineada con el título; la siguiente asoma por la derecha.
        contentPadding = PaddingValues(start = 20.dp, end = 48.dp),
        pageSpacing = 12.dp,
        key = { playlists[it].url },
        verticalAlignment = Alignment.Top,
        modifier = modifier,
    ) { page ->
        val description = stringResource(R.string.home_playlist_page, page + 1, playlists.size)
        PlaylistCard(
            playlist = playlists[page],
            actions = actions,
            modifier = Modifier
                .semantics { contentDescription = description }
                .graphicsLayer {
                    val distance = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                        .absoluteValue.coerceAtMost(1f)
                    val scale = lerp(1f, 0.92f, distance)
                    scaleX = scale
                    scaleY = scale
                    alpha = lerp(1f, 0.55f, distance)
                },
        )
    }
}

/**
 * Tarjeta de playlist: el mosaico de sus portadas ocupa la cabecera a sangre y se funde hacia abajo con la tarjeta
 * (como la portada en el reproductor), con título, autor, canciones y ▶ encima. Debajo, sus 3 primeras canciones.
 */
@Composable
private fun PlaylistCard(playlist: CommunityPlaylist, actions: SongRowActions, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val songCount = playlist.songCount.takeIf { it > 0 }?.toInt()
    val countLabel = songCount?.let { pluralStringResource(R.plurals.folder_songs, it, it) }
    val meta = listOfNotNull(playlist.author.ifBlank { null }, countLabel)
        .let { if (it.size == 2) stringResource(R.string.home_playlist_meta, it[0], it[1]) else it.firstOrNull().orEmpty() }
    val playDescription = stringResource(R.string.home_play_playlist, playlist.title)
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(colors.surfaceContainerHigh),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.2f)) {
            CoverMosaic(playlist.covers, Modifier.fillMaxSize())
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.35f to Color.Transparent,
                        0.72f to colors.surfaceContainerHigh.copy(alpha = 0.85f),
                        1f to colors.surfaceContainerHigh,
                    ),
                ),
            )
            Row(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 20.dp, end = 16.dp, bottom = 12.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = playlist.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurface,
                        // Siempre dos líneas de alto: las tarjetas miden lo mismo y el carrusel no salta.
                        minLines = 2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (meta.isNotEmpty()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Surface(
                    onClick = { actions.onPlay(playlist.songs, 0) },
                    shape = CircleShape,
                    color = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                    shadowElevation = 3.dp,
                    modifier = Modifier.size(56.dp).semantics { contentDescription = playDescription },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.size(28.dp))
                    }
                }
            }
        }
        Column(Modifier.padding(bottom = 8.dp)) {
            playlist.songs.take(3).forEachIndexed { index, song ->
                SelectableSongRow(
                    song = song,
                    selected = song.url in actions.selected,
                    selecting = actions.selected.isNotEmpty(),
                    onToggle = { actions.onToggleSelected(song) },
                    onClick = { actions.onPlay(playlist.songs, index) },
                    favorite = actions.favorite?.let { f -> { hidden -> f(song, hidden) } },
                )
            }
        }
    }
}

/** Las portadas en una cuadrícula de 2×2 (con menos de 4, se repiten). */
@Composable
private fun CoverMosaic(covers: List<String>, modifier: Modifier = Modifier) {
    Column(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        if (covers.isEmpty()) return@Column
        repeat(2) { row ->
            Row(Modifier.weight(1f)) {
                repeat(2) { column ->
                    Artwork(covers[(row * 2 + column) % covers.size], Modifier.weight(1f).fillMaxSize())
                }
            }
        }
    }
}

/** Mientras llega una sección de canciones: sus filas con la forma de las de verdad, latiendo. */
@Composable
fun SongCarouselPlaceholder(alpha: () -> Float) {
    Column { repeat(ROWS_PER_PAGE) { SongItemPlaceholder(alpha) } }
}

/** Mientras llegan las playlists: la forma de una tarjeta. */
@Composable
fun PlaylistCardPlaceholder(alpha: () -> Float) {
    Box(
        Modifier
            .padding(start = 20.dp, end = 48.dp)
            .fillMaxWidth()
            .aspectRatio(0.8f)
            .graphicsLayer { this.alpha = alpha() }
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}

/** Una sección que no pudo cargar: lo dice y ofrece volver a intentarlo, sin tapar las demás. */
@Composable
fun SectionError(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.home_section_error),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
    }
}
