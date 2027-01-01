package com.liro.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.model.DownloadState
import com.liro.ui.theme.LiroTheme

/** Cuánto espera el botón armado al segundo toque. El ViewModel lo desarma pasado este tiempo. */
const val DOWNLOAD_CONFIRM_MS = 3_000

/** Lo que dibuja el botón: el estado de la descarga, salvo que esté armado esperando confirmación. */
private enum class Look { IDLE, ARMED, QUEUED, DOWNLOADING, DONE, FAILED }

/**
 * Botón de descarga con confirmación: el primer toque lo arma (¿↓? y un anillo que se vacía en
 * [DOWNLOAD_CONFIRM_MS]) y solo el segundo descarga. Luego el anillo muestra el progreso y, al terminar, queda un ✓.
 * Es el mismo en las filas de la búsqueda y en el detalle: 48 dp de área táctil y un anillo de 36 dp.
 * [state] null = no descargada.
 */
@Composable
fun DownloadButton(state: DownloadState?, armed: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, iconSize: Dp = 24.dp) {
    val look = when {
        state == DownloadState.Done -> Look.DONE
        armed -> Look.ARMED
        state == DownloadState.Queued -> Look.QUEUED
        state is DownloadState.Downloading -> Look.DOWNLOADING
        state == DownloadState.Failed -> Look.FAILED
        else -> Look.IDLE
    }
    val clickable = look == Look.IDLE || look == Look.ARMED || look == Look.FAILED
    val accent = MaterialTheme.colorScheme.tertiary // Mint en oscuro, Mint oscurecido en claro
    val track = MaterialTheme.colorScheme.outlineVariant
    val progress = (state as? DownloadState.Downloading)?.progress
    val description = stringResource(
        when (look) {
            Look.IDLE -> R.string.download
            Look.ARMED -> R.string.download_confirm
            Look.QUEUED -> R.string.download_queued
            Look.DOWNLOADING -> R.string.download_running
            Look.DONE -> R.string.download_done
            Look.FAILED -> R.string.download_failed
        },
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .then(if (clickable) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .semantics {
                contentDescription = description
                liveRegion = LiveRegionMode.Polite
                if (look == Look.DOWNLOADING && progress != null) progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
            },
    ) {
        AnimatedContent(
            targetState = look,
            transitionSpec = {
                // El ✓ es el momento de éxito: entra creciendo. Lo demás, fundido cruzado.
                val enter = if (targetState == Look.DONE || targetState == Look.ARMED) {
                    fadeIn(tween(250)) + scaleIn(tween(250), initialScale = 0.8f)
                } else {
                    fadeIn(tween(200))
                }
                enter togetherWith fadeOut(tween(150))
            },
            label = "downloadLook",
        ) { shown ->
            Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                when (shown) {
                    Look.IDLE -> Icon(painterResource(R.drawable.ic_download), null, Modifier.size(iconSize), tint = accent)
                    Look.FAILED -> Icon(painterResource(R.drawable.ic_download), null, Modifier.size(iconSize), tint = MaterialTheme.colorScheme.error)
                    Look.ARMED -> {
                        CountdownRing(accent, track)
                        Icon(painterResource(R.drawable.ic_download_confirm), null, tint = accent, modifier = Modifier.size(24.dp))
                    }
                    Look.QUEUED -> {
                        CircularProgressIndicator(color = accent, trackColor = track, strokeWidth = 2.5.dp, modifier = Modifier.size(36.dp))
                        Icon(painterResource(R.drawable.ic_download), null, tint = accent, modifier = Modifier.size(16.dp))
                    }
                    Look.DOWNLOADING -> {
                        if (progress == null) {
                            CircularProgressIndicator(color = accent, trackColor = track, strokeWidth = 2.5.dp, modifier = Modifier.size(36.dp))
                        } else {
                            val shownProgress by animateFloatAsState(progress, tween(250, easing = LinearEasing), label = "downloadProgress")
                            Ring(shownProgress, accent, track)
                        }
                        Icon(painterResource(R.drawable.ic_download), null, tint = accent, modifier = Modifier.size(16.dp))
                    }
                    Look.DONE -> Icon(painterResource(R.drawable.ic_check), null, Modifier.size(iconSize), tint = accent)
                }
            }
        }
    }
}

/**
 * [DownloadButton] con una X a su izquierda mientras la descarga está en cola o en curso: la cancela al momento.
 * La X entra con un fundido y abre su hueco a la vez, para que el resto de la fila no salte.
 */
@Composable
fun DownloadControls(
    state: DownloadState?,
    armed: Boolean,
    onDownloadClick: () -> Unit,
    onCancelClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        AnimatedVisibility(
            visible = state == DownloadState.Queued || state is DownloadState.Downloading,
            enter = fadeIn(tween(200)) + expandHorizontally(tween(200), expandFrom = Alignment.End),
            exit = fadeOut(tween(200)) + shrinkHorizontally(tween(200), shrinkTowards = Alignment.End),
        ) {
            IconButton(onClick = onCancelClick) {
                Icon(
                    painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.download_cancel),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        DownloadButton(state, armed, onDownloadClick, iconSize = iconSize)
    }
}

/** Anillo que se vacía en [DOWNLOAD_CONFIRM_MS]. Sin animaciones del sistema queda lleno y quieto. */
@Composable
internal fun CountdownRing(color: Color, track: Color) {
    val animationsOff = rememberAnimationsOff()
    val remaining = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        if (!animationsOff) remaining.animateTo(0f, tween(DOWNLOAD_CONFIRM_MS, easing = LinearEasing))
    }
    Ring(remaining.value, color, track)
}

/** Anillo (36 dp si no se dice otra cosa) lleno en [progress] (0–1), en sentido horario desde arriba. */
@Composable
internal fun Ring(progress: Float, color: Color, track: Color, modifier: Modifier = Modifier.size(36.dp), strokeWidth: Dp = 2.5.dp) {
    Canvas(modifier) {
        val stroke = strokeWidth.toPx()
        val inset = stroke / 2
        val arcSize = Size(size.width - stroke, size.height - stroke)
        drawCircle(track, radius = (size.minDimension - stroke) / 2, style = Stroke(stroke))
        drawArc(
            color = color,
            startAngle = -90f,
            sweepAngle = 360f * progress.coerceIn(0f, 1f),
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
    }
}

@Preview(name = "Oscuro")
@Composable
private fun DownloadButtonDarkPreview() = DownloadButtonPreview(darkTheme = true)

@Preview(name = "Claro")
@Composable
private fun DownloadButtonLightPreview() = DownloadButtonPreview(darkTheme = false)

@Composable
private fun DownloadButtonPreview(darkTheme: Boolean) {
    LiroTheme(darkTheme = darkTheme) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Row {
                DownloadButton(null, armed = false, onClick = {})
                DownloadButton(null, armed = true, onClick = {})
                DownloadControls(DownloadState.Downloading(0.4f), armed = false, onDownloadClick = {}, onCancelClick = {})
                DownloadButton(DownloadState.Done, armed = false, onClick = {})
                DownloadButton(DownloadState.Failed, armed = false, onClick = {})
            }
        }
    }
}
