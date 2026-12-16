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
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.model.Song
import com.liro.ui.theme.LiroTheme

private val IconSize = 20.dp

/**
 * Reproduce la canción de la fila sin abrir el detalle: solo aparece el mini-player. Discreto (icono suelto en
 * `onSurfaceVariant`); en la fila que suena pasa a pausa en `tertiary` y pausa/reanuda.
 * [hidden] lo funde sin soltar su hueco (seleccionando o con el 🗑 abierto), para que la fila no se mueva.
 */
@Composable
fun QuickPlayButton(playing: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, hidden: Boolean = false) {
    val alpha by animateFloatAsState(if (hidden) 0f else 1f, tween(200, easing = EaseInOut), label = "quickPlayAlpha")
    val tint by animateColorAsState(
        if (playing) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
        tween(200),
        label = "quickPlayTint",
    )
    IconButton(
        onClick = onClick,
        enabled = !hidden,
        modifier = modifier
            .graphicsLayer { this.alpha = alpha }
            .then(if (hidden) Modifier.clearAndSetSemantics {} else Modifier),
    ) {
        // Los dos iconos siempre compuestos, del mismo tamaño y uno encima del otro: el cambio es solo de opacidad, sin
        // que nada se mida de nuevo (con Crossfade y tamaños distintos la pausa se deformaba un frame y luego crecía).
        val pause by animateFloatAsState(if (playing) 1f else 0f, tween(200, easing = EaseInOut), label = "quickPlayIcon")
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painterResource(R.drawable.ic_play_mini),
                contentDescription = if (playing) null else stringResource(R.string.player_play_mini),
                // El color se anima aparte: con enabled = false el IconButton no debe atenuarlo antes del fundido.
                tint = tint,
                modifier = Modifier.size(IconSize).graphicsLayer { this.alpha = 1f - pause },
            )
            Icon(
                painterResource(R.drawable.ic_pause),
                contentDescription = if (playing) stringResource(R.string.player_pause) else null,
                tint = tint,
                modifier = Modifier.size(IconSize).graphicsLayer { this.alpha = pause },
            )
        }
    }
}

@Preview(name = "Oscuro")
@Composable
private fun QuickPlayButtonDarkPreview() = QuickPlayButtonPreview(darkTheme = true)

@Preview(name = "Claro")
@Composable
private fun QuickPlayButtonLightPreview() = QuickPlayButtonPreview(darkTheme = false)

@Composable
private fun QuickPlayButtonPreview(darkTheme: Boolean) {
    LiroTheme(darkTheme = darkTheme) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column {
                SongItem(Song("", "Ojitos lindos", "Bad Bunny & Bomba Estéreo", 258), {}, quickPlay = { QuickPlayButton(false, {}) })
                SongItem(Song("", "Tití me preguntó", "Bad Bunny", 243), {}, quickPlay = { QuickPlayButton(true, {}) })
            }
        }
    }
}
