package com.liro.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Como `Icon`, pero el color se lee al dibujar: si lo mueve una animación, cada frame solo redibuja,
 * sin recomponer (con `Icon(tint = …)` animado, la pantalla se recomponía en cada frame y daba tirones).
 */
@Composable
fun TintedIcon(painter: Painter, contentDescription: String?, tint: () -> Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(24.dp)
            .semantics {
                if (contentDescription != null) {
                    this.contentDescription = contentDescription
                    role = Role.Image
                }
            }
            .drawBehind { with(painter) { draw(size, colorFilter = ColorFilter.tint(tint())) } },
    )
}
