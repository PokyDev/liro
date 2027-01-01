package com.liro.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.player.SpectrumAnalyzer
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.exp

/*
 * Controles del reproductor, compartidos por el detalle y el mini-player.
 * Los tamaños por defecto son los del detalle; el mini-player pasa los suyos.
 */

/**
 * Espectro del audio: graves a la izquierda, agudos a la derecha. El análisis llega ~23 veces por segundo;
 * cada frame las barras se acercan a él (suben rápido, caen suave), así se mueven sin saltos.
 * En pausa se aplanan hasta quedar como una línea de puntos.
 */
@Composable
fun Waveform(
    /** Se lee en cada frame, nunca al componer: un espectro nuevo solo redibuja. Vacía = oculta: el bucle se detiene. */
    levels: () -> List<Float>,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    gap: Dp = 4.dp,
) {
    val activity by animateFloatAsState(if (isPlaying) 1f else 0f, tween(500), label = "waveActivity")
    val color = MaterialTheme.colorScheme.tertiary // Mint en oscuro, Mint oscurecido en claro
    // Un solo array mutado en cada frame; `frame` solo lo lee el dibujo, así cambiarlo redibuja sin recomponer.
    val shown = remember { levels().let { start -> FloatArray(SpectrumAnalyzer.BAND_COUNT) { start.getOrElse(it) { 0f } } } }
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect // en pausa no llegan espectros nuevos: no hace falta animar
        snapshotFlow { levels().isNotEmpty() }.collectLatest { visible ->
            if (!visible) return@collectLatest
            var last = 0L
            while (true) withFrameNanos { now ->
                val dt = if (last == 0L) 0f else (now - last) / 1e9f
                last = now
                val target = levels()
                var moved = false
                for (i in shown.indices) {
                    val from = shown[i]
                    val to = target.getOrElse(i) { 0f }
                    shown[i] = from + (to - from) * (1 - exp(-dt / if (to > from) RISE_SECONDS else FALL_SECONDS))
                    if (abs(shown[i] - from) > SETTLED) moved = true
                }
                if (moved) frame++
            }
        }
    }
    Canvas(modifier.fillMaxWidth().height(height)) {
        frame // suscribe el dibujo a cada frame animado
        val gapPx = gap.toPx()
        val barWidth = (size.width - gapPx * (shown.size - 1)) / shown.size
        shown.forEachIndexed { i, level ->
            val barHeight = maxOf(barWidth, level * activity * size.height)
            drawRoundRect(
                color = color,
                topLeft = Offset(i * (barWidth + gapPx), (size.height - barHeight) / 2),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2),
                alpha = 0.45f + 0.55f * level, // los picos brillan más
            )
        }
    }
}

private const val RISE_SECONDS = 0.04f
private const val FALL_SECONDS = 0.25f
private const val SETTLED = 0.002f // por debajo, ningún píxel cambia: no se redibuja

@Composable
fun PlayPauseButton(
    isPlaying: Boolean,
    isLoading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    size: Dp = 72.dp,
    iconSize: Dp = 32.dp,
) {
    val description = stringResource(if (isPlaying) R.string.player_pause else R.string.player_play)
    Surface(
        onClick = onClick,
        enabled = enabled && !isLoading,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier
            .size(size)
            .graphicsLayer { alpha = if (enabled) 1f else DISABLED_ALPHA }
            .semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = if (isLoading) null else isPlaying,
                transitionSpec = {
                    (fadeIn(tween(200)) + scaleIn(tween(200), initialScale = 0.7f)) togetherWith
                        (fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.7f))
                },
                label = "playPause",
            ) { playing ->
                when (playing) {
                    null -> CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        strokeWidth = iconSize / 10,
                        modifier = Modifier.size(iconSize * 7 / 8),
                    )
                    else -> Icon(
                        painter = painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
                        contentDescription = null, // lo dice el botón
                        modifier = Modifier.size(iconSize),
                    )
                }
            }
        }
    }
}

/** Anterior/Siguiente: más pequeños y sin el relleno Mint, para que el play siga siendo el protagonista. */
@Composable
fun SkipButton(
    icon: Int,
    label: Int,
    enabled: Boolean,
    size: Dp = 52.dp,
    iconSize: Dp = 26.dp,
    color: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    onClick: () -> Unit,
) {
    val description = stringResource(label)
    val alpha by animateFloatAsState(if (enabled) 1f else DISABLED_ALPHA, tween(200), label = "skipAlpha")
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = color,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .size(size)
            .graphicsLayer { this.alpha = alpha }
            .semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(iconSize))
        }
    }
}

/**
 * Repetir / Avance automático: sin relleno, los más discretos de la fila. Encendido se tiñe del acento
 * y muestra un punto debajo, para que el estado no dependa solo del color.
 */
@Composable
fun ModeToggle(icon: Int, label: Int, checked: Boolean, onToggle: () -> Unit, enabled: Boolean = true, iconSize: Dp = 24.dp) {
    val description = stringResource(label)
    val color by animateColorAsState(
        if (checked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
        tween(200),
        label = "toggleColor",
    )
    val dot by animateFloatAsState(if (checked) 1f else 0f, tween(200), label = "toggleDot")
    val alpha by animateFloatAsState(if (enabled) 1f else DISABLED_ALPHA, tween(200), label = "toggleAlpha")
    IconToggleButton(
        checked = checked,
        onCheckedChange = { onToggle() },
        enabled = enabled,
        modifier = Modifier
            .graphicsLayer { this.alpha = alpha }
            .semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(iconSize))
            Canvas(Modifier.size(4.dp).offset(y = iconSize / 2 + 5.dp)) {
                drawCircle(color, alpha = dot, radius = size.minDimension / 2 * dot)
            }
        }
    }
}

/**
 * Barra de progreso con los tiempos. Mientras se arrastra, el tiempo sigue al dedo; la canción salta al soltar.
 * [compact] (mini-player) pone los tiempos a los lados de la barra en vez de debajo, para no sumar alto.
 * [thin] (pantalla completa): pista y tirador finos en [ThinProgressHeight]; lo que se toca sigue siendo más alto y se sale de ahí.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Progress(
    /** Se lee aquí dentro: cada posición nueva recompone solo la barra. */
    positionMs: () -> Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    thin: Boolean = false,
) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val known = durationMs > 0
    val positionMs = positionMs()
    val fraction = dragging ?: if (known) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val description = stringResource(R.string.player_progress)
    val time = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
    val elapsed = formatDuration(if (known) (fraction * durationMs).toLong() else positionMs)
    val total = if (known) formatDuration(durationMs) else ""
    val colors = SliderDefaults.colors(
        thumbColor = MaterialTheme.colorScheme.primary,
        activeTrackColor = MaterialTheme.colorScheme.primaryContainer, // Mint como relleno en los dos temas
        inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant,
    )
    val interactions = remember { MutableInteractionSource() }
    val slider = @Composable { sliderModifier: Modifier ->
        Slider(
            value = fraction,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { onSeek((it * durationMs).toLong()) }
                dragging = null
            },
            enabled = known,
            colors = colors,
            interactionSource = interactions,
            thumb = { SliderDefaults.Thumb(interactions, colors = colors, enabled = known, thumbSize = DpSize(4.dp, if (thin) 18.dp else 44.dp)) },
            track = { SliderDefaults.Track(it, if (thin) Modifier.height(6.dp) else Modifier, enabled = known, colors = colors, thumbTrackGapSize = if (thin) 4.dp else 6.dp) },
            modifier = sliderModifier.semantics { contentDescription = description },
        )
    }
    if (compact) {
        Row(
            modifier.fillMaxWidth().then(if (thin) Modifier.height(ThinProgressHeight).wrapContentHeight(unbounded = true).heightIn(min = 48.dp) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(elapsed, style = time, color = MaterialTheme.colorScheme.onSurfaceVariant)
            slider(Modifier.weight(1f).padding(horizontal = 10.dp))
            Text(total, style = time, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        Column(modifier) {
            slider(Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth()) {
                Text(elapsed, style = time, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text(total, style = time, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private val ThinProgressHeight = 22.dp

const val DISABLED_ALPHA = 0.38f
