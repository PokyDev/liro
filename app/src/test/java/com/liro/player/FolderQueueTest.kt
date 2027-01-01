package com.liro.player

import org.junit.Assert.assertEquals
import org.junit.Test

class FolderQueueTest {

    private val info = QueueInfo(QueueSource(QueueSource.Kind.LIBRARY), localCount = 3)
    private val withMix = info.copy(seedTitle = "C", seedUrl = "c")

    private fun sync(queue: String, index: Int, info: QueueInfo, songs: String): FolderSync<String> =
        folderSync(queue.map { it.toString() }, index, info, songs.map { it.toString() }) { it }

    private fun result(before: String, after: String, keepMix: Boolean) =
        FolderSync(before.map { it.toString() }, after.map { it.toString() }, keepMix)

    @Test
    fun `la que suena se queda y cambia lo que la rodea`() {
        assertEquals(result("c", "a", keepMix = false), sync("abc", 1, info, "cba"))
    }

    @Test
    fun `mover la que suena cambia lo que va antes y despues`() {
        assertEquals(result("bc", "", keepMix = false), sync("abc", 0, info, "bca"))
    }

    @Test
    fun `borrada la que suena, conserva su puesto`() {
        assertEquals(result("a", "c", keepMix = false), sync("abc", 1, info, "ac"))
    }

    @Test
    fun `borrada la ultima mientras suena, su mix sigue`() {
        assertEquals(result("ab", "", keepMix = true), sync("abcxy", 2, withMix, "ab"))
    }

    @Test
    fun `el mix se queda solo si su semilla sigue siendo la ultima`() {
        assertEquals(result("ba", "", keepMix = true), sync("abcxy", 2, withMix, "bac"))
        assertEquals(result("a", "b", keepMix = false), sync("abcxy", 2, withMix, "acb"))
        assertEquals(result("ab", "d", keepMix = false), sync("abcxy", 2, withMix, "abcd"))
    }

    @Test
    fun `sonando el mix solo cambia la parte descargada, aunque la cancion tambien este en ella`() {
        assertEquals(result("cabx", "", keepMix = true), sync("abcxy", 3, withMix, "cabx"))
    }
}
