package com.liro.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.size.Size
import com.liro.R
import com.liro.model.Song
import com.liro.ui.theme.LiroTheme

internal val ThumbnailShape = RoundedCornerShape(8.dp)

/** Fila de canción: portada, título, artista y "vistas · duración". Toda la fila es el área táctil; [trailing] (p. ej. descargar) tiene la suya. */
@Composable
fun SongItem(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    /** Antes de la portada (p. ej. el puesto en el top). Trae su propio espacio con la portada, para poder animarlo. */
    leading: (@Composable () -> Unit)? = null,
    /** Encima de la portada (p. ej. la marca de seleccionada): no ocupa ancho, así la fila no se mueve. */
    artworkOverlay: (@Composable BoxScope.() -> Unit)? = null,
    /** Margen con los bordes (la Biblioteca usa el de su tarjeta de almacenamiento). */
    edgePadding: Dp = 20.dp,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            // Con botón al final, su icono queda alineado con los del header (a 20 dp del borde).
            .padding(start = edgePadding, end = if (trailing != null) 8.dp else edgePadding, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Box(Modifier.size(56.dp).clip(ThumbnailShape), contentAlignment = Alignment.Center) {
            Artwork(song.shownThumbnail, Modifier.fillMaxSize())
            artworkOverlay?.invoke(this)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                song.viewCount.takeIf { it >= 0 }?.let { viewsLabel(it) },
                formatDuration(song.durationSeconds * 1000).ifEmpty { null },
            ).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

/** Forma de [SongItem] mientras llegan los resultados. [alpha] lo anima la lista para que todas pulsen a la vez. */
@Composable
fun SongItemPlaceholder(alpha: () -> Float, modifier: Modifier = Modifier) {
    val block = MaterialTheme.colorScheme.surfaceContainerHigh
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .graphicsLayer { this.alpha = alpha() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp).clip(ThumbnailShape).background(block))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Box(Modifier.fillMaxWidth(0.7f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(block))
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth(0.45f).height(12.dp).clip(RoundedCornerShape(4.dp)).background(block))
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth(0.3f).height(10.dp).clip(RoundedCornerShape(4.dp)).background(block))
        }
    }
}

/**
 * Portada de una canción con fondo tonal mientras carga (o si no hay imagen).
 * Con [placeholderUrl] (la miniatura ya cargada en una lista), esta se muestra al instante y luego se carga [url]
 * a su tamaño original: no depende del tamaño que tuviera el hueco al componerse (p. ej. con el teclado abierto).
 */
@Composable
fun Artwork(url: String?, modifier: Modifier = Modifier, placeholderUrl: String? = null) {
    val context = LocalPlatformContext.current
    AsyncImage(
        model = if (placeholderUrl == null) url else remember(url, placeholderUrl) {
            ImageRequest.Builder(context)
                .data(url)
                .size(Size.ORIGINAL)
                .placeholderMemoryCacheKey(placeholderUrl)
                .build()
        },
        contentDescription = null, // decorativa: el título de la canción ya está al lado
        contentScale = ContentScale.Crop,
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}

@Composable
fun viewsLabel(count: Long): String =
    pluralStringResource(R.plurals.views, count.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), formatCount(count))

@Preview(name = "Oscuro")
@Composable
private fun SongItemPreview() {
    LiroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column {
                SongItem(Song("", "Ojitos lindos", "Bad Bunny & Bomba Estéreo", 258, viewCount = 412_000_000), {})
                SongItemPlaceholder({ 1f })
            }
        }
    }
}
