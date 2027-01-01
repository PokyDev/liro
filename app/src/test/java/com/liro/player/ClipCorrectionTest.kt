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

    @Test
    fun `adelantado espera a la musica, salvo que esta saltara hacia atras`() {
        assertEquals(true, clipWaits(800))
        assertEquals(false, clipWaits(0))
        assertEquals(false, clipWaits(-100))
        assertEquals(false, clipWaits(60_000))
    }

    @Test
    fun `el adelanto cubre lo que tardo el ultimo salto y baja poco a poco`() {
        assertEquals(1_650, nextLead(1_000, tookMs = 1_400))
        assertEquals(1_350, nextLead(1_500, tookMs = 300))
        assertEquals(1_200, nextLead(1_200, tookMs = 300))
        assertEquals(3_000, nextLead(1_000, tookMs = 9_000))
    }
}
