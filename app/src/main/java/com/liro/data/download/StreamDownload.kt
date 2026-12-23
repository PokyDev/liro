package com.liro.data.download

import android.content.Context
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import com.liro.data.remote.youtube.youtubeMediaDataSourceFactory
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.OutputStream
import kotlin.coroutines.coroutineContext

/**
 * Baja un audio o un video de YouTube a [target]. Pedido entero, googlevideo lo entrega al ritmo de reproducción (5 min
 * de canción = 5 min de descarga). Por tramos (`range=` en la URL, como yt-dlp y NewPipe) cada uno llega a velocidad
 * completa. El tamaño total viene en `clen`; si la URL no lo trae, se pide de una vez.
 * [onProgress] recibe 0–1, o null si no se sabe el tamaño. Bloquea: llamar desde Dispatchers.IO.
 */
@OptIn(UnstableApi::class)
suspend fun downloadStream(context: Context, url: String, target: File, onProgress: suspend (Float?) -> Unit) {
    val source = youtubeMediaDataSourceFactory(context).createDataSource() // una sola: `rn` sigue contando
    val total = url.toUri().getQueryParameter("clen")?.toLongOrNull()
    val buffer = ByteArray(64 * 1024)
    var read = 0L
    var lastReport = 0L

    // Copia una petición entera al archivo.
    suspend fun copy(spec: DataSpec, out: OutputStream) = try {
        val length = source.open(spec)
        while (true) {
            coroutineContext.ensureActive()
            val n = source.read(buffer, 0, buffer.size)
            if (n == C.RESULT_END_OF_INPUT) break
            out.write(buffer, 0, n)
            read += n
            val now = System.currentTimeMillis()
            if (now - lastReport >= PROGRESS_INTERVAL_MS) {
                lastReport = now
                val size = total ?: length.takeIf { it != C.LENGTH_UNSET.toLong() }
                onProgress(size?.let { read.toFloat() / it })
            }
        }
    } finally {
        source.close()
    }

    target.outputStream().use { out ->
        if (total == null) {
            copy(DataSpec(url.toUri()), out)
            return@use
        }
        while (read < total) {
            val before = read
            val end = minOf(read + CHUNK_BYTES, total) - 1
            copy(DataSpec("$url&range=$read-$end".toUri()), out)
            check(read > before) { "Tramo vacío en $read de $total" } // sin esto, un servidor mudo daría un bucle infinito
        }
    }
}

private const val PROGRESS_INTERVAL_MS = 250L
/** Tamaño de cada tramo. Pequeño para no rebasar la ráfaga que googlevideo sirve sin limitar. */
private const val CHUNK_BYTES = 1L shl 20
