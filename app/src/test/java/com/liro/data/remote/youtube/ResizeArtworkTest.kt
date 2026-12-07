package com.liro.data.remote.youtube

import org.junit.Assert.assertEquals
import org.junit.Test

class ResizeArtworkTest {

    @Test
    fun `cambia el tamaño de una portada de YouTube Music`() {
        assertEquals(
            "https://lh3.googleusercontent.com/abc=w226-h226-l90-rj",
            resizeArtwork("https://lh3.googleusercontent.com/abc=w120-h120-l90-rj", 226),
        )
    }

    @Test
    fun `otras URLs pasan tal cual`() {
        val url = "https://i.ytimg.com/vi/xyz/hqdefault.jpg"
        assertEquals(url, resizeArtwork(url, 544))
    }
}
