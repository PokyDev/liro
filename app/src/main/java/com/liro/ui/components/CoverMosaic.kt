package com.liro.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.liro.R

/**
 * Las portadas distintas, con una forma según cuántas son: 1 llena el cuadro, 2 van mitad y mitad, 3 en franjas
 * cortadas en diagonal y 4 en cuadrícula 2×2. Al cambiar (se añade o quita una canción) se funde. Sin portadas, el fondo.
 */
@Composable
fun CoverMosaic(covers: List<String>, modifier: Modifier = Modifier) {
    val shown = covers.distinct().take(4)
    Crossfade(
        targetState = shown,
        animationSpec = tween(300, easing = EaseInOut),
        label = "coverMosaic",
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) { tiles ->
        when (tiles.size) {
            0 -> Box(Modifier.fillMaxSize())
            1 -> Artwork(tiles[0], Modifier.fillMaxSize())
            2 -> Row(Modifier.fillMaxSize()) {
                tiles.forEach { Artwork(it, Modifier.weight(1f).fillMaxSize()) }
            }
            3 -> Box(Modifier.fillMaxSize()) {
                tiles.forEachIndexed { index, cover -> Artwork(cover, Modifier.fillMaxSize().clip(diagonalBand(index))) }
            }
            else -> Column(Modifier.fillMaxSize()) {
                repeat(2) { row ->
                    Row(Modifier.weight(1f)) {
                        repeat(2) { column -> Artwork(tiles[row * 2 + column], Modifier.weight(1f).fillMaxSize()) }
                    }
                }
            }
        }
    }
}

/**
 * Franja [index] (0–2) de tres, cortadas por dos diagonales paralelas (la de arriba un poco más a la derecha).
 * Cada borde de corte se retira medio hueco, así entre franjas queda la línea del fondo.
 */
private fun diagonalBand(index: Int) = GenericShape { size, _ ->
    val slant = size.width * 0.14f
    val gap = size.width * 0.012f
    // x de cada corte arriba y abajo; los bordes exteriores no se inclinan.
    fun top(cut: Int) = if (cut == 0 || cut == 3) size.width * cut / 3 else size.width * cut / 3 + slant
    fun bottom(cut: Int) = if (cut == 0 || cut == 3) size.width * cut / 3 else size.width * cut / 3 - slant
    val left = if (index == 0) 0f else gap
    val right = if (index == 2) 0f else gap
    moveTo(top(index) + left, 0f)
    lineTo(top(index + 1) - right, 0f)
    lineTo(bottom(index + 1) - right, size.height)
    lineTo(bottom(index) + left, size.height)
    close()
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
