package com.liro.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReorderStateTest {

    private val keys = listOf("a", "b", "c")
    private var moves = 0
    private val state = ReorderState { moves++ }

    /** Filas de 10 px, donde las ve la pantalla: tras cada cambio de puesto se vuelven a colocar. */
    private fun place(order: List<String>) = order.forEachIndexed { i, key -> state.place(key, Rect(0f, i * 10f, 100f, i * 10f + 10f)) }

    private fun shown() = state.sorted(keys) { it }

    @Test
    fun `ocupa el puesto bajo el dedo y al soltar da el orden nuevo`() {
        place(keys)
        state.start("a", keys)
        state.dragTo(Offset(5f, 15f))
        assertEquals(listOf("b", "a", "c"), shown())
        assertEquals(1, moves)
        assertEquals(listOf("b", "a", "c"), state.finish())
        assertNull(state.key)
    }

    @Test
    fun `mas alla de la ultima fila se queda en el ultimo puesto`() {
        place(keys)
        state.start("a", keys)
        state.dragTo(Offset(5f, 500f))
        assertEquals(listOf("b", "c", "a"), state.finish())
    }

    @Test
    fun `con la ultima fila fuera de pantalla no salta al final`() {
        place(keys)
        state.place("c", Rect.Zero)
        state.start("a", keys)
        state.dragTo(Offset(5f, 500f))
        assertNull(state.finish())
    }

    @Test
    fun `volver a su sitio o cancelar no cambia nada`() {
        place(keys)
        state.start("a", keys)
        state.dragTo(Offset(5f, 15f))
        place(shown())
        state.dragTo(Offset(5f, 5f))
        assertNull(state.finish())
        state.start("a", keys)
        state.dragTo(Offset(5f, 25f))
        state.cancel()
        assertEquals(keys, shown())
        assertNull(state.finish())
    }

    @Test
    fun `lo que llega a mitad del arrastre va al final`() {
        state.start("a", keys)
        assertEquals(listOf("a", "b", "c", "d"), state.sorted(listOf("d", "a", "b", "c")) { it })
    }

    @Test
    fun `mientras la otra fila se aparta, el puesto no va y viene`() {
        place(keys)
        state.start("a", keys)
        state.dragTo(Offset(5f, 14f)) // aún no pasa de la mitad
        assertEquals(0, moves)
        repeat(3) { state.dragTo(Offset(5f, 16f)) } // sin volver a colocar: «b» sigue bajo el dedo
        assertEquals(1, moves)
        assertEquals(listOf("b", "a", "c"), state.finish())
    }
}
