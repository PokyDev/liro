package com.liro.data.repository

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.ConnectivityManager
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import com.liro.data.download.downloadStream
import com.liro.data.remote.youtube.YoutubeDataSource
import com.liro.model.LyricLine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/**
 * Pone a un videoclip los tiempos de la letra de su canción: baja los dos audios en su versión más ligera (~1 MB cada uno), los compara
 * ([align]) y los borra. Uno a la vez.
 */
@Singleton
class LyricsAligner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val youtube: YoutubeDataSource,
) {
    private val dir = File(context.cacheDir, "lyrics")

    /** Como el videoclip: con datos móviles no se baja nada que no se haya pedido. */
    val allowed: Boolean get() = !context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered

    /** [lines], de [songUrl], en los tiempos de [videoUrl]; null si no suenan igual. Falla si no se pueden bajar. */
    suspend fun align(videoUrl: String, songUrl: String, lines: List<LyricLine>): List<LyricLine>? = withContext(Dispatchers.IO) {
        dir.deleteRecursively() // restos de otra que murió con la app
        dir.mkdirs()
        try {
            coroutineScope {
                val song = async { features(songUrl, File(dir, "song")) }
                val video = async { features(videoUrl, File(dir, "video")) }
                val offsets = withContext(Dispatchers.Default) { align(song.await(), video.await()) }
                retime(lines, offsets)
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun features(url: String, file: File): AudioFeatures {
        // Un 403 suele ser una URL rechazada, y a veces lo es también la siguiente: se resuelve otra vez.
        for (attempt in 1..ATTEMPTS) {
            try {
                downloadStream(context, youtube.getLightAudioUrl(url), file) {}
                break
            } catch (e: HttpDataSource.InvalidResponseCodeException) {
                if (e.responseCode != 403 || attempt == ATTEMPTS) throw e
            }
        }
        return decode(file)
    }

    private suspend fun decode(file: File): AudioFeatures {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.path)
            extractor.selectTrack(0)
            val format = extractor.getTrackFormat(0)
            val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!).also { codec = it }
            decoder.configure(format, null, null, 0)
            decoder.start()
            val info = MediaCodec.BufferInfo()
            var features: FeatureExtractor? = null
            var channels = 1
            var allRead = false
            while (true) {
                coroutineContext.ensureActive()
                while (!allRead) {
                    val input = decoder.dequeueInputBuffer(0)
                    if (input < 0) break
                    val size = extractor.readSampleData(decoder.getInputBuffer(input)!!, 0)
                    allRead = size < 0
                    if (allRead) {
                        decoder.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    } else {
                        decoder.queueInputBuffer(input, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
                val output = decoder.dequeueOutputBuffer(info, OUTPUT_WAIT_US)
                if (output < 0) continue
                // El formato de salida, no el del archivo: en HE-AAC el archivo anuncia la mitad de la frecuencia real.
                val extract = features ?: decoder.getOutputFormat(output).let {
                    channels = it.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    FeatureExtractor(it.getInteger(MediaFormat.KEY_SAMPLE_RATE))
                }.also { features = it }
                val samples = decoder.getOutputBuffer(output)!!.order(ByteOrder.nativeOrder()).asShortBuffer()
                while (samples.remaining() >= channels) {
                    var sum = 0f
                    repeat(channels) { sum += samples.get() }
                    extract.add(sum / channels)
                }
                decoder.releaseOutputBuffer(output, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return extract.finish()
            }
        } finally {
            codec?.release()
            extractor.release()
        }
    }

    private companion object {
        const val ATTEMPTS = 3
        const val OUTPUT_WAIT_US = 5_000L
    }
}
