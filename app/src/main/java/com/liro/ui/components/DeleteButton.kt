package com.liro.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.ui.theme.LiroTheme

/**
 * Borrar una canción descargada, con la misma confirmación que [DownloadButton]: el primer toque lo arma
 * (¿🗑? y el anillo que se vacía en [DOWNLOAD_CONFIRM_MS]) y solo el segundo borra. En el color de error: es destructivo.
 */
@Composable
fun DeleteButton(armed: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.error
    val track = MaterialTheme.colorScheme.outlineVariant
    val description = stringResource(if (armed) R.string.delete_confirm else R.string.delete_download)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = description
                liveRegion = LiveRegionMode.Polite
            },
    ) {
        AnimatedContent(
            targetState = armed,
            transitionSpec = {
                val enter = if (targetState) fadeIn(tween(250)) + scaleIn(tween(250), initialScale = 0.8f) else fadeIn(tween(200))
                enter togetherWith fadeOut(tween(150))
            },
            label = "deleteLook",
        ) { shownArmed ->
            Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                if (shownArmed) {
                    CountdownRing(color, track)
                    Icon(painterResource(R.drawable.ic_delete_confirm), null, tint = color, modifier = Modifier.size(24.dp))
                } else {
                    Icon(painterResource(R.drawable.ic_delete), null, tint = color)
                }
            }
        }
    }
}

@Preview(name = "Oscuro")
@Composable
private fun DeleteButtonDarkPreview() = DeleteButtonPreview(darkTheme = true)

@Preview(name = "Claro")
@Composable
private fun DeleteButtonLightPreview() = DeleteButtonPreview(darkTheme = false)

@Composable
private fun DeleteButtonPreview(darkTheme: Boolean) {
    LiroTheme(darkTheme = darkTheme) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Row {
                DeleteButton(armed = false, onClick = {})
                DeleteButton(armed = true, onClick = {})
            }
        }
    }
}
