package com.liro.data.remote.youtube

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YoutubeBlockTest {

    private var now = 0L
    private val block = YoutubeBlock { now }

    @Test
    fun `dura un rato desde el ultimo aviso`() {
        assertFalse(block.active)
        block.mark()
        now += YoutubeBlock.PAUSE_MS - 1
        assertTrue(block.active)
        block.mark()
        now += YoutubeBlock.PAUSE_MS - 1
        assertTrue(block.active)
        now += 1
        assertFalse(block.active)
    }

    @Test
    fun `se levanta en cuanto YouTube entrega una cancion`() {
        block.mark()
        block.clear()
        assertFalse(block.active)
    }
}
