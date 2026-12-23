package com.liro.ui.feature.player

import com.liro.model.Clip
import com.liro.model.ClipError
import com.liro.model.ClipStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class ClipButtonTest {

    private fun button(status: ClipStatus, online: Boolean, notice: Boolean = false) = clipButtonOf(Clip("url", status), online, notice)

    @Test
    fun `sin videoclip no hay boton`() = assertEquals(ClipButtonState.HIDDEN, clipButtonOf(null, online = true, noticeShown = false))

    @Test
    fun `bajando, cargando`() = assertEquals(ClipButtonState.LOADING, button(ClipStatus.Loading(0.5f), online = true))

    @Test
    fun `en la cache funciona tambien sin red`() = assertEquals(ClipButtonState.AVAILABLE, button(ClipStatus.Ready(File("a.mp4")), online = false))

    @Test
    fun `por bajar o tras un fallo depende de la red`() {
        for (status in listOf(ClipStatus.Idle, ClipStatus.Failed(ClipError.Http(403)))) {
            assertEquals(ClipButtonState.AVAILABLE, button(status, online = true))
            assertEquals(ClipButtonState.BLOCKED, button(status, online = false))
        }
    }

    @Test
    fun `con el aviso de error a la vista, bloqueado`() =
        assertEquals(ClipButtonState.BLOCKED, button(ClipStatus.Failed(ClipError.Http(403)), online = true, notice = true))
}
