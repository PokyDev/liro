package com.liro.ui.components

import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.ui.theme.LiroTheme

/**
 * Modo inmersivo del detalle. Activado, un círculo en color inverso (no Mint: ese es el de [ClipToggle], a su lado).
 * Los dos iconos están siempre compuestos: el círculo y los iconos se funden con una sola animación.
 */
@Composable
fun ImmersiveButton(immersive: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.player_immersive)
    val colors = MaterialTheme.colorScheme
    val on by animateFloatAsState(if (immersive) 1f else 0f, tween(200, easing = EaseInOut), label = "immersive")
    IconToggleButton(
        checked = immersive,
        onCheckedChange = { onToggle() },
        modifier = modifier,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .semantics { contentDescription = label }
                .drawBehind { drawCircle(colors.inverseSurface, alpha = on) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ic_immersive_off),
                contentDescription = null,
                tint = colors.onSurface,
                modifier = Modifier.size(22.dp).graphicsLayer { alpha = 1f - on },
            )
            Icon(
                painterResource(R.drawable.ic_immersive_on),
                contentDescription = null,
                tint = colors.inverseOnSurface,
                modifier = Modifier.size(22.dp).graphicsLayer { alpha = on },
            )
        }
    }
}

@Preview(name = "Oscuro")
@Composable
private fun ImmersiveButtonDarkPreview() = ImmersiveButtonPreview(darkTheme = true)

@Preview(name = "Claro")
@Composable
private fun ImmersiveButtonLightPreview() = ImmersiveButtonPreview(darkTheme = false)

@Composable
private fun ImmersiveButtonPreview(darkTheme: Boolean) = LiroTheme(darkTheme = darkTheme) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Row {
            ImmersiveButton(immersive = true, onToggle = {})
            ImmersiveButton(immersive = false, onToggle = {})
        }
    }
}
