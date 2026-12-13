package com.liro.data.repository

import com.liro.data.repository.FolderRepository.Companion.cleanFolderName
import org.junit.Assert.assertEquals
import org.junit.Test

class FolderRepositoryTest {

    @Test
    fun `quita saltos de linea, caracteres de control y espacios repetidos`() {
        assertEquals("Para el bus", cleanFolderName("\n  Para\t\tel\u0000bus"))
        assertEquals("Gym ", cleanFolderName("Gym  ")) // el final se recorta al crear, no mientras se escribe
    }

    @Test
    fun `corta a 40 sin partir un emoji`() {
        assertEquals(40, cleanFolderName("a".repeat(100)).length)
        val cut = cleanFolderName("a".repeat(39) + "🎵")
        assertEquals("a".repeat(39), cut)
    }
}
