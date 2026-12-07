package com.liro.data.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.liro.R
import com.liro.data.local.db.dao.SongDao
import com.liro.data.local.db.entity.SongEntity
import com.liro.data.remote.youtube.YoutubeDataSource
import com.liro.data.remote.youtube.youtubeMediaDataSourceFactory
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import kotlin.coroutines.coroutineContext

/**
 * Descarga una canción a filesDir/songs: el audio original (sin convertir) y su portada, y la registra en Room.
 * El audio se pide igual que lo pide el reproductor (youtubeMediaDataSourceFactory): así YouTube no responde 403.
 */
@OptIn(UnstableApi::class)
class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencies {
        fun youtube(): YoutubeDataSource
        fun songDao(): SongDao
        fun okHttpClient(): OkHttpClient
    }

    private val deps = EntryPointAccessors.fromApplication(context, Dependencies::class.java)

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val url = inputData.getString(KEY_URL) ?: return@withContext Result.failure()
        val dir = songsDir(applicationContext).apply { mkdirs() }
        val id = fileId(url)
        val audio = File(dir, "$id.audio")
        val part = File(dir, "$id.part")
        try {
            // Un 403 suele ser una URL rechazada: se resuelve otra vez, una sola vez.
            val details = try {
                deps.youtube().getDetails(url).also { downloadAudio(it.audioUrl, part) }
            } catch (e: HttpDataSource.InvalidResponseCodeException) {
                if (e.responseCode != 403) throw e
                deps.youtube().getDetails(url).also { downloadAudio(it.audioUrl, part) }
            }
            check(part.renameTo(audio)) { "No se pudo guardar $audio" }
            val artwork = downloadArtwork(inputData.getString(KEY_ARTWORK) ?: inputData.getString(KEY_THUMBNAIL), File(dir, "$id.jpg"))
            deps.songDao().insert(
                SongEntity(
                    url = url,
                    title = inputData.getString(KEY_TITLE).orEmpty(),
                    artist = inputData.getString(KEY_ARTIST).orEmpty(),
                    durationSeconds = inputData.getLong(KEY_DURATION, -1),
                    viewCount = details.viewCount.takeIf { it >= 0 } ?: inputData.getLong(KEY_VIEWS, -1),
                    likeCount = details.likeCount,
                    audioPath = audio.absolutePath,
                    artworkPath = artwork?.absolutePath,
                    thumbnailUrl = inputData.getString(KEY_THUMBNAIL),
                    artworkUrl = inputData.getString(KEY_ARTWORK),
                    downloadedAt = System.currentTimeMillis(),
                ),
            )
            Result.success()
        } catch (e: CancellationException) {
            part.delete()
            throw e
        } catch (e: Exception) {
            part.delete()
            Result.failure()
        }
    }

    /**
     * Pedido entero, googlevideo entrega el audio al ritmo de reproducción (5 min de canción = 5 min de descarga).
     * Por tramos (`range=` en la URL, como yt-dlp y NewPipe) cada uno llega a velocidad completa.
     * El tamaño total viene en `clen`; si la URL no lo trae, se pide de una vez.
     */
    private suspend fun downloadAudio(audioUrl: String, target: File) {
        val source = youtubeMediaDataSourceFactory(applicationContext).createDataSource() // una sola: `rn` sigue contando
        val total = audioUrl.toUri().getQueryParameter("clen")?.toLongOrNull()
        val buffer = ByteArray(64 * 1024)
        var read = 0L
        var lastReport = 0L

        // Copia una petición entera al archivo.
        suspend fun copy(spec: DataSpec, out: java.io.OutputStream) = try {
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
                    setProgress(workDataOf(KEY_PROGRESS to (size?.let { read.toFloat() / it } ?: -1f)))
                }
            }
        } finally {
            source.close()
        }

        target.outputStream().use { out ->
            if (total == null) {
                copy(DataSpec(audioUrl.toUri()), out)
                return@use
            }
            while (read < total) {
                val before = read
                val end = minOf(read + CHUNK_BYTES, total) - 1
                copy(DataSpec("$audioUrl&range=$read-$end".toUri()), out)
                check(read > before) { "Tramo vacío en $read de $total" } // sin esto, un servidor mudo daría un bucle infinito
            }
        }
    }

    /** La portada no es imprescindible: si falla, la canción se guarda con la URL remota. */
    private fun downloadArtwork(url: String?, target: File): File? = runCatching {
        val request = Request.Builder().url(url ?: return null).build()
        deps.okHttpClient().newCall(request).execute().use { response ->
            check(response.isSuccessful)
            target.outputStream().use { response.body.byteStream().copyTo(it) }
        }
        target
    }.getOrNull()

    // Antes de Android 12 una tarea urgente corre como servicio en primer plano y necesita notificación.
    override suspend fun getForegroundInfo(): ForegroundInfo {
        val context = applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, context.getString(R.string.download_channel), NotificationManager.IMPORTANCE_LOW),
            )
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.download_notification, inputData.getString(KEY_TITLE).orEmpty()))
            .setProgress(0, 0, true)
            .setOngoing(true)
            .build()
        return ForegroundInfo(NOTIFICATION_ID, notification)
    }

    companion object {
        const val KEY_URL = "url"
        const val KEY_TITLE = "title"
        const val KEY_ARTIST = "artist"
        const val KEY_DURATION = "duration"
        const val KEY_VIEWS = "views"
        const val KEY_THUMBNAIL = "thumbnail"
        const val KEY_ARTWORK = "artwork"
        /** 0–1, o -1 si no se sabe el tamaño. */
        const val KEY_PROGRESS = "progress"

        private const val CHANNEL_ID = "downloads"
        private const val NOTIFICATION_ID = 2
        private const val PROGRESS_INTERVAL_MS = 250L
        /** Tamaño de cada tramo. Pequeño para no rebasar la ráfaga que googlevideo sirve sin limitar. */
        private const val CHUNK_BYTES = 1L shl 20

        fun songsDir(context: Context) = File(context.filesDir, "songs")

        /** Nombre de archivo estable por canción: el id del video (`v=`), o un hash si la URL no lo trae. */
        private fun fileId(url: String): String =
            url.toUri().getQueryParameter("v")?.filter { it.isLetterOrDigit() || it == '-' || it == '_' }?.ifEmpty { null }
                ?: url.hashCode().toUInt().toString(16)
    }
}
