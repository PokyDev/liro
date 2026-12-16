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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liro.R
import com.liro.model.Artist
import com.liro.model.ListeningFavorites
import com.liro.model.Song
import com.liro.ui.components.SelectableSongRow
import com.liro.ui.components.Artwork
import com.liro.ui.components.LocalMiniPlayerInset
import com.liro.ui.components.playsLabel
import com.liro.ui.theme.LiroTheme

/**
 * Buscar sin búsqueda, solo con el historial del usuario: lo último que puso, lo que más escucha y sus artistas.
 * Tocar una canción la pone con su sección como cola (fija: lo reciente se reordena mientras suena).
 */
@Composable
fun ListeningSections(
    home: SearchHome,
    onSongClick: (Song, List<Song>) -> Unit,
    modifier: Modifier = Modifier,
    /** Marcadas para descargar (por URL): la misma canción en las dos secciones es una sola marca. */
    selected: Map<String, Song> = emptyMap(),
    onToggleSelected: (Song) -> Unit = {},
    quickPlay: (@Composable (Song, List<Song>?, hidden: Boolean) -> Unit)? = null,
) {
    val recent = home.recent.orEmpty()
    val favorites = home.favorites ?: ListeningFavorites()
    val top = favorites.songs.map { it.first }
    LazyColumn(
        modifier = modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(bottom = 24.dp + LocalMiniPlayerInset.current),
    ) {
        if (recent.isNotEmpty()) {
            sectionHeader("recent", R.string.search_recent)
            items(recent, key = { "recent-${it.url}" }) { song ->
                SelectableSongRow(
                    song = song,
                    selected = song.url in selected,
                    selecting = selected.isNotEmpty(),
                    onToggle = { onToggleSelected(song) },
                    onClick = { onSongClick(song, recent) },
                    quickPlay = quickPlay?.let { { hidden -> it(song, recent, hidden) } },
                    modifier = Modifier.animateItem(),
                )
            }
        }
        if (top.isNotEmpty()) {
            sectionHeader("top", R.string.search_top_songs, R.string.search_for_you)
            itemsIndexed(favorites.songs, key = { _, (song, _) -> "top-${song.url}" }) { index, (song, plays) ->
                SelectableSongRow(
                    song = song,
                    selected = song.url in selected,
                    selecting = selected.isNotEmpty(),
                    onToggle = { onToggleSelected(song) },
                    onClick = { onSongClick(song, top) },
                    plays = plays,
                    // El puesto va justo antes del botón; sin botón, al final de la fila.
                    quickPlay = quickPlay?.let { { hidden -> Rank(index + 1); it(song, top, hidden) } },
                    trailing = if (quickPlay == null) ({ Rank(index + 1) }) else null,
                    modifier = Modifier.animateItem(),
                )
            }
        }
        if (favorites.artists.isNotEmpty()) {
            sectionHeader("artists", R.string.search_top_artists)
            favorites.artists.chunked(2).forEachIndexed { row, artists ->
                item(key = "artists-$row") {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 4.dp).animateItem(),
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

/** Título de sección con la voz del EmptyState (negrita, versalitas) y, a la derecha, de quién o de cuándo es. */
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

/**
 * Puesto en tu top: del ancho del botón de reproducir que tiene al lado, en el acento de marca. No se oculta al
 * seleccionar (solo el botón): el orden sigue leyéndose.
 */
@Composable
private fun Rank(position: Int) {
    val description = stringResource(R.string.search_rank, position)
    Text(
        text = position.toString(),
        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
        fontWeight = FontWeight.Black,
        color = MaterialTheme.colorScheme.tertiary,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = Modifier.widthIn(min = 48.dp).semantics { contentDescription = description },
    )
}

/**
 * Artista favorito: tarjeta cuadrada con la portada de su canción más escuchada en círculo (lo que la distingue de
 * las portadas cuadradas), nombre y tus reproducciones. Aún no se puede tocar; TalkBack la lee entera de una vez.
 */
@Composable
private fun ArtistCard(artist: Artist, modifier: Modifier = Modifier) {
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
        Text(
            text = playsLabel(artist.plays),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

private val previewHome = SearchHome(
    recent = List(3) { Song("r$it", "Escuchada hace poco $it", "Artista $it", 185) },
    favorites = ListeningFavorites(
        songs = List(5) { Song("t$it", "La que más suena $it", "Artista $it", 214) to 42 - it * 7 },
        artists = listOf(
            Artist("Soda Stereo", null, 96),
            Artist("Karol G", null, 58),
            Artist("Shakira", null, 31),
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
