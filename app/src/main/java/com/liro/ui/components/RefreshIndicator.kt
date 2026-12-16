package com.liro.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.liro.R

/**
 * Deslizar hacia abajo: un círculo con la flor de Liro baja con el dedo, girando con lo que se tira, y un arco la rodea
 * hasta completarse en el umbral. Mientras actualiza, la flor gira sola y el arco da vueltas (sin animaciones del
 * sistema, quieto y completo).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefreshIndicator(state: PullToRefreshState, refreshing: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val spin: () -> Float = if (refreshing && !rememberAnimationsOff()) {
        val transition = rememberInfiniteTransition(label = "refreshSpin")
        val value = transition.animateFloat(0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "refreshSpinValue")
        value::value
    } else {
        { 0f }
    }
    val description = stringResource(R.string.refreshing)
    Box(
        modifier
            .graphicsLayer {
                val fraction = if (refreshing) 1f else state.distanceFraction
                translationY = fraction.coerceAtMost(1.2f) * 72.dp.toPx() - size.height
                alpha = fraction.coerceIn(0f, 1f)
            }
            .size(40.dp)
            .shadow(3.dp, CircleShape)
            .background(colors.surfaceContainerHigh, CircleShape)
            .drawBehind {
                val sweep = if (refreshing) 270f else 360f * state.distanceFraction.coerceIn(0f, 1f)
                val inset = 3.dp.toPx()
                drawArc(
                    color = colors.tertiary,
                    startAngle = -90f + if (refreshing) spin() else 0f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - inset * 2, size.height - inset * 2),
                    style = Stroke(2.dp.toPx(), cap = StrokeCap.Round),
                )
            }
            .semantics { if (refreshing) contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(R.drawable.ic_notification),
            contentDescription = null,
            tint = colors.tertiary,
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer { rotationZ = if (refreshing) spin() else state.distanceFraction * 180f },
        )
    }
}

