package com.liro.data.download

import android.content.Context
import android.media.MediaMetadataRetriever
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.liro.data.local.db.dao.SongDao
import com.liro.data.local.db.entity.SongEntity
import com.liro.data.repository.LyricsRepository
import com.liro.model.Song
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext

/**
 * Deja guardada la letra de lo descargado, para verla sin internet: la de [KEY_URL] o, sin ella, todas las que falten.
 * Va aparte de la descarga: las canciones bajan varias a la vez, y las letras pedidas en ráfaga hacen que Google bloquee la conexión.
 */
class LyricsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencies {
        fun lyrics(): LyricsRepository
        fun songDao(): SongDao
    }

    private val deps = EntryPointAccessors.fromApplication(context, Dependencies::class.java)

    override suspend fun doWork(): Result {
        val url = inputData.getString(KEY_URL)
        val songs = if (url != null) listOfNotNull(deps.songDao().get(url)) else deps.lyrics().missingDownloads()
        val complete = oneByOne(songs) { deps.lyrics().lyrics(it.toSong()).collect() }
        // Lo que siga faltando se retoma al abrir la app.
        return if (complete || runAttemptCount >= MAX_ATTEMPTS - 1) Result.success() else Result.retry()
    }

    private suspend fun SongEntity.toSong() = Song(
        url = url,
        title = title,
        artist = artist,
        durationSeconds = if (durationSeconds > 0) durationSeconds else fileSeconds(audioPath),
        thumbnailUrl = thumbnailUrl,
    )

    /** Sin duración no se sabe qué tiempos valen: si la lista no la traía, se lee del archivo. */
    private suspend fun fileSeconds(path: String): Long = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(path)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong()?.div(1000) ?: -1
        } catch (_: RuntimeException) {
            -1
        } finally {
            retriever.release()
        }
    }

    companion object {
        private const val KEY_URL = "url"
        private const val WORK = "lyrics"
        private const val MAX_ATTEMPTS = 3

        /** La de una recién descargada: espera su turno detrás de las que ya se están buscando. */
        fun enqueue(context: Context, songUrl: String) = enqueue(context, songUrl, ExistingWorkPolicy.APPEND_OR_REPLACE)

        /** Las que falten de todo lo descargado. */
        fun enqueueMissing(context: Context) = enqueue(context, null, ExistingWorkPolicy.KEEP)

        private fun enqueue(context: Context, songUrl: String?, policy: ExistingWorkPolicy) {
            val request = OneTimeWorkRequestBuilder<LyricsWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInputData(workDataOf(KEY_URL to songUrl))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK, policy, request)
        }
    }
}

internal const val LYRICS_PAUSE_MS = 5_000L
private const val MAX_FAILURES = 3

/** [action] con cada una, con una pausa detrás. Un fallo no detiene las demás; varios seguidos sí: no hay red o está bloqueada. */
internal suspend fun <T> oneByOne(items: List<T>, action: suspend (T) -> Unit): Boolean {
    var complete = true
    var failures = 0
    for (item in items) {
        try {
            action(item)
            failures = 0
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            complete = false
            if (++failures == MAX_FAILURES) break
        }
        delay(LYRICS_PAUSE_MS)
    }
    return complete
}
