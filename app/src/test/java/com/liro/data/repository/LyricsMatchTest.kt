package com.liro.data.repository

import com.liro.model.INSTRUMENTAL
import com.liro.model.LyricLine
import com.liro.model.Song
import com.liro.model.indexAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsMatchTest {

    private fun song(title: String, artist: String) = Song("u", title, artist, 200)
    private fun lines(shift: Long = 0) = List(12) { LyricLine(9_500 + it * 4_000L + shift, "Frase número $it") }

    @Test
    fun `reconoce la misma cancion aunque la subida la titule distinto`() {
        assertTrue(sameSong(song("Tití me preguntó", "Bad Bunny"), "Tití Me Preguntó", "Bad Bunny"))
        assertTrue(sameSong(song("Propuesta Indecente (Official Video)", "Romeo Santos"), "Propuesta Indecente", "Romeo Santos"))
        assertTrue(sameSong(song("Lady Gaga, Bruno Mars - Die With A Smile", "LadyGagaVEVO"), "Die With A Smile", "Lady Gaga & Bruno Mars"))
        assertTrue(sameSong(song("Ed Sheeran – Shape of You sub español/inglés", "Fan"), "Shape of You", "Ed Sheeran"))
        assertTrue(sameSong(song("TQG", "Karol G y Shakira"), "TQG", "KAROL G"))
        val withAlbum = song("Bad Bunny - Tití Me Preguntó (Video Oficial) | Un Verano Sin Ti", "Bad Bunny")
        assertTrue(sameSong(withAlbum, "Tití Me Preguntó", "Bad Bunny"))
        val duet = song("Carlos Vives, Sebastián Yatra - Robarte un Beso (Official Video)", "CarlosVivesVEVO")
        assertTrue(sameSong(duet, "Robarte un Beso", "Carlos Vives"))
    }

    @Test
    fun `descarta otra cancion, otro artista y los remix`() {
        assertFalse(sameSong(song("Perfect Strangers", "Ed Sheeran"), "Perfect", "Ed Sheeran"))
        assertFalse(sameSong(song("Ed Sheeran - Perfect Strangers", "Fan"), "Perfect", "Ed Sheeran"))
        assertFalse(sameSong(song("Oye Mi Amor", "Maná"), "Rayando el Sol", "Maná"))
        assertFalse(sameSong(song("Obsesión", "Aventura"), "Obsesión", "Romeo y Julieta"))
        assertFalse(sameSong(song("Provenza (Remix)", "Karol G"), "Provenza", "Karol G"))
    }

    @Test
    fun `en vivo y cover son la cancion pero no la misma version`() {
        val live = song("Numb (Live At NYC)", "Linkin Park")
        assertTrue(sameSong(live, "Numb", "Linkin Park"))
        assertFalse(sameVersion(live.title, "Numb"))
        assertTrue(sameTempo(live.title, "Numb"))
        assertFalse(sameTempo("Blinding Lights (slowed + reverb)", "Blinding Lights"))
        assertFalse(sameVersion("The Weeknd - Blinding Lights (IMY2 Cover)", "Blinding Lights"))
        assertTrue(sameVersion("Hawái (Official Video)", "Hawái"))
    }

    @Test
    fun `lee LRC con tiempos repetidos y lineas rotas`() {
        val parsed = parseLrc("[ar:Alguien]\n[00:10.50] Uno\n[00:20.00][01:00.25]Coro\nsin tiempo\n[00:12.00]\n[00:30.0]\n[00:xx]nada")
        assertEquals(
            listOf(LyricLine(10_500, "Uno"), LyricLine(12_000, INSTRUMENTAL), LyricLine(20_000, "Coro"), LyricLine(30_000, INSTRUMENTAL), LyricLine(60_250, "Coro")),
            parsed,
        )
        assertEquals(parsed, parseLrc(toLrc(parsed)))
    }

    @Test
    fun `de un video largo ignora las copias de la cancion aunque sean mayoria`() {
        val video = lines(shift = 62_800)
        assertEquals(video, pickShifted(listOf(lines(), lines(100), lines(-200), video), lines()))
        assertNull(pickShifted(listOf(lines(), lines(100)), lines()))
    }

    @Test
    fun `reconoce la letra aunque la transcriban distinto`() {
        val song = listOf("Tití me preguntó si tengo muchas novia'", "Muchas novia'", "Hoy tengo a una, mañana otra", "Pero no hay boda", "Me las quiero llevar a todas")
        val video = listOf("Ey, Tití me preguntó si tengo mucha' novia'", "Mucha' novia'", "Hoy tengo a una, mañana otra, ey", "Pero no hay boda", "Me la' quiero llevar a to'as")
        fun timed(texts: List<String>, start: Long) = texts.mapIndexed { i, t -> LyricLine(start + i * 4_000L, t) }
        assertEquals(31_800L, offsetMs(timed(video, 41_460), timed(song, 9_660)))
    }

    @Test
    fun `sin desfase constante no vale`() {
        val cut = lines().mapIndexed { i, l -> l.copy(startMs = l.startMs + if (i < 6) 5_000 else 40_000) }
        assertNull(offsetMs(cut, lines()))
    }

    @Test
    fun `sin referencia todas tienen que coincidir`() {
        assertEquals(lines(), pickAgreed(listOf(lines(), lines(300))))
        assertNull(pickAgreed(listOf(lines(), lines(31_000))))
        assertNull(pickAgreed(emptyList()))
    }

    @Test
    fun `la frase que suena sale siempre de la posicion`() {
        val l = lines()
        assertEquals(-1, l.indexAt(0))
        assertEquals(0, l.indexAt(9_500))
        assertEquals(0, l.indexAt(13_499))
        assertEquals(1, l.indexAt(13_500))
        assertEquals(11, l.indexAt(999_999))
    }
}
