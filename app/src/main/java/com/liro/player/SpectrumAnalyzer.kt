package com.liro.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.inject.Singleton
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Espectro del audio que suena: [BAND_COUNT] bandas de frecuencia (graves primero) con su nivel 0–1.
 * Recibe el PCM ya decodificado del TeeAudioProcessor: sin permiso de micrófono (Visualizer lo pediría).
 */
@OptIn(UnstableApi::class)
@Singleton
class SpectrumAnalyzer @Inject constructor() : TeeAudioProcessor.AudioBufferSink {
    private val _levels = MutableStateFlow(List(BAND_COUNT) { 0f })
    val levels: StateFlow<List<Float>> = _levels.asStateFlow()

    private val mono = FloatArray(FFT_SIZE)
    private val re = FloatArray(FFT_SIZE)
    private val im = FloatArray(FFT_SIZE)
    private val db = FloatArray(BAND_COUNT) // reutilizado: el hilo de audio no crea basura por espectro
    private var filled = 0
    private var channels = 0
    private var binHz = 0f
    private var edges = IntArray(0)
    private var isPcm16 = false
    private var peakDb = START_PEAK_DB

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        isPcm16 = encoding == C.ENCODING_PCM_16BIT && sampleRateHz > 0 && channelCount > 0
        channels = channelCount
        binHz = sampleRateHz.toFloat() / FFT_SIZE
        if (isPcm16) edges = bandEdges(sampleRateHz, FFT_SIZE)
        filled = 0
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        if (!isPcm16) return
        val shorts = buffer.duplicate().order(ByteOrder.nativeOrder()).asShortBuffer() // no mueve el buffer original
        while (shorts.remaining() >= channels) {
            var sum = 0f
            repeat(channels) { sum += shorts.get() }
            mono[filled++] = sum / (channels * 32768f)
            if (filled == FFT_SIZE) {
                for (i in 0 until FFT_SIZE) {
                    re[i] = mono[i] * HANN[i]
                    im[i] = 0f
                }
                fft(re, im)
                bandDb(re, im, edges, binHz, db)
                // Ganancia automática: el techo sigue al pico reciente de la canción y baja despacio, así una balada
                // y un tema de rock llenan las barras cada uno según su propia dinámica.
                peakDb = max(db.max(), peakDb - PEAK_FALL_DB)
                val floor = peakDb - RANGE_DB
                _levels.value = List(BAND_COUNT) { ((db[it] - floor) / RANGE_DB).coerceIn(0f, 1f) }
                filled = 0
            }
        }
    }

    companion object {
        const val BAND_COUNT = 32
        /** 2048 muestras: ~23 espectros por segundo a 48 kHz y bins de ~23 Hz, suficiente para separar bombo y bajo. */
        const val FFT_SIZE = 2048
    }
}

/** Índices de bin que separan las bandas, en escala logarítmica de 50 Hz a 16 kHz. Cada banda tiene al menos un bin propio. */
internal fun bandEdges(sampleRateHz: Int, fftSize: Int): IntArray {
    val binHz = sampleRateHz.toDouble() / fftSize
    val high = min(MAX_HZ, sampleRateHz / 2.0)
    val edges = IntArray(SpectrumAnalyzer.BAND_COUNT + 1) { i ->
        val hz = MIN_HZ * (high / MIN_HZ).pow(i.toDouble() / SpectrumAnalyzer.BAND_COUNT)
        (hz / binHz).roundToInt().coerceAtLeast(1)
    }
    for (i in 1 until edges.size) if (edges[i] <= edges[i - 1]) edges[i] = edges[i - 1] + 1
    return edges
}

/**
 * Pico de cada banda en dB. La música tiene mucha más energía en graves:
 * la inclinación por octava evita que los agudos se queden siempre abajo.
 */
private fun bandDb(re: FloatArray, im: FloatArray, edges: IntArray, binHz: Float, out: FloatArray) {
    val reference = re.size / 4f // pico de una senoidal a escala completa con ventana de Hann
    val lastBin = re.size / 2
    for (band in 0 until edges.size - 1) {
        val lo = min(edges[band], lastBin - 1)
        val hi = min(edges[band + 1], lastBin).coerceAtLeast(lo + 1)
        // Se comparan cuadrados y se saca una sola raíz por banda (hypot es lento en Android).
        var peakSq = 0f
        for (k in lo until hi) peakSq = max(peakSq, re[k] * re[k] + im[k] * im[k])
        out[band] = if (peakSq <= 0f) {
            SILENCE_DB
        } else {
            val centerHz = sqrt(lo.toFloat() * hi) * binHz
            20 * log10(sqrt(peakSq) / reference) + TILT_DB_PER_OCTAVE * log2(centerHz / 1000f)
        }
    }
}

/** FFT radix-2 in situ (Cooley–Tukey). El tamaño debe ser potencia de 2. */
internal fun fft(re: FloatArray, im: FloatArray) {
    val n = re.size
    var j = 0
    for (i in 1 until n) {
        var bit = n shr 1
        while (j and bit != 0) {
            j = j xor bit
            bit = bit shr 1
        }
        j = j xor bit
        if (i < j) {
            re[i] = re[j].also { re[j] = re[i] }
            im[i] = im[j].also { im[j] = im[i] }
        }
    }
    var len = 2
    while (len <= n) {
        val angle = -2 * PI / len
        val wRe = cos(angle)
        val wIm = sin(angle)
        for (start in 0 until n step len) {
            var cRe = 1.0
            var cIm = 0.0
            for (k in 0 until len / 2) {
                val a = start + k
                val b = a + len / 2
                val tRe = re[b] * cRe - im[b] * cIm
                val tIm = re[b] * cIm + im[b] * cRe
                re[b] = (re[a] - tRe).toFloat()
                im[b] = (im[a] - tIm).toFloat()
                re[a] = (re[a] + tRe).toFloat()
                im[a] = (im[a] + tIm).toFloat()
                val next = cRe * wRe - cIm * wIm
                cIm = cRe * wIm + cIm * wRe
                cRe = next
            }
        }
        len = len shl 1
    }
}

private val HANN = FloatArray(SpectrumAnalyzer.FFT_SIZE) { i ->
    (0.5 - 0.5 * cos(2 * PI * i / (SpectrumAnalyzer.FFT_SIZE - 1))).toFloat()
}

private const val MIN_HZ = 50.0
private const val MAX_HZ = 16_000.0
private const val TILT_DB_PER_OCTAVE = 4f
/** Las barras muestran los 30 dB por debajo del pico; el pico cae ~2 dB/s cuando la música baja. */
private const val RANGE_DB = 30f
private const val PEAK_FALL_DB = 0.1f // por espectro, ~23 por segundo
private const val START_PEAK_DB = -30f
private const val SILENCE_DB = -120f
