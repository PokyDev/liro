package com.liro.ui.feature.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipSlideTest {

    private fun changes(moved: Float, velocity: Float = 0f) = slideChanges(moved, velocity, flingVelocity = 800f)

    @Test
    fun `pasado un tercio cambia, antes vuelve`() {
        assertTrue(changes(0.4f))
        assertFalse(changes(0.3f))
    }

    @Test
    fun `un gesto rapido decide por su direccion`() {
        assertTrue(changes(0.05f, velocity = 1_000f))
        assertFalse(changes(0.6f, velocity = -1_000f))
    }

    @Test
    fun `hacia el lado que no tiene nada no cambia`() = assertFalse(changes(0f, velocity = 2_000f))
}
