package com.liro.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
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

/** Modo inmersivo del detalle. */
@Composable
fun ImmersiveButton(immersive: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) =
    HeaderToggle(immersive, onToggle, R.string.player_immersive, R.drawable.ic_immersive_off, R.drawable.ic_immersive_on, modifier)

/** Pantalla completa (horizontal) del detalle: esquinas hacia fuera para entrar, hacia dentro para salir. */
@Composable
fun FullscreenButton(fullscreen: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) =
    HeaderToggle(fullscreen, onToggle, R.string.player_fullscreen, R.drawable.ic_fullscreen, R.drawable.ic_fullscreen_exit, modifier)

/**
 * Un modo del detalle. Activado, un círculo en color inverso (no Mint: ese es el de [ClipToggle], a su lado).
 * Los dos iconos están siempre compuestos: el círculo y los iconos se funden con una sola animación.
 */
@Composable
private fun HeaderToggle(
    checked: Boolean,
    onToggle: () -> Unit,
    @StringRes labelRes: Int,
    @DrawableRes iconOff: Int,
    @DrawableRes iconOn: Int,
    modifier: Modifier,
) {
    val label = stringResource(labelRes)
    val colors = MaterialTheme.colorScheme
    val on by animateFloatAsState(if (checked) 1f else 0f, tween(200, easing = EaseInOut), label = "headerToggle")
    IconToggleButton(
        checked = checked,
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
                painterResource(iconOff),
                contentDescription = null,
                tint = colors.onSurface,
                modifier = Modifier.size(22.dp).graphicsLayer { alpha = 1f - on },
            )
            Icon(
                painterResource(iconOn),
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
            FullscreenButton(fullscreen = true, onToggle = {})
            FullscreenButton(fullscreen = false, onToggle = {})
        }
    }
}
