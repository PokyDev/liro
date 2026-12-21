package com.liro.data.repository

import com.liro.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

/** El corazón cuenta como gusto aunque la canción no se haya escuchado. */
class HeartTasteTest {

    private fun song(id: String, artist: String = "A") = Song("https://music.youtube.com/watch?v=${id.padEnd(11, '0')}", id, artist, 200)

    @Test
    fun `una favorita sin escuchas gana puesto en el mix y entra como favorita`() {
        val remote = (1..10).map { song("r$it") } + song("heart", artist = "B")
        val mix = buildMix(song("seed"), emptyList(), remote, Taste(emptyList(), hearted = listOf(song("heart", artist = "B"))), injectFavorites = false)
        // índice 10 - (6 de corazón + 2 de su artista, tope 6) = 4; empata con r5, que YouTube puso antes
        assertEquals("heart", mix.drop(1)[5].title)
    }

    @Test
    fun `sin historial las favoritas son las del corazon, antes que las escuchadas`() {
        val taste = Taste(listOf(song("played") to 3, song("heart") to 2), hearted = listOf(song("heart"), song("new")))
        assertEquals(listOf("heart", "new", "played"), taste.favorites.map { it.title })
        assertEquals(listOf("new"), Taste(emptyList(), listOf(song("new"))).favorites.map { it.title })
    }

    @Test
    fun `los artistas de las favoritas cuentan para Comunidad`() {
        val artists = favoriteArtists(listOf(song("p", artist = "Juanes") to 3), 2, hearted = listOf(song("h1", "Karol G"), song("h2", "karol g")))
        assertEquals(listOf("Karol G" to 4, "Juanes" to 3), artists.map { it.name to it.plays })
    }
}
