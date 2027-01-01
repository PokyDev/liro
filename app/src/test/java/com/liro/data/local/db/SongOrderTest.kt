package com.liro.data.local.db

import com.liro.data.local.db.dao.SongPosition
import com.liro.data.local.db.dao.reorderedPositions
import org.junit.Assert.assertEquals
import org.junit.Test

class SongOrderTest {

    private val current = listOf(SongPosition("a", 10), SongPosition("other", 15), SongPosition("b", 20), SongPosition("c", 30))

    @Test
    fun `se reparten los mismos sitios y las de otra carpeta no cambian`() {
        assertEquals(
            listOf(SongPosition("c", 10), SongPosition("a", 20), SongPosition("b", 30)),
            reorderedPositions(current, listOf("c", "a", "b")),
        )
    }

    @Test
    fun `solo cambia lo que se mueve y lo que ya no existe se ignora`() {
        assertEquals(
            listOf(SongPosition("c", 20), SongPosition("b", 30)),
            reorderedPositions(current, listOf("a", "gone", "c", "b")),
        )
    }

    @Test
    fun `dos en el mismo sitio se separan`() {
        val tied = listOf(SongPosition("a", 5), SongPosition("b", 5))
        assertEquals(listOf(SongPosition("a", 6)), reorderedPositions(tied, listOf("b", "a")))
    }
}
