package com.liro.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.model.Song
import com.liro.ui.theme.LiroTheme

/**
 * El detalle de la canción en pequeño, flotando sobre la barra de navegación: portada, ondas y los mismos controles,
 * en el mismo orden. Tocar portada o título vuelve al detalle; la X para la música.
 * [hasPrevious]/[hasNext]/[canAutoNext] siguen a la lista de la búsqueda: sin lista, no hay a dónde ir.
 */
@Composable
fun MiniPlayer(
    song: Song,
    isPlaying: Boolean,
    isLoading: Boolean,
    playEnabled: Boolean,
    levels: List<Float>,
    positionMs: Long,
    durationMs: Long,
    repeat: Boolean,
    autoNext: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    canAutoNext: Boolean,
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleAutoNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Un tono por encima de la barra (surfaceContainer): se lee como una capa flotante sin necesitar sombra.
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp),
    ) {
        Column(Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClickLabel = stringResource(R.string.player_expand), role = Role.Button, onClick = onExpand),
                ) {
                    Artwork(
                        url = song.thumbnailUrl,
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(6.dp))
                        Waveform(levels, isPlaying, height = 20.dp, gap = 2.dp)
                    }
                }
                IconButton(onClick = onClose) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.player_close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Progress(positionMs, durationMs, onSeek, Modifier.padding(end = 8.dp), compact = true)
            Row(
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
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
        }
    }
}

@Preview(name = "Oscuro")
@Composable
private fun MiniPlayerDarkPreview() = MiniPlayerPreview(darkTheme = true, inList = true)

@Preview(name = "Claro, sin lista")
@Composable
private fun MiniPlayerLightPreview() = MiniPlayerPreview(darkTheme = false, inList = false)

@Composable
private fun MiniPlayerPreview(darkTheme: Boolean, inList: Boolean) {
    LiroTheme(darkTheme = darkTheme) {
        MiniPlayer(
            song = Song("", "De música ligera", "Soda Stereo", 212),
            isPlaying = true,
            isLoading = false,
            playEnabled = true,
            levels = List(32) { (1f - it / 40f) * (0.5f + ((it * 37) % 10) / 20f) },
            positionMs = 74_000,
            durationMs = 212_000,
            repeat = false,
            autoNext = true,
            hasPrevious = inList,
            hasNext = inList,
            canAutoNext = inList,
            onExpand = {},
            onPlayPause = {},
            onSeek = {},
            onPrevious = {},
            onNext = {},
            onToggleRepeat = {},
            onToggleAutoNext = {},
            onClose = {},
        )
    }
}
