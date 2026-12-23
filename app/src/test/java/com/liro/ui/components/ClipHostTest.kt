package com.liro.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class ClipHostTest {

    @Test
    fun `con el detalle abierto, en el reproductor y en la portada a todo el ancho`() {
        for (mix in listOf(0f, 1f, 1.5f)) assertEquals(ClipHost.DETAIL, clipHostOf(open = 1f, mix = mix))
    }

    @Test
    fun `con la lista del mix, en el mini-player de arriba`() = assertEquals(ClipHost.DETAIL_MINI, clipHostOf(open = 1f, mix = 2f))

    @Test
    fun `minimizado, en la barra aunque la lista del mix siga subida`() {
        for (mix in listOf(0f, 2f)) assertEquals(ClipHost.MINI, clipHostOf(open = 0f, mix = mix))
    }
}
