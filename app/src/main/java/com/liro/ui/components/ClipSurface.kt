package com.liro.ui.components

import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView

/** Los sitios donde se puede ver el videoclip. Hay un solo reproductor: pinta en uno a la vez. */
enum class ClipHost { DETAIL, DETAIL_MINI, MINI }

/**
 * Dónde se ve ahora. [open]: 0 mini-player, 1 detalle; [mix]: 0 reproductor, 1 portada, 2 lista del mix. Cambia a mitad de
 * cada fundido cruzado; el sitio que se deja conserva su último fotograma mientras se va.
 */
internal fun clipHostOf(open: Float, mix: Float): ClipHost = when {
    open <= 0.15f -> ClipHost.MINI
    mix > 1.55f -> ClipHost.DETAIL_MINI
    else -> ClipHost.DETAIL
}

/**
 * Donde se pinta el videoclip: pide la imagen al pasar a [active]. TextureView y no SurfaceView: sigue la escala, el recorte
 * y el fundido de la capa.
 */
@Composable
fun ClipSurface(
    active: () -> Boolean,
    onAttach: (TextureView) -> Unit,
    onDetach: (TextureView) -> Unit,
    modifier: Modifier = Modifier,
    /** Viéndolo no se apaga la pantalla; solo mientras está activo. */
    keepScreenOn: Boolean = false,
) {
    val context = LocalContext.current
    val view = remember { TextureView(context) }
    val isActive by rememberUpdatedState(active)
    LaunchedEffect(view, keepScreenOn) {
        snapshotFlow { isActive() }.collect {
            if (it) onAttach(view)
            view.keepScreenOn = it && keepScreenOn
        }
    }
    AndroidView(factory = { view }, onRelease = onDetach, modifier = modifier)
}
