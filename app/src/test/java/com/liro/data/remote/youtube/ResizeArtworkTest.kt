package com.liro.data.remote.youtube

import com.liro.model.hdArtwork
import com.liro.model.resizeArtwork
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

    @Test
    fun `en grande se pide la version HD y en una fila la de siempre`() {
        val square = "https://lh3.googleusercontent.com/abc=w544-h544-l90-rj"
        assertEquals("https://lh3.googleusercontent.com/abc=w1600-h1600-l90-rj", hdArtwork(square, 1540))
        assertEquals("https://lh3.googleusercontent.com/abc=w2400-h2400-l90-rj", hdArtwork(square, 3000))
        val video = "https://i.ytimg.com/vi/xyz/hq720.jpg?sqp=abc"
        assertEquals("https://i.ytimg.com/vi/xyz/maxresdefault.jpg", hdArtwork(video, 720))
        assertEquals(video, hdArtwork(video, 112))
        assertEquals("file:/songs/xyz.jpg", hdArtwork("file:/songs/xyz.jpg", 1600))
    }
}
