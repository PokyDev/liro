package com.liro.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayCounterTest {

    @Test
    fun `30 s seguidos cuentan una sola vez`() {
        val c = PlayCounter()
        c.onPlaying(0)
        assertFalse(c.tryCount(29_999))
        assertTrue(c.tryCount(30_000))
        assertFalse(c.tryCount(60_000))
    }

    @Test
    fun `las pausas no suman`() {
        val c = PlayCounter()
        c.onPlaying(0)
        c.onPaused(20_000)
        assertEquals(10_000, c.remainingMs(500_000))
        c.onPlaying(500_000)
        assertFalse(c.tryCount(509_999))
        assertTrue(c.tryCount(510_000))
    }

    @Test
    fun `otra canción o repetir empieza de cero`() {
        val c = PlayCounter()
        c.onPlaying(0)
        assertTrue(c.tryCount(30_000))
        c.reset(now = 40_000, isPlaying = true)
        assertEquals(30_000, c.remainingMs(40_000))
        assertTrue(c.tryCount(70_000))
    }
}
