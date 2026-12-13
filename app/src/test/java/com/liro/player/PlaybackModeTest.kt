package com.liro.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackModeTest {

    @Test
    fun `con cola el botón recorre los tres modos`() {
        assertEquals(PlaybackMode.REPEAT, PlaybackMode.ONCE.next(hasQueue = true))
        assertEquals(PlaybackMode.AUTO_NEXT, PlaybackMode.REPEAT.next(hasQueue = true))
        assertEquals(PlaybackMode.ONCE, PlaybackMode.AUTO_NEXT.next(hasQueue = true))
    }

    @Test
    fun `sin cola se salta el avance automático`() {
        assertEquals(PlaybackMode.REPEAT, PlaybackMode.ONCE.next(hasQueue = false))
        assertEquals(PlaybackMode.ONCE, PlaybackMode.REPEAT.next(hasQueue = false))
        assertEquals(PlaybackMode.ONCE, PlaybackMode.AUTO_NEXT.next(hasQueue = false))
    }

    @Test
    fun `con Avanzar siempre el botón alterna Repetir y Avance, con o sin cola`() {
        for (hasQueue in listOf(true, false)) {
            assertEquals(PlaybackMode.AUTO_NEXT, PlaybackMode.REPEAT.next(hasQueue, locked = true))
            assertEquals(PlaybackMode.REPEAT, PlaybackMode.AUTO_NEXT.next(hasQueue, locked = true))
        }
    }
}
