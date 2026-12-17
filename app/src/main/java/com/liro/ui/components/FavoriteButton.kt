package com.liro.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.model.Song
import com.liro.ui.theme.LiroTheme

val FavoriteIconSize = 20.dp

/**
 * Corazón de la fila: contorno en `onSurfaceVariant` sin marcar, relleno en `tertiary` (Mint / Mint oscurecido) marcado.
 * Desmarcar lo confirma quien lo usa (hoja "¿Eliminar de favoritos?").
 * [hidden] lo funde sin soltar su hueco (seleccionando o con el 🗑 abierto), para que la fila no se mueva.
 */
@Composable
fun FavoriteButton(
    favorite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hidden: Boolean = false,
    iconSize: Dp = FavoriteIconSize,
) {
    val alpha by animateFloatAsState(if (hidden) 0f else 1f, tween(200, easing = EaseInOut), label = "favoriteAlpha")
    val colors = MaterialTheme.colorScheme
    val tint by animateColorAsState(if (favorite) colors.tertiary else colors.onSurfaceVariant, tween(200), label = "favoriteTint")
    IconButton(
        onClick = onClick,
        enabled = !hidden,
        modifier = modifier
            .graphicsLayer { this.alpha = alpha }
            .then(if (hidden) Modifier.clearAndSetSemantics {} else Modifier),
    ) {
        // Los dos corazones siempre compuestos y con el mismo trazo, uno encima del otro: el relleno entra y sale solo
        // con opacidad, sin que nada se mida de nuevo.
        val filled by animateFloatAsState(if (favorite) 1f else 0f, tween(200, easing = EaseInOut), label = "favoriteFill")
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painterResource(R.drawable.ic_favorite_border),
                contentDescription = if (favorite) null else stringResource(R.string.favorite_add),
                // El color se anima aparte: con enabled = false el IconButton no debe atenuarlo antes del fundido.
                tint = tint,
                modifier = Modifier.size(iconSize).graphicsLayer { this.alpha = 1f - filled },
            )
            Icon(
                painterResource(R.drawable.ic_favorite),
                contentDescription = if (favorite) stringResource(R.string.favorite_remove) else null,
                tint = tint,
                modifier = Modifier.size(iconSize).graphicsLayer { this.alpha = filled },
            )
        }
    }
}

@Preview(name = "Oscuro")
@Composable
private fun FavoriteButtonDarkPreview() = FavoriteButtonPreview(darkTheme = true)

@Preview(name = "Claro")
@Composable
private fun FavoriteButtonLightPreview() = FavoriteButtonPreview(darkTheme = false)

@Composable
private fun FavoriteButtonPreview(darkTheme: Boolean) {
    LiroTheme(darkTheme = darkTheme) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column {
                SongItem(Song("", "Ojitos lindos", "Bad Bunny & Bomba Estéreo", 258), {}, favorite = { FavoriteButton(false, {}) })
                SongItem(Song("", "Tití me preguntó", "Bad Bunny", 243), {}, favorite = { FavoriteButton(true, {}) })
            }
        }
    }
}
