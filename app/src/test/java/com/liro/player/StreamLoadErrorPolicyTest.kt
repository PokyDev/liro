package com.liro.player

import androidx.media3.common.C
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo
import com.liro.model.PlaybackIssue
import com.liro.model.SongUnavailableException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.io.IOException

class StreamLoadErrorPolicyTest {

    @Suppress("UNCHECKED_CAST")
    private fun <T> unused(): T = null as T

    private fun retryDelay(error: IOException) = StreamLoadErrorPolicy().getRetryDelayMsFor(LoadErrorInfo(unused(), unused(), error, 1))

    @Test
    fun `con la conexion bloqueada no se repite la carga`() {
        assertEquals(C.TIME_UNSET, retryDelay(SongUnavailableException(PlaybackIssue.BLOCKED)))
    }

    @Test
    fun `los demas fallos se siguen repitiendo`() {
        assertNotEquals(C.TIME_UNSET, retryDelay(SongUnavailableException(PlaybackIssue.OFFLINE)))
        assertNotEquals(C.TIME_UNSET, retryDelay(IOException("corte")))
    }
}
