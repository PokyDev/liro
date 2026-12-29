package com.liro.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.ui.feature.player.ClipButtonState
import com.liro.ui.theme.LiroTheme

private val ClipToggleWidth = 104.dp

/**
 * Audio o video: dos segmentos y una píldora Mint bajo el activo. Al cambiar, el borde que va delante llega antes que el de
 * atrás: la píldora se estira al deslizarse y se recoge al llegar. Mientras baja el clip, un anillo con lo descargado
 * rodea el icono de video; sin red o con el aviso de error, ese icono se atenúa. En canciones sin clip no aparece.
 */
@Composable
fun ClipToggle(
    state: ClipButtonState,
    video: Boolean,
    /** 0–1, o null si no se sabe. Lambda: cambia varias veces por segundo. */
    progress: () -> Float?,
    onSelect: (video: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    // El último estado visible: al irse se desvanece tal como estaba.
    var shown by remember { mutableStateOf(state) }
    if (state != ClipButtonState.HIDDEN) shown = state
    AnimatedVisibility(state != ClipButtonState.HIDDEN, modifier, enter = fadeIn(tween(COLOR_MS)), exit = fadeOut(tween(COLOR_MS))) {
        val colors = MaterialTheme.colorScheme
        val blocked = shown == ClipButtonState.BLOCKED
        val target = if (video) 1f else 0f
        val lead = spring<Float>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)
        val trail = spring<Float>(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow)
        val left by animateFloatAsState(target, if (video) trail else lead, label = "clipPillLeft")
        val right by animateFloatAsState(target, if (video) lead else trail, label = "clipPillRight")
        val pill by animateColorAsState(
            if (video && blocked) colors.surfaceContainerHighest else colors.primaryContainer, tween(COLOR_MS), label = "clipPill",
        )
        val track = colors.surfaceContainerHigh
        Row(
            Modifier
                .size(ClipToggleWidth, 48.dp) // 48 dp de alto táctil; la pista se dibuja de 40
                .selectableGroup()
                .drawBehind {
                    val inset = 4.dp.toPx()
                    drawRoundRect(track, Offset(0f, inset), Size(size.width, size.height - inset * 2), CornerRadius(size.height / 2))
                    val gap = PILL_GAP.toPx()
                    val segment = (size.width - gap * 2) / 2
                    val start = gap + segment * left
                    val end = gap + segment * (right + 1f)
                    val height = size.height - (inset + gap) * 2
                    drawRoundRect(pill, Offset(start, inset + gap), Size(end - start, height), CornerRadius(height / 2))
                }
                .padding(horizontal = PILL_GAP),
        ) {
            // Volver a audio se puede también mientras baja el clip.
            Segment(R.drawable.ic_music, stringResource(R.string.clip_audio), !video, enabled = !blocked, onClick = { onSelect(false) })
            Segment(
                icon = R.drawable.ic_video,
                label = stringResource(R.string.clip_video),
                selected = video,
                enabled = shown == ClipButtonState.AVAILABLE,
                dimmed = blocked,
                status = when (shown) {
                    ClipButtonState.LOADING -> stringResource(R.string.clip_loading)
                    ClipButtonState.BLOCKED -> stringResource(R.string.clip_blocked)
                    else -> null
                },
                onClick = { onSelect(true) },
            ) {
                if (shown == ClipButtonState.LOADING) ClipProgress(progress, if (video) colors.onPrimaryContainer else colors.tertiary)
            }
        }
    }
}

@Composable
private fun Segment(
    icon: Int,
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    dimmed: Boolean = false,
    status: String? = null,
    ring: @Composable () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val tint by animateColorAsState(
        when {
            dimmed -> colors.onSurfaceVariant.copy(alpha = 0.5f)
            selected -> colors.onPrimaryContainer
            else -> colors.onSurfaceVariant
        },
        tween(COLOR_MS),
        label = "clipIcon",
    )
    Box(
        Modifier
            .width((ClipToggleWidth - PILL_GAP * 2) / 2)
            .fillMaxHeight()
            .clip(CircleShape)
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = { if (!selected) onClick() })
            .semantics {
                contentDescription = label
                if (status != null) stateDescription = status
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), null, Modifier.size(18.dp), tint = tint)
        ring()
    }
}

@Composable
private fun ClipProgress(progress: () -> Float?, color: Color) {
    // El estado ya lo dice el segmento.
    val modifier = Modifier.size(30.dp).clearAndSetSemantics {}
    // Lo que se lee aquí solo recompone el anillo.
    if (progress() == null) {
        CircularProgressIndicator(modifier, color, strokeWidth = 2.dp, trackColor = Color.Transparent)
    } else {
        CircularProgressIndicator(
            progress = { progress() ?: 0f },
            modifier = modifier,
            color = color,
            strokeWidth = 2.dp,
            trackColor = color.copy(alpha = 0.2f),
        )
    }
}

private val PILL_GAP = 3.dp
private const val COLOR_MS = 200

@Preview(name = "Oscuro")
@Composable
private fun ClipToggleDarkPreview() = ClipTogglePreview(darkTheme = true)

@Preview(name = "Claro")
@Composable
private fun ClipToggleLightPreview() = ClipTogglePreview(darkTheme = false)

@Composable
private fun ClipTogglePreview(darkTheme: Boolean) = LiroTheme(darkTheme = darkTheme) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Row(Modifier.padding(8.dp)) {
            ClipToggle(ClipButtonState.AVAILABLE, video = false, { null }, {})
            Spacer(Modifier.width(8.dp))
            ClipToggle(ClipButtonState.AVAILABLE, video = true, { null }, {})
            Spacer(Modifier.width(8.dp))
            ClipToggle(ClipButtonState.LOADING, video = false, { 0.6f }, {})
            Spacer(Modifier.width(8.dp))
            ClipToggle(ClipButtonState.BLOCKED, video = true, { null }, {})
        }
    }
}
