package com.liro.ui.feature.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.abs

/** De la portada (0) al videoclip (1). Lo mueven el dedo y el toggle; se lee solo al dibujar. */
@Stable
class ClipSlide internal constructor(video: Boolean, private val scope: CoroutineScope) {
    private val position = Animatable(if (video) 1f else 0f)
    private val pull = Animatable(0f)
    val value: Float get() = position.value
    /** Sin video que enseñar todavía, la imagen solo cede un poco: parte del ancho, con signo. */
    val tug: Float get() = pull.value

    /** [delta]: parte del ancho, positiva hacia la derecha. */
    internal fun drag(delta: Float, ready: Boolean, video: Boolean) {
        // Sin despachar: cada paso se aplica ya y en orden.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (ready) position.snapTo((position.value - delta).coerceIn(0f, 1f))
            else pull.snapTo((pull.value + delta * TUG_RESISTANCE).coerceIn(if (video) 0f else -MAX_TUG, if (video) MAX_TUG else 0f))
        }
    }

    internal suspend fun moveTo(video: Boolean) = position.animateTo(if (video) 1f else 0f, SPRING)

    internal suspend fun letGo() = pull.animateTo(0f, SPRING)

    private companion object {
        const val TUG_RESISTANCE = 0.3f
        const val MAX_TUG = 0.12f
        val SPRING = spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.001f)
    }
}

@Composable
internal fun rememberClipSlide(video: Boolean): ClipSlide {
    val scope = rememberCoroutineScope()
    val slide = remember { ClipSlide(video, scope) }
    LaunchedEffect(video) { slide.moveTo(video) }
    return slide
}

/** Deslizar a la izquierda trae el video; a la derecha, la portada: el orden del toggle. Con TalkBack se usa el toggle. */
@Composable
internal fun Modifier.clipSlideGesture(
    slide: ClipSlide,
    enabled: Boolean,
    /** Hay video que enseñar al lado; si no, la imagen solo cede y al soltar se pide. */
    ready: Boolean,
    video: Boolean,
    width: () -> Float,
    onSelect: (Boolean) -> Boolean,
): Modifier {
    val flingVelocity = with(LocalDensity.current) { FLING_VELOCITY.toPx() }
    return draggable(
        state = rememberDraggableState { slide.drag(it / width().coerceAtLeast(1f), ready, video) },
        orientation = Orientation.Horizontal,
        enabled = enabled,
        onDragStopped = { velocity ->
            // Lo recorrido hacia el otro lado, de 0 a 1.
            val moved = if (ready) abs(slide.value - if (video) 1f else 0f) else abs(slide.tug) / TUG_TO_SELECT * SLIDE_THRESHOLD
            val change = slideChanges(moved, if (video) velocity else -velocity, flingVelocity)
            val accepted = change && onSelect(!video)
            launch { slide.letGo() }
            slide.moveTo(video != accepted)
        },
    )
}

/** [velocity]: hacia el otro lado, positiva. Un gesto rápido de vuelta cancela aunque se haya pasado el umbral. */
internal fun slideChanges(moved: Float, velocity: Float, flingVelocity: Float): Boolean =
    moved > 0f && (velocity > flingVelocity || (moved > SLIDE_THRESHOLD && velocity > -flingVelocity))

private const val SLIDE_THRESHOLD = 1f / 3f
/** Cediendo, lo que basta para pedir el video. */
private const val TUG_TO_SELECT = 0.06f
private val FLING_VELOCITY = 400.dp
