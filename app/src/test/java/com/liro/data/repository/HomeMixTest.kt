package com.liro.data.repository

import com.liro.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class HomeMixTest {

    private fun song(id: String, artist: String = "A") = Song("https://music.youtube.com/watch?v=${"${id}_".padEnd(11, '0')}", id, artist, 200)

    private fun List<Song>.titles() = map { it.title }

    @Test
    fun `sameScript quita los otros alfabetos y deja latino, números y emoji`() {
        val songs = listOf(song("Despacito"), song("तेरी बातों में"), song("Dákiti 2 🔥"), song("Song", artist = "아이유"))
        assertEquals(listOf("Despacito", "Dákiti 2 🔥"), sameScript(songs, java.util.Locale("es", "MX")).titles())
        // En ruso también pasa el cirílico.
        assertEquals(listOf("Despacito", "Кино"), sameScript(listOf(song("Despacito"), song("Кино")), java.util.Locale("ru")).titles())
    }

    @Test
    fun `interleave va por turnos, sigue con la que queda y no repite`() {
        val mixed = interleave(listOf(listOf("a", "b", "c", "d"), listOf("x", "b", "y"))) { it }
        assertEquals(listOf("a", "x", "b", "c", "y", "d"), mixed)
    }

    @Test
    fun `para ti intercala hits y recomendadas sin lo ya escuchado y llena el carrusel`() {
        val hits = (1..60).map { song("h$it") }
        val personal = listOf(song("heard")) + (1..30).map { song("p$it") }
        val songs = forYouSongs(hits, personal, Taste(emptyList()), exclude = setOf(song("heard").key), random = Random(1))
        assertEquals(HOME_SONGS, songs.size)
        assertEquals(songs.size, songs.map { it.key }.toSet().size)
        assertTrue(songs.none { it.title == "heard" })
        // Uno y uno: los pares son hits de los 50 primeros y los impares, recomendadas en su orden.
        assertTrue(songs.filterIndexed { i, _ -> i % 2 == 0 }.all { it.title.removePrefix("h").toInt() <= 50 })
        assertEquals((1..10).map { "p$it" }, songs.filterIndexed { i, _ -> i % 2 == 1 }.titles())
    }

    @Test
    fun `sin historial para ti son solo hits`() {
        val songs = forYouSongs((1..60).map { song("h$it") }, emptyList(), Taste(emptyList()), emptySet(), Random(2))
        assertEquals(HOME_SONGS, songs.size)
        assertTrue(songs.all { it.title.startsWith("h") })
    }

    @Test
    fun `tu mix pone tus ultimas escuchas en la primera pagina, intercaladas, y completa con recomendadas`() {
        val recent = listOf(song("r1"), song("r2"), song("r3"))
        val recommended = listOf(song("r2")) + (1..30).map { song("m$it") }
        val songs = listenedSongs(recent, recommended, Taste(emptyList()))
        assertEquals(listOf("r1", "m1", "r2", "m2", "r3", "m3", "m4"), songs.take(7).titles())
        assertEquals(HOME_SONGS, songs.size)
        assertEquals(1, songs.count { it.title == "r2" })
    }
}
