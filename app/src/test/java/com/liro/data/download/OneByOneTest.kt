package com.liro.data.download

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class OneByOneTest {

    private val done = mutableListOf<Int>()

    private suspend fun run(items: IntRange, failing: Set<Int> = emptySet()) = oneByOne(items.toList()) {
        done += it
        if (it in failing) throw IOException()
    }

    @Test
    fun `va de una en una con una pausa detras de cada una`() = runTest {
        assertTrue(run(1..3))
        assertEquals(listOf(1, 2, 3), done)
        assertEquals(3 * LYRICS_PAUSE_MS, currentTime)
    }

    @Test
    fun `los fallos sueltos no detienen las demas`() = runTest {
        assertFalse(run(1..6, failing = setOf(1, 2, 4, 5)))
        assertEquals((1..6).toList(), done)
    }

    @Test
    fun `tres fallos seguidos la detienen`() = runTest {
        assertFalse(run(1..6, failing = setOf(2, 3, 4)))
        assertEquals((1..4).toList(), done)
    }

    @Test
    fun `cancelar no cuenta como fallo`() = runTest {
        val cancelled = runCatching { oneByOne(listOf(1, 2)) { done += it; throw CancellationException() } }
        assertTrue(cancelled.exceptionOrNull() is CancellationException)
        assertEquals(listOf(1), done)
    }
}
