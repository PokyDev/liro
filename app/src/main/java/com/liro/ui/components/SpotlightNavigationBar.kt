package com.liro.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.ui.theme.LiroTheme
import kotlin.math.abs

/**
 * Barra de navegación inferior solo con iconos. Un foco cuelga del borde superior: al cambiar de pestaña
 * se desliza, se balancea como un péndulo (inclinación = velocidad) y enciende el icono que queda debajo.
 */
@Composable
fun SpotlightNavigationBar(
    @DrawableRes icons: List<Int>,
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Posición del foco en "ranuras" (0 = primer icono). El muelle poco amortiguado es el balanceo.
    val spot = remember { Animatable(selectedIndex.toFloat()) }
    LaunchedEffect(selectedIndex) {
        spot.animateTo(selectedIndex.toFloat(), spring(dampingRatio = 0.55f, stiffness = 260f))
    }
    // tertiary = Mint en oscuro, MintDark en claro: la luz y el icono encendido se ven sobre los dos fondos.
    val light = MaterialTheme.colorScheme.tertiary
    val lit = MaterialTheme.colorScheme.tertiary
    val unlit = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier) {
        Row(
            Modifier
                // Sin el inset del teclado: al escribir, el teclado tapa la barra en vez de empujarla hacia arriba.
                .windowInsetsPadding(
                    WindowInsets.navigationBars.union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
                )
                .fillMaxWidth()
                .height(72.dp)
                .drawBehind { drawSpotlight(spot.value, spot.velocity, icons.size, light) }
                .selectableGroup(),
        ) {
            icons.forEachIndexed { index, icon ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = index == selectedIndex,
                            onClick = { onSelect(index) },
                            role = Role.Tab,
                            interactionSource = null,
                            indication = ripple(bounded = false, radius = 28.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    TintedIcon(
                        painter = painterResource(icon),
                        contentDescription = labels[index],
                        // 1 justo bajo el foco, 0 a una ranura o más: el icono se enciende cuando la luz le pasa por encima.
                        tint = { lerp(unlit, lit, 1f - abs(spot.value - index).coerceAtMost(1f)) },
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawSpotlight(position: Float, velocity: Float, count: Int, color: Color) {
    val slot = size.width / count
    val anchor = Offset(slot * (position + 0.5f), 0f)
    // El haz va a la zaga del movimiento y se endereza con el rebote del muelle.
    val tilt = (velocity * 4f).coerceIn(-20f, 20f)
    val floorY = size.height * 0.5f + 17.dp.toPx() // justo bajo el icono
    val topHalf = 6.dp.toPx()
    val bottomHalf = 30.dp.toPx()

    rotate(tilt, pivot = anchor) {
        val beam = Path().apply {
            moveTo(anchor.x - topHalf, 0f)
            lineTo(anchor.x + topHalf, 0f)
            lineTo(anchor.x + bottomHalf, floorY)
            lineTo(anchor.x - bottomHalf, floorY)
            close()
        }
        drawPath(beam, Brush.verticalGradient(listOf(color.copy(alpha = 0.26f), color.copy(alpha = 0.04f)), 0f, floorY))
        // Charco de luz: un círculo aplastado donde el haz toca el "suelo".
        val pool = Offset(anchor.x, floorY)
        val radius = 34.dp.toPx()
        scale(1f, 0.28f, pivot = pool) {
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.4f), Color.Transparent), pool, radius), radius, pool)
        }
    }
    // La lámpara: una pastilla fija en el borde superior, sin rotar.
    val lampWidth = 2 * topHalf + 8.dp.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(anchor.x - lampWidth / 2, 0f),
        size = Size(lampWidth, 3.dp.toPx()),
        cornerRadius = CornerRadius(1.5.dp.toPx()),
    )
}

@Preview(name = "Oscuro")
@Composable
private fun SpotlightNavigationBarDarkPreview() = SpotlightNavigationBarPreview(darkTheme = true)

@Preview(name = "Claro")
@Composable
private fun SpotlightNavigationBarLightPreview() = SpotlightNavigationBarPreview(darkTheme = false)

@Composable
private fun SpotlightNavigationBarPreview(darkTheme: Boolean) {
    var selected by remember { mutableIntStateOf(0) }
    LiroTheme(darkTheme = darkTheme) {
        SpotlightNavigationBar(
            icons = listOf(R.drawable.ic_nav_home, R.drawable.ic_nav_search, R.drawable.ic_nav_library),
            labels = listOf("Inicio", "Buscar", "Biblioteca"),
            selectedIndex = selected,
            onSelect = { selected = it },
        )
    }
}
