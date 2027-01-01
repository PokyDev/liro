package com.liro.data.repository

import com.liro.model.LyricLine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

class LyricsAlignTest {

    /** Una melodía al azar, siempre la misma para cada [seed]: una nota cada 0,3 s que se apaga. */
    private fun melody(seed: Int, seconds: Int): FloatArray {
        val random = Random(seed)
        val noteLength = RATE * 3 / 10
        var hz = 0.0
        return FloatArray(seconds * RATE) { i ->
            val at = i % noteLength
            if (at == 0) hz = 220 * 2.0.pow(random.nextInt(24) / 12.0)
            (8_000 * sin(2 * PI * hz * at / RATE) * (1 - at / noteLength.toDouble())).toFloat()
        }
    }

    private fun features(samples: FloatArray, rate: Int = RATE) = FeatureExtractor(rate).apply { samples.forEach(::add) }.finish()

    private fun FloatArray.seconds(from: Int, to: Int) = copyOfRange(from * RATE, to * RATE)

    private fun assertOffset(seconds: Double, actual: Int?) =
        assertTrue("$actual", actual != null && abs(actual - seconds * 10) <= 1)

    private val song = melody(seed = 1, seconds = 80)

    @Test
    fun `encuentra la cancion tras la intro del video, tambien a otra frecuencia de muestreo`() = runBlocking {
        val video = melody(seed = 2, seconds = 20) + song + melody(seed = 3, seconds = 10)
        val doubled = FloatArray(video.size * 2) { video[it / 2] }
        align(features(song), features(doubled, RATE * 2)).forEach { assertOffset(20.0, it) }
    }

    @Test
    fun `un parón a media cancion cambia el desfase desde ahi`() = runBlocking {
        val video = song.seconds(0, 40) + melody(seed = 4, seconds = 7) + song.seconds(40, 80)
        val offsets = align(features(song), features(video))
        assertOffset(0.0, offsets.first())
        assertOffset(7.0, offsets.last())
    }

    @Test
    fun `otra cancion no encaja, y una mas corta que un tramo tampoco`() = runBlocking {
        val other = features(melody(seed = 5, seconds = 90))
        assertTrue(align(features(song), other).all { it == null })
        assertTrue(align(features(song.seconds(0, 5)), other).isEmpty())
        assertTrue(align(features(song), features(song.seconds(0, 5))).all { it == null })
    }

    @Test
    fun `cada frase se mueve con su tramo y sin casi todas no vale`() {
        val lines = List(10) { LyricLine(it * 4_000L + 2_000, "Frase $it") }
        // Tramos cada 4 s, centrados 6 s después de empezar.
        val moved = retime(lines, List(4) { 5 } + List(6) { 30 })!!
        assertEquals(2_500L, moved.first().startMs)
        assertEquals(38_000L + 3_000, moved.last().startMs)
        assertNotNull(retime(lines, List(9) { 0 } + listOf(null)))
        assertNull(retime(lines, List(6) { 0 } + List(4) { null }))
        assertNull(retime(lines, emptyList()))
    }

    private companion object {
        const val RATE = 8_000
    }
}
