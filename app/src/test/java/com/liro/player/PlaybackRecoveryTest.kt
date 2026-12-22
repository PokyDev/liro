package com.liro.player

import com.liro.model.PlaybackIssue
import com.liro.model.Song
import com.liro.model.SongUnavailableException
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException

class PlaybackRecoveryTest {

    private fun song(id: String, seconds: Long) = Song("https://music.youtube.com/watch?v=$id", id, "Artista", seconds)

    private val original = "https://music.youtube.com/watch?v=6dIy1rzNDso"

    @Test
    fun `sin la original ni repetidas, y las de duracion parecida primero`() {
        val results = listOf(
            song("6dIy1rzNDso", 210), // la misma subida
            song("aaaaaaaaaaa", 300), // lejos de 210 s
            song("bbbbbbbbbbb", 220),
            Song("https://www.youtube.com/watch?v=bbbbbbbbbbb", "b", "x", 220), // repetida con otra URL
            song("ccccccccccc", 195),
            song("ddddddddddd", 205),
        )
        val picked = pickAlternatives(results, original, 210).map { it.title }
        assertEquals(listOf("bbbbbbbbbbb", "ccccccccccc", "ddddddddddd"), picked)
    }

    @Test
    fun `sin duracion conocida vale cualquiera, en el orden de la busqueda`() {
        val results = listOf(song("aaaaaaaaaaa", 300), song("bbbbbbbbbbb", 100))
        assertEquals(listOf("aaaaaaaaaaa", "bbbbbbbbbbb"), pickAlternatives(results, original, -1).map { it.title })
    }

    @Test
    fun `el motivo se encuentra dentro de la cadena de causas`() {
        val wrapped = IOException("fuente", IOException("resolver", SongUnavailableException(PlaybackIssue.REGION)))
        assertEquals(PlaybackIssue.REGION, playbackIssueOf(wrapped))
        assertEquals(PlaybackIssue.OFFLINE, playbackIssueOf(IOException(UnknownHostException("youtube.com"))))
        assertEquals(PlaybackIssue.UNKNOWN, playbackIssueOf(IllegalStateException("otra cosa")))
    }
}
