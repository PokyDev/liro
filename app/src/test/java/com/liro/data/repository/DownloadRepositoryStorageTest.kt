package com.liro.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DownloadRepositoryStorageTest {

    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun `crea la carpeta que falta y la da vacia`() {
        val dir = File(tmp.root, "songs")
        val storage = DownloadRepository.storageOf(dir)
        assertTrue(dir.isDirectory)
        assertEquals(dir.absolutePath, storage.path)
        assertEquals(0L, storage.songsBytes)
    }

    @Test
    fun `suma lo que ocupan sus archivos y lee el espacio del volumen`() {
        val dir = tmp.newFolder("songs")
        File(dir, "a.audio").writeBytes(ByteArray(300))
        File(dir, "a.jpg").writeBytes(ByteArray(20))
        val storage = DownloadRepository.storageOf(dir)
        assertEquals(320L, storage.songsBytes)
        assertTrue(storage.totalBytes > 0)
        assertTrue(storage.freeBytes in 0..storage.totalBytes)
    }
}
