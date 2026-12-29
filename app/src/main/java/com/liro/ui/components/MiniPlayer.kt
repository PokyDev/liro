package com.liro.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.model.PlaybackIssue
import com.liro.model.RecoveryStep
import com.liro.model.Song
import com.liro.ui.theme.LiroTheme

/**
 * El detalle de la canción en pequeño, en una barra a todo el ancho sobre la de navegación: portada, ondas y los mismos
 * controles, en el mismo orden. Tocar portada o título vuelve al detalle; la X para la música.
 * [compact] lo reduce a una fila (portada, ondas más grandes, play/pausa, maximizar y X), sin título, progreso
 * ni el resto de controles.
 * Deslizarlo hacia arriba abre el detalle: el gesto lo pone quien lo coloca (LiroNavHost).
 * [hasPrevious]/[hasNext]/[canAutoNext] siguen a la cola (el mix): mientras llega, no hay a dónde ir.
 * También va arriba del detalle cuando este muestra la lista del mix.
 */
@Composable
fun MiniPlayer(
    song: Song,
    isPlaying: Boolean,
    isLoading: Boolean,
    playEnabled: Boolean,
    levels: () -> List<Float>,
    positionMs: () -> Long,
    durationMs: Long,
    repeat: Boolean,
    autoNext: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    canAutoNext: Boolean,
    compact: Boolean,
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleAutoNext: () -> Unit,
    onToggleCompact: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    /** No suena: el motivo ocupa el sitio de las ondas y la línea de la recuperación el de la barra. */
    issue: PlaybackIssue? = null,
    recoveryStep: RecoveryStep? = null,
    retryAt: Long = 0,
    /** Modo Video: la superficie del clip, que se funde sobre la miniatura cuando hay imagen ([clipAspect], ancho / alto). */
    clip: (@Composable (Modifier) -> Unit)? = null,
    clipAspect: Float? = null,
    /** En pantalla completa sobra ancho y falta alto: título y todos los controles en una fila, sin ondas ni minimizar. */
    wide: Boolean = false,
) {
    val failing = issue != null && recoveryStep != null
    // Minimizar y maximizar: el contenido se desvanece, la tarjeta cambia de medida (una sola animación, en un solo nodo)
    // y el contenido nuevo aparece mientras tanto. Nada más se mueve ni cambia de tamaño por separado.
    var compactContent by remember { mutableStateOf(compact) }
    val shownCompact = compactContent && !wide
    val contentAlpha = remember { Animatable(1f) }
    LaunchedEffect(compact) {
        if (compact != compactContent) {
            contentAlpha.animateTo(0f, tween(FADE_OUT_MS))
            compactContent = compact
        }
        contentAlpha.animateTo(1f, tween(FADE_IN_MS))
    }
    val artworkSize = if (shownCompact) 40.dp else 48.dp
    // Sin título, las ondas ocupan su hueco.
    val waveHeight = if (shownCompact) 32.dp else 20.dp
    val controls = @Composable {
        ModeToggle(R.drawable.ic_repeat, R.string.player_repeat, repeat, onToggleRepeat)
        SkipButton(
            R.drawable.ic_skip_previous, R.string.player_previous, hasPrevious, onClick = onPrevious,
            size = 40.dp, iconSize = 22.dp, color = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
        PlayPauseButton(isPlaying, isLoading, playEnabled, onPlayPause, size = 48.dp, iconSize = 24.dp)
        SkipButton(
            R.drawable.ic_skip_next, R.string.player_next, hasNext, onClick = onNext,
            size = 40.dp, iconSize = 22.dp, color = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
        ModeToggle(R.drawable.ic_auto_next, R.string.player_auto_next, autoNext, onToggleAutoNext, enabled = canAutoNext)
    }
    // Pegado a los bordes como la barra de navegación, un tono por encima de ella (surfaceContainer) para distinguirse.
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth(),
    ) {
        // Dentro de la Surface, para que el fondo siga al alto animado.
        Column(
            Modifier
                .animateContentSize(tween(RESIZE_MS, easing = FastOutSlowInEasing), alignment = Alignment.BottomCenter)
                .fillMaxWidth()
                .graphicsLayer { alpha = contentAlpha.value }
                .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClickLabel = stringResource(R.string.player_expand), role = Role.Button, onClick = onExpand)
                        // Minimizado el título no se ve, pero TalkBack sigue diciendo qué suena.
                        .semantics { if (shownCompact) contentDescription = song.title }
                        .padding(vertical = 4.dp),
                ) {
                    MiniArtwork(song.shownThumbnail, artworkSize, clip, clipAspect)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        if (!shownCompact) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(bottom = if (wide) 2.dp else 6.dp),
                            )
                        }
                        if (failing) {
                            Text(
                                text = stringResource(issue.titleRes()),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            // Minimizado no hay barra: la línea va bajo el motivo.
                            if (shownCompact && recoveryStep != null && recoveryStep != RecoveryStep.FAILED) {
                                RecoveryLine(recoveryStep, retryAt, Modifier.padding(top = 8.dp), showLabel = false)
                            }
                        } else if (wide) {
                            Text(
                                text = song.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            Waveform(levels, isPlaying, height = waveHeight, gap = 2.dp)
                        }
                    }
                }
                if (shownCompact) {
                    Box(Modifier.padding(start = 8.dp)) {
                        PlayPauseButton(isPlaying, isLoading, playEnabled, onPlayPause, size = 40.dp, iconSize = 20.dp)
                    }
                }
                if (wide) {
                    Row(
                        Modifier.padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) { controls() }
                }
                // Iconos que no dependen de la orientación: valen anclado arriba o abajo.
                if (!wide) IconButton(onClick = onToggleCompact) {
                    Icon(
                        painter = painterResource(if (shownCompact) R.drawable.ic_maximize else R.drawable.ic_minimize),
                        contentDescription = stringResource(if (shownCompact) R.string.player_maximize else R.string.player_minimize),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.player_close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!shownCompact) {
                Column {
                    if (failing && recoveryStep != null && recoveryStep != RecoveryStep.FAILED) {
                        // Mismo alto que la barra (48 dp del slider), para que nada salte.
                        Box(Modifier.height(48.dp).padding(end = 8.dp), contentAlignment = Alignment.Center) {
                            RecoveryLine(recoveryStep, retryAt, inline = true)
                        }
                    } else {
                        Progress(positionMs, durationMs, onSeek, Modifier.padding(end = 8.dp), compact = true)
                    }
                    if (!wide) Row(
                        modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        controls()
                    }
                }
            }
        }
    }
}

/**
 * La miniatura; con videoclip, su hueco se ensancha hasta la proporción del clip (como mucho 16:9) y se ve entero, sin
 * recortar. Vertical o más ancho que 16:9: con franjas negras.
 */
@Composable
private fun MiniArtwork(url: String?, height: Dp, clip: (@Composable (Modifier) -> Unit)?, aspect: Float?) {
    val showing = clip != null && aspect != null
    val shape = aspect ?: (16f / 9f)
    val slotRatio = shape.coerceIn(1f, 16f / 9f)
    val ratio by animateFloatAsState(
        if (showing) slotRatio else 1f,
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "miniClipRatio",
    )
    val clipAlpha by animateFloatAsState(if (showing) 1f else 0f, tween(FADE_IN_MS), label = "miniClip")
    Box(Modifier.size(height * ratio, height).clip(RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        Artwork(url = url, modifier = Modifier.fillMaxSize())
        if (clip != null) {
            // A su medida final desde el principio: el hueco lo descubre al ensancharse, sin volver a medir el video.
            val slotWidth = height * slotRatio
            Box(
                Modifier.requiredSize(slotWidth, height).graphicsLayer { alpha = clipAlpha }.background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                clip(if (shape >= slotRatio) Modifier.size(slotWidth, slotWidth / shape) else Modifier.size(height * shape, height))
            }
        }
    }
}

/**
 * Alto del mini-player mientras se ve: las listas lo suman a su relleno inferior para poder subir la última fila por
 * encima de él (el mini-player se superpone al contenido, no le quita sitio).
 */
val LocalMiniPlayerInset = compositionLocalOf { 0.dp }

private const val FADE_OUT_MS = 100
private const val FADE_IN_MS = 200
private const val RESIZE_MS = 250

@Preview(name = "Oscuro")
@Composable
private fun MiniPlayerDarkPreview() = MiniPlayerPreview(darkTheme = true, inList = true, compact = false)

@Preview(name = "Claro, sin lista")
@Composable
private fun MiniPlayerLightPreview() = MiniPlayerPreview(darkTheme = false, inList = false, compact = false)

@Preview(name = "Minimizado")
@Composable
private fun MiniPlayerCompactPreview() = MiniPlayerPreview(darkTheme = true, inList = true, compact = true)

@Preview(name = "Pantalla completa", widthDp = 800)
@Composable
private fun MiniPlayerWidePreview() = MiniPlayerPreview(darkTheme = true, inList = true, compact = false, wide = true)

@Composable
private fun MiniPlayerPreview(darkTheme: Boolean, inList: Boolean, compact: Boolean, wide: Boolean = false) {
    LiroTheme(darkTheme = darkTheme) {
        MiniPlayer(
            song = Song("", "De música ligera", "Soda Stereo", 212),
            isPlaying = true,
            isLoading = false,
            playEnabled = true,
            levels = { List(32) { (1f - it / 40f) * (0.5f + ((it * 37) % 10) / 20f) } },
            positionMs = { 74_000 },
            durationMs = 212_000,
            repeat = false,
            autoNext = true,
            hasPrevious = inList,
            hasNext = inList,
            canAutoNext = inList,
            compact = compact,
            wide = wide,
            onExpand = {},
            onPlayPause = {},
            onSeek = {},
            onPrevious = {},
            onNext = {},
            onToggleRepeat = {},
            onToggleAutoNext = {},
            onToggleCompact = {},
            onClose = {},
        )
    }
}
