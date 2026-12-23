package com.liro.data.repository

import com.liro.model.ClipError
import com.liro.model.PlaybackIssue
import com.liro.model.SongUnavailableException
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.net.SocketException
import java.net.UnknownHostException

class ClipErrorTest {

    @Test
    fun `cada fallo con su motivo`() {
        assertEquals(ClipError.Http(403), clipErrorOf(IOException(), httpCode = 403))
        assertEquals(ClipError.NoVideo, clipErrorOf(NoClipException()))
        assertEquals(ClipError.Offline, clipErrorOf(IOException(UnknownHostException("youtube.com"))))
        assertEquals(ClipError.Offline, clipErrorOf(IOException(SocketException("Software caused connection abort"))))
        assertEquals(ClipError.Offline, clipErrorOf(SongUnavailableException(PlaybackIssue.OFFLINE)))
        assertEquals(ClipError.Unknown, clipErrorOf(IllegalStateException()))
    }
}
