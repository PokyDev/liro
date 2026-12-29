package com.liro.ui.feature.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlsHidingTest {

    private fun hides(clipShown: Boolean = true, error: Boolean = false, sheetOpen: Boolean = false, talkBack: Boolean = false) =
        canHideControls(clipShown, error, sheetOpen, talkBack)

    @Test
    fun `viendo el videoclip se pueden ocultar`() = assertTrue(hides())

    @Test
    fun `con la portada, un error, la hoja subida o TalkBack se quedan`() {
        assertFalse(hides(clipShown = false))
        assertFalse(hides(error = true))
        assertFalse(hides(sheetOpen = true))
        assertFalse(hides(talkBack = true))
    }
}
