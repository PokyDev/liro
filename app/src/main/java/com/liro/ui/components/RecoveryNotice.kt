package com.liro.ui.components

import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.model.PlaybackIssue
import com.liro.model.RETRY_DELAY_MS
import com.liro.model.RecoveryStep
import kotlin.math.ceil

@StringRes
fun PlaybackIssue?.titleRes(): Int = when (this) {
    PlaybackIssue.UNAVAILABLE -> R.string.issue_unavailable
    PlaybackIssue.REGION -> R.string.issue_region
    PlaybackIssue.PREMIUM -> R.string.issue_premium
    PlaybackIssue.AGE -> R.string.issue_age
    PlaybackIssue.PRIVATE -> R.string.issue_private
    PlaybackIssue.BLOCKED -> R.string.issue_blocked
    PlaybackIssue.OFFLINE -> R.string.issue_offline
    PlaybackIssue.UNKNOWN, null -> R.string.issue_unknown
}

@StringRes
private fun PlaybackIssue?.detailRes(): Int = when (this) {
    PlaybackIssue.UNAVAILABLE -> R.string.issue_unavailable_detail
    PlaybackIssue.REGION -> R.string.issue_region_detail
    PlaybackIssue.PREMIUM -> R.string.issue_premium_detail
    PlaybackIssue.AGE -> R.string.issue_age_detail
    PlaybackIssue.PRIVATE -> R.string.issue_private_detail
    PlaybackIssue.BLOCKED -> R.string.issue_blocked_detail
    PlaybackIssue.OFFLINE -> R.string.issue_offline_detail
    PlaybackIssue.UNKNOWN, null -> R.string.issue_unknown_detail
}

/**
 * Aviso del detalle en el sitio de las ondas y la barra: el motivo, qué significa y lo que hace el reproductor (cuenta
 * atrás, reintento, otra versión). Parada sin siguiente ([RecoveryStep.FAILED] o sin paso), el botón Reintentar.
 */
@Composable
fun PlaybackIssueNotice(issue: PlaybackIssue?, step: RecoveryStep?, retryAt: Long, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(
            text = stringResource(issue.titleRes()),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(issue.detailRes()),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        if (step == null || step == RecoveryStep.FAILED) {
            FilledTonalButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
        } else {
            RecoveryLine(step, retryAt)
        }
    }
}

/**
 * La línea de la recuperación con su estado: en la cuenta atrás se vacía en 3 s ("Esperando 3 s para reintentar");
 * reintentando o buscando otra versión, se mueve sin fin. [inline] (mini-player): el texto a la derecha de la línea.
 * Sin [showLabel] (mini-player minimizado, sin ancho para el texto) queda la línea sola; TalkBack sigue leyendo el estado.
 */
@Composable
fun RecoveryLine(
    step: RecoveryStep,
    retryAt: Long,
    modifier: Modifier = Modifier,
    inline: Boolean = false,
    showLabel: Boolean = true,
) {
    val remaining = rememberRemaining(retryAt, RETRY_DELAY_MS)
    val seconds by remember(retryAt) { derivedStateOf { ceil(remaining.floatValue * RETRY_DELAY_MS / 1000f).toInt() } }
    val label = when (step) {
        RecoveryStep.WAITING -> stringResource(R.string.player_retry_countdown, seconds)
        RecoveryStep.RETRYING -> stringResource(R.string.player_retrying)
        RecoveryStep.ALTERNATIVE -> stringResource(R.string.player_searching_alternative)
        RecoveryStep.FAILED -> ""
    }
    val line = @Composable { lineModifier: Modifier ->
        if (step == RecoveryStep.WAITING) {
            CountdownBar({ remaining.floatValue }, lineModifier)
        } else {
            LinearProgressIndicator(
                color = MaterialTheme.colorScheme.primaryContainer,
                trackColor = MaterialTheme.colorScheme.outlineVariant,
                modifier = lineModifier.height(LINE_HEIGHT).clip(CircleShape),
            )
        }
    }
    val text = @Composable {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    // TalkBack lee el estado, no cada segundo de la cuenta.
    val description = if (step == RecoveryStep.WAITING) stringResource(R.string.player_retry_countdown, 3) else label
    val semantics = Modifier.clearAndSetSemantics { contentDescription = description }
    when {
        !showLabel -> line(modifier.fillMaxWidth().then(semantics))
        inline -> Row(modifier.fillMaxWidth().then(semantics), verticalAlignment = Alignment.CenterVertically) {
            line(Modifier.weight(1f))
            Spacer(Modifier.width(10.dp))
            text()
        }
        else -> Column(modifier.fillMaxWidth().then(semantics), horizontalAlignment = Alignment.CenterHorizontally) {
            line(Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            text()
        }
    }
}

/** Píldora "Suena otra versión": la original no se pudo reproducir y suena otra subida del mismo tema. */
@Composable
fun AlternativeBadge(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.player_alternative_description)
    // Sin Surface: estira su contenido a la altura disponible y la fila de estadísticas le quitaba sitio a la portada.
    Text(
        text = stringResource(R.string.player_alternative),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.tertiary,
        maxLines = 1,
        modifier = modifier
            .clearAndSetSemantics { contentDescription = description }
            .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 2.dp),
    )
}

/** Lo que queda (1 → 0) hasta [until]. Es información, no adorno: avanza con el reloj aunque el sistema no tenga animaciones. */
@Composable
internal fun rememberRemaining(until: Long, totalMs: Long): FloatState {
    fun fraction() = ((until - SystemClock.elapsedRealtime()).toFloat() / totalMs).coerceIn(0f, 1f)
    val remaining = remember(until) { mutableFloatStateOf(fraction()) }
    LaunchedEffect(until) {
        while (remaining.floatValue > 0f) withFrameMillis { remaining.floatValue = fraction() }
    }
    return remaining
}

/** La línea que se vacía. [remaining] se lee al dibujar: cada frame solo vuelve a pintarla. */
@Composable
internal fun CountdownBar(remaining: () -> Float, modifier: Modifier = Modifier) {
    val fill = MaterialTheme.colorScheme.primaryContainer // Mint como relleno, igual que la barra de progreso
    val track = MaterialTheme.colorScheme.outlineVariant
    Spacer(
        modifier.height(LINE_HEIGHT).clip(CircleShape).drawBehind {
            drawRect(track)
            drawRoundRect(fill, size = Size(size.width * remaining(), size.height), cornerRadius = CornerRadius(size.height / 2))
        },
    )
}

private val LINE_HEIGHT = 4.dp
