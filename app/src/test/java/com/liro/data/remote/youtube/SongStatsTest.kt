package com.liro.data.remote.youtube

import com.liro.model.SongStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SongStatsTest {

    private fun response(views: String, likes: String) =
        """{"contents":[{},{"videoPrimaryInfoRenderer":{"viewCount":{"videoViewCountRenderer":{"viewCount":{"simpleText":"$views"}}},""" +
            """"videoActions":{"buttonViewModel":{"accessibilityText":"$likes"}}}}]}"""

    @Test
    fun `vistas y likes exactos, tambien por encima de un Int`() {
        assertEquals(
            SongStats(views = 9_224_251_497, likes = 56_921_898),
            parseStats(response("9,224,251,497 views", "like this video along with 56,921,898 other people")),
        )
        assertEquals(SongStats(1, 1), parseStats(response("1 view", "like this video along with 1 other person")))
    }

    @Test
    fun `con los likes ocultos quedan las vistas`() {
        assertEquals(SongStats(views = 922_243, likes = -1), parseStats(response("922,243 views", "I like this")))
    }

    @Test
    fun `de un video que no existe no se sabe nada`() {
        assertNull(parseStats("""{"contents":{"twoColumnWatchNextResults":{"results":{"results":{}}}}}"""))
    }
}
