package com.liro.ui.feature.player

import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Test

/** Cada ancla mide 100 px. */
class MixSheetStateTest {

    private class Frames : MonotonicFrameClock {
        private var now = 0L
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            delay(16)
            now += 16_000_000
            return onFrame(now)
        }
    }

    private fun sheet(singleStep: Boolean, block: suspend MixSheetState.() -> Unit) = runTest {
        withContext(Frames()) {
            val scope: CoroutineScope = this
            MixSheetState(scope, flingVelocityPx = 1000f).apply {
                stepPx = 100f
                this.singleStep = singleStep
            }.block()
        }
    }

    @Test
    fun `en vertical un gesto recorre un ancla como mucho`() = sheet(singleStep = false) {
        drag(-500f)
        assertEquals(1f, value, 0.001f)
        settle(0f)
        assertEquals(1, target)
        drag(-50f)
        settle(0f)
        assertEquals(2f, value, 0.01f)
    }

    @Test
    fun `en pantalla completa pasa del reproductor a la lista y vuelve`() = sheet(singleStep = true) {
        drag(-100f) // a medio camino: donde en vertical estaría la portada
        settle(0f)
        assertEquals(2f, value, 0.01f)
        drag(100f)
        settle(0f)
        assertEquals(0f, value, 0.01f)
    }

    @Test
    fun `en pantalla completa un gesto corto vuelve a su sitio y uno rapido cambia`() = sheet(singleStep = true) {
        drag(-20f)
        settle(0f)
        assertEquals(0f, value, 0.01f)
        drag(-20f)
        settle(-2000f)
        assertEquals(2f, value, 0.01f)
    }

    @Test
    fun `en pantalla completa hace falta casi un tercio del recorrido`() = sheet(singleStep = true) {
        drag(-50f) // 25 %: en vertical ya bastaría
        settle(0f)
        assertEquals(0f, value, 0.01f)
        drag(-70f)
        settle(0f)
        assertEquals(2f, value, 0.01f)
    }

    @Test
    fun `Back en pantalla completa baja de la lista al reproductor`() = sheet(singleStep = true) {
        drag(-200f)
        settle(0f)
        back()
        delay(2000)
        assertEquals(0f, value, 0.01f)
    }
}
