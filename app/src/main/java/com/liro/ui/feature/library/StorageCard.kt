package com.liro.ui.feature.library

import android.text.format.Formatter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.model.StorageInfo
import com.liro.ui.theme.LiroTheme

/**
 * Transparencia de la Biblioteca: en qué carpeta viven las canciones y cuánto ocupan del dispositivo.
 * La barra suma el total: canciones (Mint, relleno como el slider), el resto ocupado (Slate) y lo libre (pista vacía).
 */
@Composable
fun StorageCard(storage: StorageInfo, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    val variant = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(16.dp), modifier = modifier) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_folder), null, tint = variant, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.library_folder), style = MaterialTheme.typography.labelMedium, color = variant)
            }
            Spacer(Modifier.height(4.dp))
            // Pulsación larga para copiarla: es la ruta real, no una descripción.
            SelectionContainer {
                Text(
                    storage.path,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                )
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                StorageBar(storage)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Spacer(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer))
                    Text(
                        stringResource(R.string.library_storage_songs, size(storage.songsBytes)),
                        style = MaterialTheme.typography.bodySmall,
                        color = variant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        stringResource(R.string.library_storage_free, size(storage.freeBytes), size(storage.totalBytes)),
                        style = MaterialTheme.typography.bodySmall,
                        color = variant,
                    )
                }
            }
        }
    }
}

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

@Preview(name = "Claro")
@Composable
private fun StorageCardLightPreview() = StorageCardPreview(darkTheme = false)

@Composable
private fun StorageCardPreview(darkTheme: Boolean) {
    LiroTheme(darkTheme = darkTheme) {
        Surface(color = MaterialTheme.colorScheme.background) {
            StorageCard(PREVIEW_STORAGE, Modifier.padding(16.dp))
        }
    }
}

internal val PREVIEW_STORAGE = StorageInfo(
    path = "/data/user/0/com.liro/files/songs",
    songsBytes = 1_300_000_000,
    freeBytes = 46_000_000_000,
    totalBytes = 128_000_000_000,
)
