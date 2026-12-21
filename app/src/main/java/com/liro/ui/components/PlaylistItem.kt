package com.liro.ui.components

import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.model.Playlist
import com.liro.ui.theme.LiroTheme

/**
 * Fila de lista de reproducción, con la medida de [SongItem] y [FolderItem]. Lo que la distingue de una carpeta es la
 * forma, no solo el color (en oscuro el acento de las dos es Mint): en vez del cuadro con un icono, el mosaico de sus
 * primeras portadas con una insignia Mint (♫ Charcoal). Vacía, el cuadro entero es Mint con el icono de lista.
 * [highlighted]: es donde caería lo que se arrastra; el mosaico crece un poco y lo rodea un anillo del acento, y la fila
 * no se rellena (así no se confunde con una carpeta resaltada).
 */
@Composable
fun PlaylistItem(
    playlist: Playlist,
    /** "12 canciones · 48 min", "Vacía". */
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Encima del mosaico (la marca de seleccionada): no ocupa ancho, así la fila no se mueve. */
    iconOverlay: (@Composable BoxScope.() -> Unit)? = null,
    edgePadding: Dp = 20.dp,
    highlighted: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val highlight by animateFloatAsState(if (highlighted) 1f else 0f, tween(150, easing = EaseInOut), label = "playlistHighlight")
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = edgePadding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.graphicsLayer {
                val scale = 1f + 0.06f * highlight
                scaleX = scale
                scaleY = scale
            },
        ) {
            Box(
                Modifier
                    .size(56.dp)
                    .border(2.dp, colors.tertiary.copy(alpha = highlight), ThumbnailShape)
                    .clip(ThumbnailShape),
                contentAlignment = Alignment.Center,
            ) {
                if (playlist.covers.isEmpty()) {
                    Box(Modifier.fillMaxSize().background(colors.primaryContainer), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_playlist), null, tint = colors.onPrimaryContainer, modifier = Modifier.size(28.dp))
                    }
                } else {
                    CoverMosaic(playlist.covers, Modifier.fillMaxSize())
                }
                iconOverlay?.invoke(this)
            }
            if (playlist.covers.isNotEmpty()) {
                Surface(
                    shape = CircleShape,
                    color = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                    shadowElevation = 2.dp,
                    modifier = Modifier.align(Alignment.BottomEnd).offset(x = 6.dp, y = 6.dp).size(22.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_playlist), null, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            painter = painterResource(R.drawable.ic_expand_more),
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.rotate(-90f),
        )
    }
}

@Preview
@Composable
private fun PlaylistItemPreview() {
    LiroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column {
                PlaylistItem(Playlist(1, "Gym", 12, covers = listOf("a")), "12 canciones · 48 min", {}, highlighted = true)
                PlaylistItem(Playlist(2, "Para el bus"), "Vacía", {})
            }
        }
    }
}
