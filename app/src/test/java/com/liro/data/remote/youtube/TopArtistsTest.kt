package com.liro.data.remote.youtube

import com.liro.model.ChartArtist
import org.junit.Assert.assertEquals
import org.junit.Test
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

class TopArtistsTest {

    private fun item(channel: String?, name: String) = StreamInfoItem(0, "u", "t", StreamType.VIDEO_STREAM).apply {
        uploaderUrl = channel
        uploaderName = name
        uploaderAvatars = listOf(Image("https://yt3.ggpht.com/a=s68-c", 68, 68, Image.ResolutionLevel.LOW))
    }

    @Test
    fun `ordena por canciones en el top y en empate gana el que aparece antes`() {
        val items = listOf(
            item("b", "B"), item("a", "Shakira and 2 more"), item("a", "Shakira"), item("c", "C"), item(null, "Sin canal"),
        )
        assertEquals(
            listOf(
                ChartArtist("Shakira", "https://yt3.ggpht.com/a=s240-c"),
                ChartArtist("B", "https://yt3.ggpht.com/a=s240-c"),
            ),
            topArtists(items, limit = 2),
        )
    }

    @Test
    fun `el nombre pierde el resumen de colaboradores`() {
        assertEquals("Bad Bunny", artistName("Bad Bunny y 3 más"))
        assertEquals("Hamza Malik", artistName("Hamza Malik and 2 more"))
        assertEquals("Mores and More", artistName("Mores and More"))
    }
}
