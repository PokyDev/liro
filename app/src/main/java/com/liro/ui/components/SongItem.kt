package com.liro.ui.components

import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.annotation.DrawableRes
import androidx.annotation.PluralsRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.util.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.transformations
import coil3.size.Scale
import com.liro.R
import com.liro.model.Song
import com.liro.model.SongStats
import com.liro.ui.theme.LiroTheme
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay

internal val ThumbnailShape = RoundedCornerShape(8.dp)

/** Fila de canción: portada, título, artista y [SongMeta]. Toda la fila es el área táctil; [trailing] (p. ej. descargar) tiene la suya. */
@Composable
fun SongItem(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    /** Encima de la portada (p. ej. la marca de seleccionada): no ocupa ancho, así la fila no se mueve. */
    artworkOverlay: (@Composable BoxScope.() -> Unit)? = null,
    /** Margen con los bordes (la Biblioteca usa el de su tarjeta de almacenamiento). */
    edgePadding: Dp = 20.dp,
    /** Corazón de favoritas ([FavoriteButton]), antes de [trailing]. */
    favorite: (@Composable () -> Unit)? = null,
    /** Si es la que suena. null: lo decide [LocalNowPlaying] por la URL (el mix lo da por posición). */
    current: Boolean? = null,
) {
    val hasButtons = favorite != null || trailing != null
    val nowPlaying = LocalNowPlaying.current
    val byUrl by remember(song.url, nowPlaying) { derivedStateOf { nowPlaying.value.url == song.url } }
    val isCurrent = current ?: byUrl
    // Cada fila anima lo suyo: al pasar de una canción a otra, una se apaga mientras la siguiente se enciende.
    val progress = animateFloatAsState(if (isCurrent) 1f else 0f, tween(400, easing = EaseInOut), label = "nowPlaying")
    val shown by remember { derivedStateOf { progress.value > 0f } }
    val kinds = LocalSongKinds.current
    val isVideo by remember(song.url, kinds) { derivedStateOf { song.url in kinds.videoUrls.value } }
    val stats by remember(song.url, kinds) { derivedStateOf { kinds.stats.value[song.url] } }
    LaunchedEffect(song.url, kinds) {
        kinds.onShown(song.url)
        delay(SETTLED_MS)
        kinds.onSettled(song.url)
    }
    val highlight = MaterialTheme.colorScheme.surfaceContainerHighest
    val nowPlayingLabel = stringResource(R.string.player_mix_now_playing)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind { drawRect(highlight.copy(alpha = highlight.alpha * progress.value)) }
            .semantics { if (isCurrent) stateDescription = nowPlayingLabel }
            .clickable(onClick = onClick)
            // Con botón al final, su icono queda alineado con los del header (a 20 dp del borde).
            .padding(start = edgePadding, end = if (hasButtons) 8.dp else edgePadding, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp).clip(ThumbnailShape), contentAlignment = Alignment.Center) {
            Artwork(song.shownThumbnail, Modifier.fillMaxSize())
            if (shown) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = progress.value }
                        .background(Color.Black.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center,
                ) {
                    PlayingBars(playing = { isCurrent && nowPlaying.value.playing })
                }
            }
            artworkOverlay?.invoke(this)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            SongMeta(
                isVideo = isVideo,
                views = stats?.views?.takeIf { it >= 0 } ?: song.viewCount,
                likes = stats?.likes ?: -1,
                duration = formatDuration(song.durationSeconds * 1000),
            )
        }
        if (hasButtons) Spacer(Modifier.width(8.dp))
        favorite?.invoke()
        trailing?.invoke()
    }
}

/** Última línea de la fila: icono de video (solo si lo es), vistas, likes y duración. Lo que no se sabe no deja hueco. */
@Composable
private fun SongMeta(isVideo: Boolean, views: Long, likes: Long, duration: String) {
    Row(
        // El alto de una línea, aunque aún no haya datos: al llegar, la fila no crece.
        modifier = Modifier.shrinkToFit(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isVideo) {
            // tertiary: Mint en oscuro, Mint oscurecido en claro (Mint no se vería como icono sobre claro).
            Icon(
                painterResource(R.drawable.ic_video),
                stringResource(R.string.search_filter_video),
                Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.tertiary,
            )
        }
        val style = MaterialTheme.typography.labelMedium
        if (views >= 0) Stat(R.drawable.ic_views, R.plurals.views, views, style, 14.dp)
        if (likes >= 0) Stat(R.drawable.ic_like, R.plurals.likes, likes, style, 14.dp)
        Text(duration, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** Icono y número abreviado, sin palabra (vistas, likes). TalkBack sí la dice: "412 M vistas" ([label]). */
@Composable
fun Stat(@DrawableRes icon: Int, @PluralsRes label: Int, count: Long, style: TextStyle, iconSize: Dp) {
    val number = formatCount(count)
    val description = pluralStringResource(label, count.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), number)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(iconSize), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(4.dp))
        Text(
            text = number,
            style = style,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.semantics { contentDescription = description },
        )
    }
}

/** Mide a su ancho natural y, si no cabe, se encoge entero (letra grande, filas estrechas) en vez de cortarse. */
fun Modifier.shrinkToFit() = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
    val scale = if (placeable.width > constraints.maxWidth) constraints.maxWidth.toFloat() / placeable.width else 1f
    layout(constraints.constrainWidth(placeable.width), placeable.height) {
        placeable.placeWithLayer(0, 0) {
            transformOrigin = TransformOrigin(0f, 0.5f)
            scaleX = scale
            scaleY = scale
        }
    }
}

/** La canción que suena (o carga) y si avanza: la pone `LiroNavHost`; cada [SongItem] la compara con la suya. */
data class NowPlaying(val url: String? = null, val playing: Boolean = false)

val LocalNowPlaying = staticCompositionLocalOf<State<NowPlaying>> { mutableStateOf(NowPlaying()) }

/**
 * Tres barras blancas sobre la portada de la que suena. Sonando suben y bajan cada una a su ritmo; en pausa (o sin
 * animaciones del sistema) se posan en su forma fija. Todo se lee al dibujar: no recompone en cada frame.
 */
@Composable
private fun PlayingBars(playing: () -> Boolean) {
    val animationsOff = rememberAnimationsOff()
    val activity = animateFloatAsState(if (playing() && !animationsOff) 1f else 0f, tween(300), label = "barsActivity")
    val phase: () -> Float = if (animationsOff) {
        { 0f }
    } else {
        val value = rememberInfiniteTransition(label = "bars").animateFloat(
            initialValue = 0f,
            targetValue = TWO_PI,
            animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
            label = "barsPhase",
        )
        value::value
    }
    Canvas(Modifier.size(24.dp)) {
        val unit = size.width / 24f
        val t = activity.value
        val p = phase()
        BARS.forEach { (x, rest, speed, offset) ->
            // Frecuencias enteras: al volver la fase a 0 cada barra está donde empezó y el ciclo no salta.
            val moving = lerp(3f, 14f, (sin(p * speed + offset) + 1f) / 2f)
            val h = lerp(rest, moving, t)
            drawLine(
                color = Color.White,
                start = Offset(x * unit, 18f * unit),
                end = Offset(x * unit, (18f - h) * unit),
                strokeWidth = 2.5f * unit,
                cap = StrokeCap.Round,
            )
        }
    }
}

private const val TWO_PI = (2 * PI).toFloat()

/** x, alto en reposo, vueltas por ciclo y desfase (en unidades del icono de 24). */
private val BARS = listOf(
    floatArrayOf(6f, 8f, 2f, 0f),
    floatArrayOf(12f, 13f, 3f, 1.9f),
    floatArrayOf(18f, 5f, 1f, 4.1f),
)

/** Forma de [SongItem] mientras llegan los resultados. [alpha] lo anima la lista para que todas pulsen a la vez. */
@Composable
fun SongItemPlaceholder(alpha: () -> Float, modifier: Modifier = Modifier) {
    val block = MaterialTheme.colorScheme.surfaceContainerHigh
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .graphicsLayer { this.alpha = alpha() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp).clip(ThumbnailShape).background(block))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Box(Modifier.fillMaxWidth(0.7f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(block))
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth(0.45f).height(12.dp).clip(RoundedCornerShape(4.dp)).background(block))
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth(0.3f).height(10.dp).clip(RoundedCornerShape(4.dp)).background(block))
        }
    }
}

/** [count] filas con la forma de [SongItem], latiendo a la vez, mientras llega la lista. */
@Composable
fun SongListPlaceholder(count: Int, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.45f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "skeletonAlpha",
    )
    Column(modifier) {
        repeat(count) { SongItemPlaceholder(alpha = { alpha }) }
    }
}

/**
 * Portada de una canción con fondo tonal mientras carga (o si no hay imagen).
 * Con [placeholderUrl] (la miniatura ya cargada en una lista), esta se muestra al instante y luego se carga [url]
 * a su tamaño original: no depende del tamaño que tuviera el hueco al componerse (p. ej. con el teclado abierto).
 */
@Composable
fun Artwork(url: String?, modifier: Modifier = Modifier, placeholderUrl: String? = null, px: Int = 0) {
    val context = LocalPlatformContext.current
    // Sin conexión no llega la grande: queda la que ya se estaba viendo (en una descargada, su archivo).
    var failed by remember(url) { mutableStateOf(false) }
    AsyncImage(
        onError = { failed = true },
        model = if (placeholderUrl == null) url else remember(url, placeholderUrl, px, failed) {
            ImageRequest.Builder(context)
                .data(if (failed) placeholderUrl else url)
                .size(px)
                .scale(Scale.FILL)
                .placeholderMemoryCacheKey(placeholderUrl)
                .transformations(CropBars)
                .build()
        },
        contentDescription = null, // decorativa: el título de la canción ya está al lado
        contentScale = ContentScale.Crop,
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}

@Composable
fun playsLabel(count: Int): String = pluralStringResource(R.plurals.plays, count, formatCount(count.toLong()))

@Preview(name = "Oscuro")
@Composable
private fun SongItemPreview() {
    val kinds = SongKinds(mutableStateOf(setOf("v")), mutableStateOf(listOf("", "v").associateWith { SongStats(412_000_000, 2_100_000) }))
    LiroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            CompositionLocalProvider(LocalSongKinds provides kinds) { Column {
                SongItem(Song("", "Ojitos lindos", "Bad Bunny & Bomba Estéreo", 258, viewCount = 412_000_000), {})
                SongItem(Song("v", "Ojitos lindos (Video oficial)", "Bad Bunny", 258, viewCount = 412_000_000), {})
                // Sin sitio: la línea de datos se encoge entera.
                SongItem(Song("v", "Ojitos lindos", "Bad Bunny", 258, viewCount = 412_000_000), {}, Modifier.width(230.dp))
                SongItemPlaceholder({ 1f })
            } }
        }
    }
}
