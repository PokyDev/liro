package com.liro.ui.components

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liro.R
import com.liro.model.ClipError
import com.liro.ui.feature.player.CLIP_NOTICE_MS
import com.liro.ui.theme.LiroTheme

/**
 * En el sitio de la portada: por qué no hay videoclip, el tiempo de leerlo ([until], en `SystemClock.elapsedRealtime()`)
 * y vuelve la portada. La música sigue sonando debajo.
 */
@Composable
fun ClipErrorNotice(error: ClipError, until: Long, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.background(MaterialTheme.colorScheme.surfaceContainer)) {
        // Con la letra grande del sistema la portada encoge y el texto crece: aumenta solo hasta donde cabe.
        val density = LocalDensity.current
        val fontScale = minOf(density.fontScale, maxOf(1f, maxHeight / NOTICE_HEIGHT))
        CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) { NoticeContent(error, until) }
    }
}

@Composable
private fun NoticeContent(error: ClipError, until: Long) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = when (error) {
                is ClipError.Http -> error.code.toString()
                ClipError.Offline -> stringResource(R.string.clip_error_offline_big)
                ClipError.NoVideo -> stringResource(R.string.clip_error_none_big)
                ClipError.Unknown -> stringResource(R.string.clip_error_unknown_big)
            },
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.Bold,
            // Mint en oscuro y su versión oscura en claro; con esta opacidad sigue por encima de 3:1 en los dos.
            color = colors.tertiary.copy(alpha = 0.75f),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = MaterialTheme.typography.displayMedium.fontSize),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(
                when (error) {
                    is ClipError.Http -> R.string.clip_error_http
                    ClipError.Offline -> R.string.clip_error_offline
                    ClipError.NoVideo -> R.string.clip_error_none
                    ClipError.Unknown -> R.string.clip_error_unknown
                },
            ),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(if (error == ClipError.NoVideo) R.string.clip_error_detail_none else R.string.clip_error_detail),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        val remaining = rememberRemaining(until, CLIP_NOTICE_MS)
        CountdownBar({ remaining.floatValue }, Modifier.fillMaxWidth(0.6f))
    }
}

/** Lo que ocupa el texto con la letra normal, con el detalle en tres líneas. */
private val NOTICE_HEIGHT = 170.dp

@Preview(name = "403 · oscuro")
@Composable
private fun ClipError403DarkPreview() = LiroTheme(darkTheme = true) {
    ClipErrorNotice(ClipError.Http(403), SystemClock.elapsedRealtime() + CLIP_NOTICE_MS, Modifier.size(340.dp))
}

@Preview(name = "Sin red · claro")
@Composable
private fun ClipErrorOfflineLightPreview() = LiroTheme(darkTheme = false) {
    ClipErrorNotice(ClipError.Offline, SystemClock.elapsedRealtime() + CLIP_NOTICE_MS, Modifier.size(340.dp))
}
