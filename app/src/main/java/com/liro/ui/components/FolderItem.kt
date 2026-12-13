package com.liro.ui.components

import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.model.Folder
import com.liro.ui.theme.LiroTheme

/**
 * Fila de carpeta, con la misma medida y márgenes que [SongItem] para que las dos listas se lean como una:
 * en vez de portada, un cuadro con la carpeta en el acento; al final, un chevron que indica que se entra en ella.
 * [chevronVisible] false lo funde (mientras el 🗑 asoma sobre ese extremo, para que no choquen).
 * [highlighted]: es el destino de lo que se arrastra (relleno y borde del acento, con fundido).
 */
@Composable
fun FolderItem(
    folder: Folder,
    /** Lo que tiene dentro ("12 canciones · 2 carpetas", "Vacía"). */
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Encima del cuadro (p. ej. la marca de seleccionada): no ocupa ancho, así la fila no se mueve. */
    iconOverlay: (@Composable BoxScope.() -> Unit)? = null,
    edgePadding: Dp = 20.dp,
    chevronVisible: Boolean = true,
    highlighted: Boolean = false,
) {
    val highlight = animateFloatAsState(if (highlighted) 1f else 0f, tween(150, easing = EaseInOut), label = "folderHighlight")
    val accent = MaterialTheme.colorScheme.tertiary
    // Leído solo al dibujar: el fundido no recompone la fila.
    val chevronAlpha = animateFloatAsState(if (chevronVisible) 1f else 0f, tween(200, easing = EaseInOut), label = "chevronAlpha")
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = edgePadding - 8.dp)
            .drawBehind {
                val a = highlight.value
                if (a > 0f) {
                    val radius = CornerRadius(16.dp.toPx())
                    drawRoundRect(accent.copy(alpha = 0.12f * a), cornerRadius = radius)
                    drawRoundRect(accent.copy(alpha = a), cornerRadius = radius, style = Stroke(2.dp.toPx()))
                }
            }
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(56.dp).clip(ThumbnailShape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_folder), null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(28.dp))
            iconOverlay?.invoke(this)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = folder.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            painter = painterResource(R.drawable.ic_expand_more),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.rotate(-90f).graphicsLayer { alpha = chevronAlpha.value },
        )
    }
}

@Preview
@Composable
private fun FolderItemPreview() {
    LiroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            FolderItem(Folder(1, "Para el bus"), "12 canciones", {}, highlighted = true)
        }
    }
}
