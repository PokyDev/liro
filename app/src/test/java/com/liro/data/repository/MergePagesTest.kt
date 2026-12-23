package com.liro.data.repository

import com.liro.model.Song
import com.liro.model.SongPage
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class MergePagesTest {

    private fun songs(vararg urls: String) = urls.map { Song(it, it, "Artista", 200) }

    @Test
    fun `intercala sin repetidas y sigue con la fuente que queda hasta que se acaban`() = runTest {
        val music: suspend () -> SongPage = { SongPage(songs("m1", "x", "m2"), next = null) }
        val video: suspend () -> SongPage = { SongPage(songs("v1", "x")) { SongPage(songs("v2"), next = null) } }

        val first = mergePages(listOf(music, video))
        assertEquals(listOf("m1", "v1", "x", "m2"), first.songs.map { it.url })
        val second = first.next!!()
        assertEquals(listOf("v2"), second.songs.map { it.url })
        assertEquals(null, second.next)
    }
}
