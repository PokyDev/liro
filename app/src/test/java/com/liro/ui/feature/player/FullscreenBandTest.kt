package com.liro.ui.feature.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** En dp: la banda de una pantalla de 640 (592 sin los márgenes), la más estrecha. */
class FullscreenBandTest {

    private val width = 592
    private val buttons = 264

    private fun slots(lyrics: Float) = bandSlots(width, buttons, gap = 8, actions = 144, lyrics = lyrics)

    @Test
    fun `sin letra, los botones van centrados entre dos lados iguales`() {
        val s = slots(0f)
        assertFalse(s.moved)
        assertEquals(0, s.start)
        assertEquals((width - buttons) / 2, s.buttonsX)
        assertEquals(s.titleWidth, s.actionsWidth)
        assertEquals(s.buttonsX - 8, s.titleWidth)
    }

    @Test
    fun `con la letra, todo cabe en la mitad derecha`() {
        val s = slots(1f)
        assertTrue(s.moved)
        assertEquals(width / 2, s.start)
        assertTrue(s.buttonsX >= s.start && s.buttonsX + buttons <= width)
        assertEquals(s.start, s.titleX)
        assertEquals(width, s.titleX + s.titleWidth + s.actionsWidth)
    }

    @Test
    fun `al aparecer arriba, el título ya está en su sitio final`() {
        assertEquals(slots(1f).titleX, slots(0.5f).titleX)
        assertEquals(slots(1f).titleWidth, slots(0.5f).titleWidth)
    }
}
