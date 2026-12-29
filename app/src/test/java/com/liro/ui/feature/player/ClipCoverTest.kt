package com.liro.ui.feature.player

import org.junit.Assert.assertEquals
import org.junit.Test

/** El cuadro mide 100: un 16:9 se coloca a 100 × 56,25 y uno vertical a 56,25 × 100. */
class ClipCoverTest {

    @Test
    fun `16 9 crece hasta llenar el alto`() = assertEquals(100f / 56.25f, clipCover(100f, 56.25f, 0f, 45f, 100f), 0.001f)

    @Test
    fun `con franjas de cine, llena la parte util`() = assertEquals(100f / (56.25f * 0.75f), clipCover(100f, 56.25f, 0.125f, 45f, 100f), 0.001f)

    @Test
    fun `vertical ya llena la pantalla, y crece para el cuadro entero`() {
        assertEquals(1f, clipCover(56.25f, 100f, 0f, 45f, 100f), 0.001f)
        assertEquals(100f / 56.25f, clipCover(56.25f, 100f, 0f, 100f, 100f), 0.001f)
    }

    /** En horizontal (100 × 45) el cuadro mide el ancho de la pantalla y sobresale por arriba y por abajo. */
    @Test
    fun `en pantalla completa llena el ancho y el alto`() {
        assertEquals(1f, clipCover(100f, 56.25f, 0f, 100f, 45f), 0.001f)
        assertEquals(1f, clipCover(100f, 75f, 0f, 100f, 45f), 0.001f) // 4:3
        assertEquals(100f / 56.25f, clipCover(56.25f, 100f, 0f, 100f, 45f), 0.001f) // vertical
        assertEquals(45f / (56.25f * 0.75f), clipCover(100f, 56.25f, 0.125f, 100f, 45f), 0.001f) // con franjas
    }

    @Test
    fun `en pantalla completa sin modo inmersivo cabe entero, sin contar las franjas`() {
        assertEquals(45f / 56.25f, clipFit(100f, 56.25f, 0f, 100f, 45f), 0.001f)
        assertEquals(45f / 100f, clipFit(56.25f, 100f, 0f, 100f, 45f), 0.001f)
        assertEquals(1f, clipFit(100f, 56.25f, 0.125f, 100f, 45f), 0.001f)
    }

    @Test
    fun `la portada llena la pantalla o cabe entera en el hueco`() {
        assertEquals(1f, artworkScale(312f, 400f, 800f, fill = 1f), 0.001f)
        assertEquals(312f / 800f, artworkScale(312f, 400f, 800f, fill = 0f), 0.001f)
        assertEquals(200f / 800f, artworkScale(312f, 200f, 800f, fill = 0f), 0.001f)
    }
}
