package com.liro.data.repository

import com.liro.model.INSTRUMENTAL
import com.liro.model.LyricLine
import com.liro.player.fft
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * Dónde cae cada parte de una canción dentro de su videoclip, comparando cómo suenan. Los números salen de la prueba con 18
 * videos reales y 12 parejas falsas: las falsas se quedan por debajo de 0,27 de parecido y las buenas empiezan en 0,46.
 */

/** Huella de un audio: por cada décima de segundo, qué notas suenan y en qué frecuencias cambia la energía. */
internal class AudioFeatures(val data: FloatArray) {
    val frames = data.size / DIM
}

/** Saca la huella según llega el audio (mono, en la escala de 16 bits), sin guardarlo entero. */
internal class FeatureExtractor(private val sampleRate: Int) {
    private val window = FloatArray(FFT_SIZE)
    private val re = FloatArray(FFT_SIZE)
    private val im = FloatArray(FFT_SIZE)
    private val previous = DoubleArray(BANDS)
    private var out = FloatArray(DIM * 3_000)
    private var size = 0
    private var filled = 0
    private var sum = 0f
    private var count = 0
    private var phase = 0

    fun add(sample: Float) {
        // A 8 kHz: cada muestra es la media de las que le tocan.
        sum += sample
        count++
        phase += RATE
        if (phase < sampleRate) return
        phase -= sampleRate
        window[filled++] = sum / count
        sum = 0f
        count = 0
        if (filled < FFT_SIZE) return
        frame()
        window.copyInto(window, 0, HOP)
        filled = FFT_SIZE - HOP
    }

    fun finish() = AudioFeatures(out.copyOf(size))

    private fun frame() {
        for (i in 0 until FFT_SIZE) {
            re[i] = window[i] * HANN[i]
            im[i] = 0f
        }
        fft(re, im)
        val notes = DoubleArray(NOTES)
        val bands = DoubleArray(BANDS)
        for (k in 1 until FFT_SIZE / 2) {
            val energy = re[k].toDouble() * re[k] + im[k].toDouble() * im[k]
            if (NOTE_OF[k] >= 0) notes[NOTE_OF[k]] += sqrt(energy)
            if (BAND_OF[k] >= 0) bands[BAND_OF[k]] += energy
        }
        for (i in 0 until BANDS) {
            val level = ln(bands[i] + 1e4) // el suelo evita que el silencio parezca un cambio enorme
            bands[i] = level - previous[i]
            previous[i] = level
        }
        if (size + DIM > out.size) out = out.copyOf(out.size * 2)
        append(notes, 1e-3)
        append(bands, 0.5)
    }

    /** Centrado y a longitud 1: cuenta la forma, no el volumen. */
    private fun append(values: DoubleArray, floor: Double) {
        val mean = values.average()
        val norm = sqrt(values.sumOf { (it - mean) * (it - mean) }) + floor
        for (v in values) out[size++] = ((v - mean) / norm).toFloat()
    }
}

/**
 * Para cada tramo de [song] (uno cada [STEP] décimas), cuántas décimas más tarde suena en [video]; null donde no aparece. El tramo que
 * más se parece no basta: los estribillos se repiten. Se elige el recorrido completo, y cambiar de desfase (un corte del video) sale caro.
 */
internal suspend fun align(song: AudioFeatures, video: AudioFeatures): List<Int?> {
    val starts = (0..song.frames - WINDOW step STEP).toList()
    val scores = starts.map { start ->
        coroutineContext.ensureActive()
        similarity(song, video, start)
    }
    val offsets = candidates(starts, scores)
    val n = offsets.size
    if (n == 0) return starts.map { null }

    // Estados: 0 until n, suena con ese desfase; n until 2n, no aparece y el último desfase fue ese.
    fun gain(window: Int, state: Int): Float {
        if (state >= n) return 0f
        return (scores[window].getOrNull(starts[window] + offsets[state]) ?: return -1f) - MIN_SCORE
    }
    var total = FloatArray(2 * n) { gain(0, it) }
    val cameFrom = mutableListOf<IntArray>()
    for (window in 1 until starts.size) {
        coroutineContext.ensureActive()
        val next = FloatArray(2 * n)
        val from = IntArray(2 * n)
        for (i in 0 until n) {
            var best = Float.NEGATIVE_INFINITY
            for (j in 0 until n) {
                val jump = offsets[i] - offsets[j]
                if (jump < -MAX_BACK) continue // atrás en el video solo va un estribillo confundido con otro
                val same = abs(jump) <= 1
                val cost = if (same) 0.02f * abs(jump) else JUMP_COST
                val playing = total[j] - cost
                val missing = total[j + n] - cost - if (same) GAP_COST else 0f
                if (playing > best) { best = playing; from[i] = j }
                if (missing > best) { best = missing; from[i] = j + n }
            }
            next[i] = best + gain(window, i)
            val stay = total[i + n] >= total[i] - GAP_COST
            next[i + n] = if (stay) total[i + n] else total[i] - GAP_COST
            from[i + n] = if (stay) i + n else i
        }
        total = next
        cameFrom += from
    }
    var state = total.indices.maxBy { total[it] }
    val path = arrayOfNulls<Int>(starts.size)
    for (window in starts.indices.reversed()) {
        path[window] = offsets.getOrNull(state)
        if (window > 0) state = cameFrom[window - 1][state]
    }
    return path.toList()
}

/** Parecido (hasta 1) del tramo de [song] que empieza en [start] con cada posición de [video]. */
private fun similarity(song: AudioFeatures, video: AudioFeatures, start: Int): FloatArray {
    val a = song.data
    val b = video.data
    val base = start * DIM
    return FloatArray(max(0, video.frames - WINDOW + 1)) { position ->
        val shift = position * DIM - base
        var dot = 0f
        for (i in base until base + WINDOW * DIM) dot += a[i] * b[i + shift]
        dot / (2 * WINDOW)
    }
}

/** Los desfases con los que mejor encajan los tramos; los que más se repiten, primero. */
private fun candidates(starts: List<Int>, scores: List<FloatArray>): List<Int> {
    val votes = HashMap<Int, Float>()
    for ((window, score) in scores.withIndex()) {
        val left = score.copyOf()
        repeat(PEAKS) {
            val peak = left.indices.maxByOrNull { left[it] } ?: return@repeat
            if (left[peak] > VOTE_SCORE) votes.merge(peak - starts[window], left[peak] - VOTE_SCORE, Float::plus)
            left.fill(-1f, max(0, peak - 10), min(left.size, peak + 11))
        }
    }
    return votes.entries.sortedByDescending { it.value }.take(MAX_OFFSETS).map { it.key }
}

/** Las frases de la canción con los tiempos del video, según [align]; null si falta más de una de cada diez: no es fiable. */
internal fun retime(lines: List<LyricLine>, offsets: List<Int?>): List<LyricLine>? {
    if (offsets.isEmpty()) return null
    val moved = lines.mapNotNull { line ->
        // El tramo que tiene la frase más al centro.
        val window = ((line.startMs / FRAME_MS - WINDOW / 2f) / STEP).roundToInt().coerceIn(offsets.indices)
        offsets[window]?.let { line.copy(startMs = (line.startMs + it * FRAME_MS).coerceAtLeast(0)) }
    }
    val sung = lines.count { it.text != INSTRUMENTAL }
    val found = moved.count { it.text != INSTRUMENTAL }
    return moved.sortedBy { it.startMs }.takeIf { sung > 0 && found >= sung * 0.9 }
}

private const val RATE = 8_000
private const val FFT_SIZE = 2_048
/** Una décima de segundo. */
private const val HOP = 800
private const val FRAME_MS = 100L
private const val NOTES = 12
private const val BANDS = 12
private const val DIM = NOTES + BANDS
/** Tramos de 12 s, uno cada 4 s. */
private const val WINDOW = 120
private const val STEP = 40
private const val MIN_SCORE = 0.35f
private const val VOTE_SCORE = 0.3f
private const val JUMP_COST = 1.5f
private const val GAP_COST = 0.75f
private const val MAX_BACK = 45
private const val PEAKS = 12
private const val MAX_OFFSETS = 150

private val HANN = FloatArray(FFT_SIZE) { (0.5 - 0.5 * cos(2 * PI * it / FFT_SIZE)).toFloat() }

/** Nota (0–11, sin octava) y banda de cada frecuencia; -1 fuera de rango. */
private val NOTE_OF = IntArray(FFT_SIZE / 2) { k ->
    val hz = k * RATE / FFT_SIZE.toDouble()
    if (hz > 110 && hz < 2_000) floor(12 * log2(hz / 440) + 0.5).toInt().mod(NOTES) else -1
}
private val BAND_OF = IntArray(FFT_SIZE / 2) { k ->
    val hz = k * RATE / FFT_SIZE.toDouble()
    if (hz > 60 && hz < 3_900) min(BANDS - 1, (BANDS * log2(hz / 60) / log2(3_900 / 60.0)).toInt()) else -1
}
