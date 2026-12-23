package com.liro.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LetterboxTest {

    private fun rows(top: Int, bottom: Int, image: Int = 200) = IntArray(180) { if (it < top || it >= 180 - bottom) 10 else image }

    @Test
    fun `sin franjas no se recorta`() = assertEquals(0f, letterbox(rows(0, 0)))

    @Test
    fun `cine 2,39 a 1 dentro de 16 9`() = assertEquals(24f / 180, letterbox(rows(23, 23))!!, 0.001f)

    @Test
    fun `con una sola franja no se sabe`() = assertNull(letterbox(rows(30, 0)))

    @Test
    fun `desiguales - es la imagen, no una franja`() = assertNull(letterbox(rows(40, 20)))

    @Test
    fun `una escena negra no dice nada`() {
        assertNull(letterbox(IntArray(180) { 5 }))
        assertNull(letterbox(rows(80, 80)))
    }
}
