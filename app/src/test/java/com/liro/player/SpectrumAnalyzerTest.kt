package com.liro.player

import androidx.media3.common.C
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

class SpectrumAnalyzerTest {

    private val sampleRate = 48_000
    private val edges = bandEdges(sampleRate, SpectrumAnalyzer.FFT_SIZE)

    /** Un bloque FFT de PCM 16 bits mono con una senoidal de [hz] y amplitud [amplitude] (0–1). */
    private fun sine(hz: Double, amplitude: Double): ByteBuffer =
        ByteBuffer.allocate(SpectrumAnalyzer.FFT_SIZE * 2).order(ByteOrder.nativeOrder()).apply {
            repeat(SpectrumAnalyzer.FFT_SIZE) { putShort((amplitude * 32767 * sin(2 * PI * hz * it / sampleRate)).roundToInt().toShort()) }
            flip()
        }

    private fun analyze(buffer: ByteBuffer): List<Float> = SpectrumAnalyzer().run {
        flush(sampleRate, 1, C.ENCODING_PCM_16BIT)
        handleBuffer(buffer)
        levels.value
    }

    private fun bandOf(hz: Double): Int {
        val bin = hz * SpectrumAnalyzer.FFT_SIZE / sampleRate
        return (0 until SpectrumAnalyzer.BAND_COUNT).first { bin < edges[it + 1] }
    }

    @Test
    fun `una senoidal de 1 kHz enciende su banda más que ninguna otra y llega arriba`() {
        val levels = analyze(sine(1000.0, 0.05))
        val loudest = levels.indices.maxBy { levels[it] }
        assertEquals(bandOf(1000.0), loudest)
        assertEquals(1f, levels[loudest]) // la ganancia automática lleva el pico arriba del todo
    }

    @Test
    fun `un bajo de 80 Hz cae en las primeras bandas`() {
        val levels = analyze(sine(80.0, 0.05))
        assertTrue(levels.indices.maxBy { levels[it] } < 4)
    }

    @Test
    fun `el silencio deja todas las bandas en 0`() {
        assertEquals(List(SpectrumAnalyzer.BAND_COUNT) { 0f }, analyze(sine(1000.0, 0.0)))
    }

    @Test
    fun `cada banda tiene al menos un bin propio`() {
        assertEquals(SpectrumAnalyzer.BAND_COUNT + 1, edges.size)
        edges.toList().zipWithNext().forEach { (lo, hi) -> assertTrue(hi > lo) }
    }

    @Test
    fun `leer el buffer no mueve su posición`() {
        val buffer = sine(1000.0, 0.5)
        analyze(buffer)
        assertEquals(0, buffer.position())
    }
}
