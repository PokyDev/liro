package com.liro.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackClockTest {

    @Test
    fun `suma lo que ha pasado desde la ultima lectura`() = assertEquals(280L, staleness(280))

    @Test
    fun `una lectura de antes de la pausa no cuenta`() {
        assertEquals(0L, staleness(45_000))
        assertEquals(0L, staleness(-5))
    }
}
