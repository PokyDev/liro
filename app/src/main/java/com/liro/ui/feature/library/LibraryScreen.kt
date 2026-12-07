package com.liro.ui.feature.library

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.model.Song
import com.liro.ui.components.DeleteButton
import com.liro.ui.components.EmptyState
import com.liro.ui.components.SongItem
import com.liro.ui.theme.LiroTheme

/**
 * Lo descargado, con la misma lista que la búsqueda. Todo aquí suena sin conexión.
 * Arriba, fijo, dónde se guarda y cuánto ocupa; también con la Biblioteca vacía, para saber dónde caerán las canciones.
 */
@Composable
fun LibraryScreen(
    state: LibraryUiState,
    onSongClick: (Song) -> Unit,
    onDeleteClick: (Song) -> Unit,
    modifier: Modifier = Modifier,
) {
    val songs = state.songs ?: return // Room responde enseguida: sin parpadeo de vacío al abrir
    Column(modifier.fillMaxSize()) {
        state.storage?.let {
            StorageCard(it, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp))
        }
        // Solo opacidad: la primera descarga o el último borrado cambian la vista sin saltos.
        Crossfade(targetState = songs.isEmpty(), animationSpec = tween(250), label = "libraryEmpty") { empty ->
            if (empty) {
                EmptyState(
                    illustration = R.drawable.ic_empty_library,
                    title = stringResource(R.string.library_empty_title),
                    message = stringResource(R.string.library_empty_message),
                )
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
                    items(songs, key = { it.url }) { song ->
                        // animateItem: la fila borrada se desvanece y las de abajo suben.
                        SongItem(
                            song = song,
                            onClick = { onSongClick(song) },
                            modifier = Modifier.animateItem(),
                            trailing = { DeleteButton(armed = state.armedDeleteUrl == song.url, onClick = { onDeleteClick(song) }) },
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "Oscuro", showSystemUi = true)
@Composable
private fun LibraryScreenPreview() {
    val songs = List(4) { Song("url$it", "Canción $it", "Artista $it", 200L + it, viewCount = 1_250_000L * (it + 1)) }
    LiroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            LibraryScreen(LibraryUiState(songs = songs, armedDeleteUrl = "url1", storage = PREVIEW_STORAGE), {}, {})
        }
    }
}

@Preview(name = "Claro · vacío", showSystemUi = true)
@Composable
private fun LibraryScreenEmptyPreview() {
    LiroTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            LibraryScreen(LibraryUiState(songs = emptyList(), storage = PREVIEW_STORAGE.copy(songsBytes = 0)), {}, {})
        }
    }
}
