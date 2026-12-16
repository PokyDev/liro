package com.liro.ui.feature.library

import android.text.format.Formatter
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.model.StorageInfo
import com.liro.ui.theme.LiroTheme

/**
 * Transparencia de la Biblioteca: en qué carpeta viven las canciones y cuánto ocupan del dispositivo.
 * Dentro de una carpeta de Liro la ruta es la misma (las carpetas no existen en disco): debajo va [location] y la cifra
 * es lo que ocupa esa carpeta.
 * La barra suma el total: canciones (Mint, relleno como el slider), el resto ocupado (Slate) y lo libre (pista vacía).
 * Minimizado queda en una fila: lo que ocupan las canciones, lo libre y el botón para expandir.
 * Lo que aparece o desaparece se funde; lo que cambia de alto se despliega, y la lista de debajo se desplaza con él.
 */
@Composable
fun StorageCard(
    storage: StorageInfo,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    /** Dentro de una carpeta: dónde está en Liro (Biblioteca › Gym › Rock). En disco sigue en [StorageInfo.path]. */
    location: List<String>? = null,
) {
    val variant = MaterialTheme.colorScheme.onSurfaceVariant
    val chevronRotation by animateFloatAsState(
        if (expanded) 180f else 0f,
        tween(MOVE_MS, easing = FastOutSlowInEasing),
        label = "storageChevron",
    )

    // Toda la tarjeta pliega y despliega; el chevron solo lo indica.
    Surface(
        onClick = onToggle,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier,
    ) {
        // El chevron de 48 dp marca el alto de la fila; el margen derecho deja su icono a 16 dp del borde.
        Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AnimatedContent(
                    targetState = expanded,
                    transitionSpec = {
                        fadeIn(tween(FADE_MS, easing = EaseInOut)) togetherWith fadeOut(tween(FADE_MS, easing = EaseInOut))
                    },
                    contentAlignment = Alignment.CenterStart,
                    label = "storageTopRow",
                    modifier = Modifier.weight(1f),
                ) { shownExpanded ->
                    if (shownExpanded) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(painterResource(R.drawable.ic_folder), null, tint = variant, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.library_folder), style = MaterialTheme.typography.labelMedium, color = variant)
                        }
                    } else {
                        StorageStats(storage)
                    }
                }
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        painterResource(R.drawable.ic_expand_more),
                        contentDescription = stringResource(if (expanded) R.string.storage_collapse else R.string.storage_expand),
                        tint = variant,
                        modifier = Modifier.graphicsLayer { rotationZ = chevronRotation },
                    )
                }
            }
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(FADE_MS, delayMillis = 50, easing = EaseInOut)) +
                    expandVertically(tween(MOVE_MS, easing = FastOutSlowInEasing), expandFrom = Alignment.Top),
                exit = fadeOut(tween(FADE_MS - 50, easing = EaseInOut)) +
                    shrinkVertically(tween(MOVE_MS, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Top),
            ) {
                Column(Modifier.padding(end = 12.dp, bottom = 12.dp)) {
                    // Pulsación larga para copiarla: es la ruta real, no una descripción.
                    SelectionContainer {
                        Text(
                            storage.path,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                        )
                    }
                    location?.let {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            it.joinToString(" › "),
                            style = MaterialTheme.typography.labelMedium,
                            color = variant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    StorageBar(storage)
                    Spacer(Modifier.height(8.dp))
                    StorageStats(storage)
                }
            }
        }
    }
}

/** "● Canciones · 1,3 GB … 46 GB libres de 128 GB". Lo libre no se corta; el tramo de canciones cede si falta sitio. */
@Composable
private fun StorageStats(storage: StorageInfo) {
    val context = LocalContext.current
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    val variant = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    ) {
        Spacer(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer))
        Text(
            stringResource(R.string.library_storage_songs, size(storage.songsBytes)),
            style = MaterialTheme.typography.bodySmall,
            color = variant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            stringResource(R.string.library_storage_free, size(storage.freeBytes), size(storage.totalBytes)),
            style = MaterialTheme.typography.bodySmall,
            color = variant,
            maxLines = 1,
        )
    }
}

private const val FADE_MS = 250
private const val MOVE_MS = 300

/** Barra de 8 dp en tres tramos. Unas canciones que ocupan poco se ven igual: su tramo mide al menos su alto. */
@Composable
private fun StorageBar(storage: StorageInfo) {
    val songsColor = MaterialTheme.colorScheme.primaryContainer
    val othersColor = MaterialTheme.colorScheme.outline
    val freeColor = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape)) {
        val total = storage.totalBytes.coerceAtLeast(1).toFloat()
        val usedEnd = size.width * ((storage.totalBytes - storage.freeBytes) / total).coerceIn(0f, 1f)
        val songsEnd = if (storage.songsBytes > 0) {
            (size.width * storage.songsBytes / total).coerceIn(size.height, size.width)
        } else {
            0f
        }
        val gap = if (songsEnd > 0) 2.dp.toPx() else 0f
        drawRect(freeColor)
        if (usedEnd > songsEnd + gap) drawRect(othersColor, Offset(songsEnd + gap, 0f), Size(usedEnd - songsEnd - gap, size.height))
        if (songsEnd > 0) drawRect(songsColor, size = Size(songsEnd, size.height))
    }
}

@Preview(name = "Oscuro")
@Composable
private fun StorageCardDarkPreview() = StorageCardPreview(darkTheme = true)

@Preview(name = "Oscuro · minimizado")
@Composable
private fun StorageCardCompactPreview() = StorageCardPreview(darkTheme = true, expanded = false)

@Preview(name = "Claro")
@Composable
private fun StorageCardLightPreview() = StorageCardPreview(darkTheme = false)

@Composable
private fun StorageCardPreview(darkTheme: Boolean, expanded: Boolean = true) {
    LiroTheme(darkTheme = darkTheme) {
        Surface(color = MaterialTheme.colorScheme.background) {
            StorageCard(PREVIEW_STORAGE, expanded, onToggle = {}, modifier = Modifier.padding(16.dp), location = listOf("Biblioteca", "Gym", "Rock"))
        }
    }
}

internal val PREVIEW_STORAGE = StorageInfo(
    path = "/data/user/0/com.liro/files/songs",
    songsBytes = 1_300_000_000,
    freeBytes = 46_000_000_000,
    totalBytes = 128_000_000_000,
)
