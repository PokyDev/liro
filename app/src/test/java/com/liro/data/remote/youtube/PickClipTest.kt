package com.liro.data.remote.youtube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PickClipTest {

    private fun format(name: String, height: Int, megabytes: Long, codec: String = "avc1.640028") =
        ClipFormat("https://x/videoplayback?id=$name&clen=${megabytes shl 20}", codec, height)

    private fun picked(vararg formats: ClipFormat, vp9: Boolean = true) =
        pickClip(formats.toList(), vp9)?.substringAfter("id=")?.substringBefore("&")

    @Test
    fun `hasta 1080p, el mejor, y a igual calidad el mas ligero`() {
        val formats = arrayOf(format("a", 720, 24), format("b", 1080, 59), format("c", 1080, 25, "vp9"), format("d", 1440, 50, "vp9"))
        assertEquals("c", picked(*formats))
        assertEquals("sin VP9 por hardware, AVC", "b", picked(*formats, vp9 = false))
    }

    @Test
    fun `AV1 no, casi ningun telefono lo decodifica por hardware`() =
        assertEquals("a", picked(format("a", 720, 24), format("b", 1080, 20, "av01.0.08M.08")))

    @Test
    fun `si pesa demasiado baja la calidad, y si todos pesan, el mas ligero`() {
        assertEquals("a", picked(format("a", 720, 50), format("b", 1080, 200)))
        assertEquals("a", picked(format("a", 360, 100), format("b", 720, 200)))
    }

    @Test
    fun `sin AVC ni VP9 vale otro, sin nada null`() {
        assertEquals("d", picked(format("d", 720, 10, "av01")))
        assertNull(picked())
    }
}
