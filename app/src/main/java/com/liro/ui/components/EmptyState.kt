package com.liro.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liro.R
import com.liro.ui.theme.LiroTheme

/** Pantalla vacía genérica: ilustración, título grande atenuado y un mensaje que explica el porqué. */
@Composable
fun EmptyState(
    @DrawableRes illustration: Int,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) = EmptyState(
    art = {
        Icon(
            painter = painterResource(illustration),
            contentDescription = null, // decorativa: el título ya lo dice
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(120.dp),
        )
    },
    title = title,
    message = message,
    modifier = modifier,
    action = action,
)

/** Igual, con la ilustración dibujada por quien llama (p. ej. animada); ocupa 120 dp en `primary`. */
@Composable
fun EmptyState(
    art: @Composable () -> Unit,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    // Centrado cuando cabe; con poco alto (apaisado, fuente grande) se desplaza en vez de cortarse.
    BoxWithConstraints(modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            art()
            Spacer(Modifier.height(32.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Black,
                letterSpacing = 2.sp,
                textAlign = TextAlign.Center,
                // Atenuado pero ≥ 3:1 (texto grande): 40 % sobre Charcoal ≈ 3.4:1; sobre fondo claro hace falta 50 % (≈ 3.2:1).
                color = MaterialTheme.colorScheme.onBackground.copy(
                    alpha = if (MaterialTheme.colorScheme.background.luminance() > 0.5f) 0.5f else 0.4f,
                ),
            )
            Spacer(Modifier.height(12.dp))
            // Si el mensaje cambia (p. ej. al abrir la búsqueda), el texto nuevo entra con un fundido.
            Crossfade(targetState = message, label = "emptyMessage") { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.widthIn(max = 320.dp),
                )
            }
            if (action != null) {
                Spacer(Modifier.height(24.dp))
                action()
            }
        }
    }
}

@Preview(name = "Oscuro", showSystemUi = true)
@Composable
private fun EmptyStateDarkPreview() = EmptyStatePreview(darkTheme = true)

@Preview(name = "Claro", showSystemUi = true)
@Composable
private fun EmptyStateLightPreview() = EmptyStatePreview(darkTheme = false)

@Composable
private fun EmptyStatePreview(darkTheme: Boolean) {
    LiroTheme(darkTheme = darkTheme) {
        Surface(color = MaterialTheme.colorScheme.background) {
            EmptyState(
                illustration = R.drawable.ic_empty_home,
                title = stringResource(R.string.home_empty_title),
                message = stringResource(R.string.home_empty_message),
            )
        }
    }
}
