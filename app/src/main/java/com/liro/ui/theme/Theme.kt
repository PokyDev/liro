package com.liro.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

// Se definen todos los roles para que no se cuele ningún color por defecto de Material (morados).
private val DarkColorScheme = darkColorScheme(
    primary = Mint,
    onPrimary = Charcoal,
    primaryContainer = Mint,
    onPrimaryContainer = Charcoal,
    inversePrimary = MintDark,
    secondary = Slate,
    onSecondary = Charcoal,
    secondaryContainer = Mint,
    onSecondaryContainer = Charcoal,
    tertiary = Mint, // acento legible sobre el fondo del tema: la luz del foco de la barra
    onTertiary = Charcoal,
    tertiaryContainer = CharcoalHigh,
    onTertiaryContainer = OffWhite,
    background = Charcoal,
    onBackground = OffWhite,
    surface = Charcoal,
    onSurface = OffWhite,
    surfaceVariant = CharcoalContainer,
    onSurfaceVariant = Slate,
    surfaceTint = Mint,
    inverseSurface = OffWhite,
    inverseOnSurface = Charcoal,
    outline = Slate,
    outlineVariant = CharcoalOutlineVariant,
    surfaceBright = CharcoalHighest,
    surfaceDim = Charcoal,
    surfaceContainerLowest = CharcoalLowest,
    surfaceContainerLow = CharcoalLow,
    surfaceContainer = CharcoalContainer,
    surfaceContainerHigh = CharcoalHigh,
    surfaceContainerHighest = CharcoalHighest,
)

// En claro Mint solo va como relleno (primaryContainer/secondaryContainer) con contenido Charcoal encima.
private val LightColorScheme = lightColorScheme(
    primary = Charcoal,
    onPrimary = White,
    primaryContainer = Mint,
    onPrimaryContainer = Charcoal,
    inversePrimary = Mint,
    secondary = SlateDark,
    onSecondary = White,
    secondaryContainer = Mint,
    onSecondaryContainer = Charcoal,
    tertiary = MintDark, // Mint no se ve sobre claro (1.4:1); su versión oscura sí (≈ 6:1)
    onTertiary = White,
    tertiaryContainer = CloudHigh,
    onTertiaryContainer = Charcoal,
    background = Cloud,
    onBackground = Charcoal,
    surface = Cloud,
    onSurface = Charcoal,
    surfaceVariant = CloudHigh,
    onSurfaceVariant = SlateDark,
    surfaceTint = Charcoal,
    inverseSurface = Charcoal,
    inverseOnSurface = OffWhite,
    outline = Slate,
    outlineVariant = Slate,
    surfaceBright = White,
    surfaceDim = CloudHighest,
    surfaceContainerLowest = White,
    surfaceContainerLow = CloudLow,
    surfaceContainer = CloudContainer,
    surfaceContainerHigh = CloudHigh,
    surfaceContainerHighest = CloudHighest,
)

// Sobre una portada o un video, que pueden ser de cualquier color.
private val ImmersiveColorScheme = DarkColorScheme.copy(onSurfaceVariant = SlateLight)

/** El reproductor a pantalla llena es oscuro en los dos temas; con [immersive] a false, el tema de la app. */
@Composable
fun ImmersiveTheme(immersive: Boolean, content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = if (immersive) ImmersiveColorScheme else MaterialTheme.colorScheme,
    typography = MaterialTheme.typography,
    content = content,
)

/**
 * Sin Dynamic Color: la app se ve igual en todos los dispositivos. Oscuro por defecto hasta que exista el ajuste de tema (DataStore).
 * Cambio de tema: se captura la pantalla con el tema anterior, se aplica el nuevo una sola vez y la captura se desvanece encima.
 * Interpolar el ColorScheme recomponía todo el árbol en cada fotograma (tirones); así el fundido solo redibuja una imagen.
 */
@Composable
fun LiroTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val layer = rememberGraphicsLayer()
    var shownDark by remember { mutableStateOf(darkTheme) }
    var snapshot by remember { mutableStateOf<ImageBitmap?>(null) }
    val fade = remember { Animatable(0f) }
    LaunchedEffect(darkTheme) {
        if (darkTheme == shownDark) return@LaunchedEffect
        snapshot = layer.toImageBitmap() // último fotograma dibujado: aún con el tema anterior
        shownDark = darkTheme
        fade.snapTo(1f)
        fade.animateTo(0f, tween(400))
        snapshot = null
    }
    MaterialTheme(
        colorScheme = if (shownDark) DarkColorScheme else LightColorScheme,
        typography = Typography,
    ) {
        Box(
            Modifier.drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
                snapshot?.let { drawImage(it, alpha = fade.value) }
            },
        ) { content() }
    }
}
