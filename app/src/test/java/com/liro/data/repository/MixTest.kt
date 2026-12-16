package com.liro.data.repository

import com.liro.data.remote.youtube.artistName
import com.liro.data.remote.youtube.videoId
import com.liro.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

class MixTest {

    private fun song(id: String, artist: String = "A", host: String = "music.youtube.com") =
        Song("https://$host/watch?v=${id.padEnd(11, '0')}", id, artist, 200)

    private fun List<Song>.titles() = map { it.title }

    @Test
    fun `semilla primero, luego la carpeta y luego el mix, sin repetidas entre dominios`() {
        val mix = buildMix(
            seed = song("seed"),
            local = listOf(song("f1"), song("seed")),
            remote = listOf(song("seed", host = "www.youtube.com"), song("f1", host = "www.youtube.com"), song("r1")),
            taste = Taste(emptyList()),
            injectFavorites = false,
        )
        assertEquals(listOf("seed", "f1", "r1"), mix.titles())
    }

    @Test
    fun `lo que gusta se adelanta como mucho unos puestos y la carpeta va de mas a menos gustada`() {
        val taste = Taste(listOf(song("x", artist = "Fav") to 10, song("l2", artist = "Fav") to 1))
        val remote = (1..10).map { song("r$it") } + song("liked", artist = "Fav")
        val mix = buildMix(song("seed"), listOf(song("l1"), song("l2", artist = "Fav")), remote, taste, injectFavorites = false)
        assertEquals(listOf("seed", "l2", "l1"), mix.take(3).titles())
        // índice 10 - 6 = 4; empata con r5, que YouTube puso antes
        assertEquals("liked", mix.drop(3)[5].title)
    }

    @Test
    fun `entran favoritas solo de artistas que ya estan en el mix`() {
        val taste = Taste(listOf(song("favB", artist = "B") to 5, song("favZ", artist = "Z") to 9, song("once", artist = "B") to 1))
        val remote = (1..8).map { song("r$it", artist = "B") }
        val mix = buildMix(song("seed"), emptyList(), remote, taste, injectFavorites = true)
        assertEquals("favB", mix[4].title)
        assertEquals(listOf("favB"), mix.titles().filter { it.startsWith("fav") || it == "once" })
    }

    @Test
    fun `limpia el nombre del canal y saca el id`() {
        assertEquals("Queen", artistName("Queen Official"))
        assertEquals("Queen", artistName("Queen - Topic"))
        assertEquals("Shakira", artistName("Shakira and 2 more"))
        assertEquals("TiebZllW8As", videoId("https://www.youtube.com/watch?v=TiebZllW8As&list=RD"))
    }

    @Test
    fun `con keepOrder la seccion de Inicio suena en su orden aunque guste mas otra`() {
        val taste = Taste(listOf(song("l3", artist = "Fav") to 9))
        val local = listOf(song("seed"), song("l2"), song("l3", artist = "Fav"))
        val mix = buildMix(song("seed"), local, listOf(song("r1")), taste, injectFavorites = false, keepOrder = true)
        assertEquals(listOf("seed", "l2", "l3", "r1"), mix.titles())
    }
}
