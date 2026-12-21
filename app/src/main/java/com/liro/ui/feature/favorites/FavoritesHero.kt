package com.liro.ui.feature.favorites

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.model.DownloadState
import com.liro.ui.components.ConfirmButton
import com.liro.ui.components.ConfirmTone
import com.liro.ui.components.CoverMosaic
import com.liro.ui.components.DownloadButton
import com.liro.ui.components.PlayButton
import com.liro.ui.components.rememberAnimationsOff
import com.liro.ui.theme.LiroTheme

/**
 * Cabecera de Favoritos: lo que en la Biblioteca es la tarjeta de almacenamiento, aquí es para escuchar.
 * El mosaico de las últimas portadas ocupa la derecha a sangre y se funde con la tarjeta hacia el texto; encima,
 * el título, cuántas son y cuánto duran, y ▶ (todas en orden), Aleatorio y Mix (el de YouTube a partir de una favorita,
 * que intercala tus favoritas). Debajo, cuántas suenan sin datos y "Descargar N" (dos toques) para el resto; mientras
 * bajan, la barra avanza con un brillo sobre lo que falta.
 * Minimizada ([expanded] false) queda una fila con lo que se toca: ▶, Aleatorio y Mix solo con su icono y el botón de
 * descarga redondo (el de las filas: dos toques, anillo de progreso, ✓). Un toque fuera de los botones, o en las flechas
 * de arriba a la derecha, la minimiza o la expande. Dentro de una lista, lo mismo de esa lista.
 */
@Composable
fun FavoritesHero(
    title: String,
    covers: List<String>,
    songCount: Int,
    durationSeconds: Long,
    /** Descargadas. */
    offlineCount: Int,
    /** Las que se pueden descargar (sin descargar o fallidas; en cola o descargando no cuentan). */
    missingCount: Int,
    /** En cola o descargando. */
    inFlightCount: Int,
    /** Cuánto llevan, de media, las que están en cola o descargando (0–1). */
    inFlightProgress: Float,
    downloadArmed: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onMix: () -> Unit,
    onDownloadMissing: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val card = colors.surfaceContainer
    val enter = fadeIn(tween(FADE_MS, delayMillis = 50, easing = EaseInOut)) +
        expandVertically(tween(MOVE_MS, easing = FastOutSlowInEasing), expandFrom = Alignment.Top)
    val exit = fadeOut(tween(FADE_MS - 50, easing = EaseInOut)) +
        shrinkVertically(tween(MOVE_MS, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Top)
    // Toda la tarjeta alterna; los botones de dentro se quedan con su propio toque.
    Surface(onClick = onToggle, color = card, shape = RoundedCornerShape(24.dp), modifier = modifier.fillMaxWidth()) {
        Column {
            Box(Modifier.fillMaxWidth()) {
                // Con nombre completo: dentro de la Column, el AnimatedVisibility de ColumnScope no sirve en este Box.
                androidx.compose.animation.AnimatedVisibility(
                    visible = expanded,
                    enter = fadeIn(tween(FADE_MS)),
                    exit = fadeOut(tween(FADE_MS - 50)),
                    modifier = Modifier.matchParentSize(),
                ) {
                    Row(Modifier.fillMaxSize()) {
                        Spacer(Modifier.weight(1f))
                        Box(Modifier.fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true)) {
                            CoverMosaic(covers, Modifier.fillMaxSize())
                            // Se funde hacia el texto: a la izquierda es la tarjeta; a la derecha, la portada casi entera.
                            Box(
                                Modifier.fillMaxSize().background(
                                    Brush.horizontalGradient(0f to card, 0.6f to card.copy(alpha = 0.75f), 1f to card.copy(alpha = 0.15f)),
                                ),
                            )
                        }
                    }
                }
                Column(Modifier.padding(start = 20.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)) {
                    AnimatedVisibility(expanded, enter = enter, exit = exit) {
                        Column(Modifier.padding(top = 12.dp, end = 52.dp)) { // el hueco de las flechas
                            Text(
                                text = title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.semantics { heading() },
                            )
                            Text(
                                text = songsMeta(songCount, durationSeconds),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                            )
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PlayButton(title, onPlay)
                        Spacer(Modifier.width(10.dp))
                        HeroPill(R.drawable.ic_shuffle, stringResource(R.string.favorites_shuffle), expanded, onShuffle)
                        Spacer(Modifier.width(8.dp))
                        HeroPill(R.drawable.ic_auto_next, stringResource(R.string.favorites_mix), expanded, onMix, stringResource(R.string.favorites_mix_description))
                        Spacer(Modifier.weight(1f))
                        AnimatedVisibility(
                            visible = !expanded,
                            enter = fadeIn(tween(FADE_MS, delayMillis = 50)) + expandHorizontally(tween(MOVE_MS, easing = FastOutSlowInEasing)),
                            exit = fadeOut(tween(FADE_MS - 50)) + shrinkHorizontally(tween(MOVE_MS, easing = FastOutSlowInEasing)),
                        ) {
                            Row {
                                DownloadButton(
                                    state = when {
                                        inFlightCount > 0 -> DownloadState.Downloading(inFlightProgress)
                                        missingCount > 0 -> null
                                        else -> DownloadState.Done
                                    },
                                    armed = downloadArmed,
                                    onClick = onDownloadMissing,
                                )
                                Spacer(Modifier.width(48.dp)) // las flechas
                            }
                        }
                    }
                }
                ToggleArrows(expanded, onToggle, Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 4.dp))
            }
            AnimatedVisibility(expanded, enter = enter, exit = exit) {
                OfflineStrip(offlineCount, songCount, missingCount, inFlightCount, inFlightProgress, downloadArmed, onDownloadMissing)
            }
        }
    }
}

/** Las flechas del mini-player: hacia dentro minimiza, hacia fuera expande. Sobre un círculo para leerse sobre las portadas. */
@Composable
private fun ToggleArrows(expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val description = stringResource(if (expanded) R.string.favorites_hero_collapse else R.string.favorites_hero_expand)
    Surface(
        onClick = onToggle,
        shape = CircleShape,
        color = Color.Transparent,
        modifier = modifier.size(48.dp).semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(colors.surfaceContainer.copy(alpha = 0.8f)), contentAlignment = Alignment.Center) {
                AnimatedContent(
                    targetState = expanded,
                    transitionSpec = {
                        (fadeIn(tween(200)) + scaleIn(tween(200), initialScale = 0.7f)) togetherWith
                            (fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.7f))
                    },
                    label = "heroArrows",
                ) { shownExpanded ->
                    Icon(
                        painterResource(if (shownExpanded) R.drawable.ic_minimize else R.drawable.ic_maximize),
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/**
 * Píldora tonal neutra (no Mint: el único Mint de la tarjeta es ▶). Minimizada, la etiqueta se pliega hacia el icono
 * y queda un círculo de 40 dp.
 */
@Composable
private fun HeroPill(@DrawableRes icon: Int, label: String, expanded: Boolean, onClick: () -> Unit, description: String? = null) {
    val colors = MaterialTheme.colorScheme
    val end by animateDpAsState(if (expanded) 16.dp else 11.dp, tween(MOVE_MS, easing = FastOutSlowInEasing), label = "pillEnd")
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = colors.surfaceContainerHighest,
        contentColor = colors.onSurface,
        modifier = Modifier.semantics {
            contentDescription = description ?: label
            role = Role.Button
        },
    ) {
        Row(Modifier.height(40.dp).padding(start = 11.dp, end = end).clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(FADE_MS, delayMillis = 50)) + expandHorizontally(tween(MOVE_MS, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(FADE_MS - 100)) + shrinkHorizontally(tween(MOVE_MS, easing = FastOutSlowInEasing)),
            ) {
                Row {
                    Spacer(Modifier.width(6.dp))
                    Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
    }
}

/**
 * Cuántas suenan sin datos, con una barra (Mint como relleno, como el progreso del reproductor), y "Descargar N" para
 * las que faltan. Descargando, el texto dice cuántas bajan y cuánto llevan, la barra engorda y lo que falta por bajar
 * se ve en Mint tenue con un brillo que lo recorre; lo bajado avanza en Mint sólido. Con todas descargadas, ✓.
 */
@Composable
private fun OfflineStrip(
    offline: Int,
    total: Int,
    missing: Int,
    inFlight: Int,
    inFlightProgress: Float,
    armed: Boolean,
    onDownload: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val downloading = inFlight > 0
    val safeTotal = total.coerceAtLeast(1).toFloat()
    val done by animateFloatAsState((offline + inFlight * inFlightProgress) / safeTotal, tween(400, easing = EaseInOut), label = "offlineDone")
    val target by animateFloatAsState((offline + inFlight) / safeTotal, tween(400, easing = EaseInOut), label = "offlineTarget")
    val barHeight by animateDpAsState(if (downloading) 6.dp else 4.dp, tween(MOVE_MS, easing = FastOutSlowInEasing), label = "offlineBar")
    val animationsOff = rememberAnimationsOff()
    // Solo mientras baja algo: si no, la barra no se vuelve a dibujar en cada frame.
    val shine = if (downloading && !animationsOff) {
        rememberInfiniteTransition(label = "offlineShine").animateFloat(
            initialValue = -0.3f,
            targetValue = 1.3f,
            animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
            label = "offlineShineX",
        )
    } else {
        null
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            val allOffline = offline >= total
            Row(verticalAlignment = Alignment.CenterVertically) {
                AnimatedVisibility(
                    visible = allOffline,
                    enter = fadeIn(tween(150)) + scaleIn(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), initialScale = 0.4f),
                    exit = fadeOut(tween(150)) + scaleOut(tween(150)),
                ) {
                    Row {
                        Icon(painterResource(R.drawable.ic_check), null, tint = colors.tertiary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                }
                // Cambia de frase o sube la cuenta: rueda hacia arriba. El % que avanza no rueda (sería un parpadeo).
                AnimatedContent(
                    targetState = Triple(downloading, allOffline, offline),
                    transitionSpec = {
                        (slideInVertically(tween(250, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(200))) togetherWith
                            (slideOutVertically(tween(250, easing = FastOutSlowInEasing)) { -it / 2 } + fadeOut(tween(150)))
                    },
                    label = "offlineText",
                ) { (shownDownloading, shownAll, shownOffline) ->
                    Text(
                        text = when {
                            shownDownloading -> pluralStringResource(
                                R.plurals.favorites_downloading,
                                inFlight,
                                inFlight,
                                (inFlightProgress * 100).toInt(),
                            )
                            shownAll -> stringResource(R.string.favorites_offline_all)
                            else -> stringResource(R.string.favorites_offline, shownOffline, total)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(barHeight)
                    .clip(CircleShape)
                    .background(colors.surfaceContainerHighest)
                    .drawBehind {
                        val doneEnd = size.width * done.coerceIn(0f, 1f)
                        val targetEnd = size.width * target.coerceIn(0f, 1f)
                        if (targetEnd > doneEnd) {
                            // Lo que está bajando: Mint tenue, y un brillo que lo recorre de izquierda a derecha.
                            val span = Size(targetEnd - doneEnd, size.height)
                            drawRect(colors.primaryContainer.copy(alpha = 0.35f), Offset(doneEnd, 0f), span)
                            if (shine != null) {
                                val x = size.width * shine.value
                                val glow = size.width * 0.18f
                                drawRect(
                                    Brush.horizontalGradient(
                                        0f to Color.Transparent,
                                        0.5f to colors.primaryContainer.copy(alpha = 0.8f),
                                        1f to Color.Transparent,
                                        startX = x - glow,
                                        endX = x + glow,
                                    ),
                                    Offset(doneEnd, 0f),
                                    span,
                                )
                            }
                        }
                        drawRect(colors.primaryContainer, size = Size(doneEnd, size.height))
                    },
            )
        }
        AnimatedContent(
            targetState = missing > 0,
            transitionSpec = { fadeIn(tween(200, easing = EaseInOut)) togetherWith fadeOut(tween(200, easing = EaseInOut)) },
            label = "offlineAction",
        ) { canDownload ->
            if (canDownload) {
                ConfirmButton(
                    label = pluralStringResource(R.plurals.favorites_download_missing, missing, missing),
                    armedLabel = stringResource(R.string.delete_sure),
                    armed = armed,
                    onClick = onDownload,
                    tone = ConfirmTone.Brand,
                    modifier = Modifier.padding(start = 8.dp),
                )
            } else {
                Spacer(Modifier.width(12.dp))
            }
        }
    }
}

private const val FADE_MS = 250
private const val MOVE_MS = 300

/** "12 canciones · 48 min"; sin duración conocida (YouTube no siempre la da), solo "12 canciones". */
@Composable
fun songsMeta(count: Int, durationSeconds: Long): String {
    val songs = pluralStringResource(R.plurals.folder_songs, count, count)
    return if (durationSeconds < 30) songs else stringResource(R.string.favorites_meta, songs, durationLabel(durationSeconds))
}

/** "1 h 52 min", "48 min". */
@Composable
fun durationLabel(seconds: Long): String {
    val minutes = (seconds + 30) / 60
    return if (minutes >= 60) {
        stringResource(R.string.duration_hours, (minutes / 60).toInt(), (minutes % 60).toInt())
    } else {
        stringResource(R.string.duration_minutes, minutes.toInt())
    }
}

@Preview(name = "Oscuro · descargando")
@Composable
private fun FavoritesHeroPreview() {
    LiroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            FavoritesHero(
                title = stringResource(R.string.favorites_title),
                covers = listOf("a", "b", "c", "d"),
                songCount = 30,
                durationSeconds = 6720,
                offlineCount = 18,
                missingCount = 8,
                inFlightCount = 4,
                inFlightProgress = 0.45f,
                downloadArmed = false,
                expanded = true,
                onToggle = {}, onPlay = {}, onShuffle = {}, onMix = {}, onDownloadMissing = {},
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Preview(name = "Oscuro · minimizada")
@Composable
private fun FavoritesHeroCollapsedPreview() {
    LiroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            FavoritesHero(
                title = stringResource(R.string.favorites_title),
                covers = listOf("a", "b", "c"),
                songCount = 30,
                durationSeconds = 6720,
                offlineCount = 18,
                missingCount = 12,
                inFlightCount = 0,
                inFlightProgress = 0f,
                downloadArmed = false,
                expanded = false,
                onToggle = {}, onPlay = {}, onShuffle = {}, onMix = {}, onDownloadMissing = {},
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Preview(name = "Claro · todas sin conexión")
@Composable
private fun FavoritesHeroLightPreview() {
    LiroTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            FavoritesHero(
                title = "Gym",
                covers = emptyList(),
                songCount = 8,
                durationSeconds = 1830,
                offlineCount = 8,
                missingCount = 0,
                inFlightCount = 0,
                inFlightProgress = 0f,
                downloadArmed = false,
                expanded = true,
                onToggle = {}, onPlay = {}, onShuffle = {}, onMix = {}, onDownloadMissing = {},
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}
