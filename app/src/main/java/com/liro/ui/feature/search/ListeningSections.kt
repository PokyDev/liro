package com.liro.ui.feature.search

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liro.R
import com.liro.model.Chart
import com.liro.model.ChartArtist
import com.liro.model.Song
import com.liro.ui.components.Artwork
import com.liro.ui.components.SongItem
import com.liro.ui.components.viewsLabel
import com.liro.ui.theme.LiroTheme

/**
 * Buscar sin búsqueda: lo último que pusiste, lo más escuchado en el mundo esta semana y los artistas del momento.
 * Tocar una canción la pone con su sección como cola (fija: lo reciente se reordena mientras suena).
 */
@Composable
fun ListeningSections(
    home: SearchHome,
    onSongClick: (Song, List<Song>) -> Unit,
    modifier: Modifier = Modifier,
    songAction: (@Composable (Song) -> Unit)? = null,
) {
    val recent = home.recent.orEmpty()
    val chart = home.chart ?: Chart()
    LazyColumn(
        modifier = modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        if (recent.isNotEmpty()) {
            sectionHeader("recent", R.string.search_recent)
            items(recent, key = { "recent-${it.url}" }) { song ->
                SongItem(
                    song = song,
                    onClick = { onSongClick(song, recent) },
                    trailing = songAction?.let { { it(song) } },
                    modifier = Modifier.animateItem(),
                )
            }
        }
        if (chart.songs.isNotEmpty()) {
            sectionHeader("top", R.string.search_top_songs, R.string.search_this_week)
            itemsIndexed(chart.songs, key = { _, song -> "top-${song.url}" }) { index, song ->
                SongItem(
                    song = song,
                    onClick = { onSongClick(song, chart.songs) },
                    trailing = songAction?.let { { it(song) } },
                    leading = {
                        Rank(index + 1)
                        Spacer(Modifier.width(12.dp))
                    },
                    modifier = Modifier.animateItem(),
                )
            }
        }
        if (chart.artists.isNotEmpty()) {
            sectionHeader("artists", R.string.search_top_artists)
            chart.artists.chunked(2).forEachIndexed { row, artists ->
                item(key = "artists-$row") {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        artists.forEach { ArtistCard(it, Modifier.weight(1f)) }
                        // Con un número impar, la tarjeta conserva su tamaño y el hueco queda vacío.
                        if (artists.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** Título de sección con la voz del EmptyState (negrita, versalitas) y, a la derecha, a qué periodo se refiere. */
private fun LazyListScope.sectionHeader(key: String, @StringRes title: Int, @StringRes period: Int? = null) = item(key = "header-$key") {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 6.dp)
            .animateItem(),
    ) {
        Text(
            text = stringResource(title).uppercase(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.5.sp,
            color = MaterialTheme.colorScheme.onSurface,
            // Con letra grande pasa a dos líneas en vez de cortarse; el periodo queda en la primera.
            modifier = Modifier.weight(1f).alignByBaseline().semantics { heading() },
        )
        if (period != null) {
            Text(
                text = stringResource(period),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp).alignByBaseline(),
            )
        }
    }
}

/** Puesto en el top del mes: el acento de marca en grande, para leer el orden de un vistazo. */
@Composable
private fun Rank(position: Int) {
    Text(
        text = position.toString(),
        style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
        fontWeight = FontWeight.Black,
        color = MaterialTheme.colorScheme.tertiary,
        textAlign = TextAlign.Center,
        modifier = Modifier.width(24.dp),
    )
}

/**
 * Artista del momento: tarjeta cuadrada con su foto en círculo (lo que lo distingue de las portadas cuadradas),
 * nombre y vistas de la semana. Aún no se puede tocar; TalkBack la lee entera de una vez.
 */
@Composable
private fun ArtistCard(artist: ChartArtist, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .semantics(mergeDescendants = true) {}
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // Ocupa lo que dejan los textos: con letra grande, la foto cede antes que el nombre.
        Artwork(
            url = artist.imageUrl,
            modifier = Modifier
                .weight(1f, fill = false)
                .aspectRatio(1f, matchHeightConstraintsFirst = true)
                .clip(CircleShape),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = artist.name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (artist.viewCount >= 0) {
            Text(
                text = viewsLabel(artist.viewCount),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

private val previewHome = SearchHome(
    recent = List(3) { Song("r$it", "Escuchada hace poco $it", "Artista $it", 185) },
    chart = Chart(
        songs = List(5) { Song("t$it", "Lo más sonado $it", "Artista $it", -1, viewCount = 48_000_000L - it * 6_000_000) },
        artists = listOf(
            ChartArtist("Bad Bunny", null, 512_000_000),
            ChartArtist("Taylor Swift", null, 401_000_000),
            ChartArtist("Karol G", null, 322_000_000),
            ChartArtist("BTS", null, 287_000_000),
        ),
    ),
)

@Preview(name = "Oscuro · secciones", showSystemUi = true)
@Composable
private fun ListeningSectionsDarkPreview() {
    LiroTheme {
        Surface(color = MaterialTheme.colorScheme.background) { ListeningSections(previewHome, { _, _ -> }) }
    }
}

@Preview(name = "Claro · secciones", showSystemUi = true)
@Composable
private fun ListeningSectionsLightPreview() {
    LiroTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) { ListeningSections(previewHome, { _, _ -> }) }
    }
}
