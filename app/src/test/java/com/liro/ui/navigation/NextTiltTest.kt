package com.liro.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class NextTiltTest {
    private fun after(vararg degrees: Int) = degrees.fold(Tilt.WAITING, ::nextTilt)

    @Test
    fun `en vertical desde el principio no sale`() = assertEquals(Tilt.WAITING, after(0, 350, 45, 10))

    @Test
    fun `tumbado y de vuelta a vertical sale, por los dos lados`() {
        assertEquals(Tilt.UPRIGHT, after(0, 90, 45, 10))
        assertEquals(Tilt.UPRIGHT, after(0, 270, 315, 350))
    }

    @Test
    fun `plano no cambia nada`() {
        assertEquals(Tilt.WAITING, after(-1))
        assertEquals(Tilt.SIDEWAYS, after(90, -1))
    }

    @Test
    fun `a medio camino o pasando al otro lado sigue tumbado`() {
        assertEquals(Tilt.SIDEWAYS, after(90, 45))
        assertEquals(Tilt.SIDEWAYS, after(90, 0, 270))
        assertEquals(Tilt.SIDEWAYS, after(90, 180))
    }
}
