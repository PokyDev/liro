package com.liro.data.remote.youtube

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoKindsTest {

    private fun endpoint(id: String, type: String) =
        """{"watchEndpoint":{"videoId":"$id","playlistId":"PL1","index":0,"watchEndpointMusicSupportedConfigs":""" +
            """{"watchEndpointMusicConfig":{"hasPersistentPlaylistPanel":true,"musicVideoType":"$type"}}}}"""

    @Test
    fun `la pista de audio no es video, lo demas si, y solo cuenta lo que se pregunto`() {
        // Cada canción puede traer su contraparte (el clip de la pista de audio), que no se pidió.
        val json = "[" + endpoint("aaaaaaaaaaa", "MUSIC_VIDEO_TYPE_ATV") + "," + endpoint("ccccccccccc", "MUSIC_VIDEO_TYPE_OMV") +
            "," + endpoint("bbb-bbb_bbb", "MUSIC_VIDEO_TYPE_UGC") + "]"
        assertEquals(mapOf("aaaaaaaaaaa" to false, "bbb-bbb_bbb" to true), parseVideoKinds(json, listOf("aaaaaaaaaaa", "bbb-bbb_bbb", "ddddddddddd")))
    }
}
