package com.liro.player

import org.junit.Assert.assertEquals
import org.junit.Test

class ClipCorrectionTest {

    @Test
    fun `a tiempo no se toca`() = assertEquals(ClipCorrection(), clipCorrection(30, playing = true))

    @Test
    fun `un desfase corto se recupera con la velocidad`() {
        assertEquals(ClipCorrection(speed = 1.05f), clipCorrection(120, playing = true)) // la música va por delante
        assertEquals(ClipCorrection(speed = 0.95f), clipCorrection(-120, playing = true))
    }

    @Test
    fun `uno largo, o en pausa, salta`() {
        assertEquals(ClipCorrection(seek = true), clipCorrection(-5_000, playing = true))
        assertEquals(ClipCorrection(seek = true), clipCorrection(120, playing = false))
    }
}
