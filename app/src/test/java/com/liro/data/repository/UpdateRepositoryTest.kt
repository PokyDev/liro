package com.liro.data.repository

import com.liro.data.remote.github.normalizeTag
import com.liro.model.AppRelease
import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateRepositoryTest {

    private fun release(version: String) = AppRelease(version, "https://example.com/liro.apk", 4_000_000)

    @Test
    fun normalizeTag_dropsLeadingV() {
        assertEquals("1.2-alpha", normalizeTag("v1.2-alpha"))
        assertEquals("1.2-alpha", normalizeTag(" 1.2-alpha "))
    }

    @Test
    fun differentRelease_isAvailable() {
        val r = release("1.3-alpha")
        assertEquals(UpdateCheck.Available(r), decideUpdate("1.2-alpha", pending = null, release = r))
    }

    @Test
    fun sameRelease_orNoRelease_isNone() {
        assertEquals(UpdateCheck.None, decideUpdate("1.2-alpha", null, release("1.2-alpha")))
        assertEquals(UpdateCheck.None, decideUpdate("1.2-alpha", null, null))
    }

    @Test
    fun pendingInstalled_isJustUpdated() {
        assertEquals(UpdateCheck.JustUpdated("1.3-alpha"), decideUpdate("1.3-alpha", "1.3-alpha", release("1.3-alpha")))
    }

    @Test
    fun pendingNotInstalled_fallsBackToAvailable() {
        val r = release("1.3-alpha")
        assertEquals(UpdateCheck.Available(r), decideUpdate("1.2-alpha", "1.3-alpha", r))
    }
}
