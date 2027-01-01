package com.liro.data.repository

import android.content.Context
import androidx.core.net.toUri
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.liro.data.download.DownloadWorker
import com.liro.data.local.db.dao.SongDao
import com.liro.data.local.db.entity.SongEntity
import com.liro.model.DownloadState
import com.liro.model.Song
import com.liro.model.SongDetails
import com.liro.model.SongLocation
import com.liro.model.StorageInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * Canciones descargadas. Room guarda las terminadas; WorkManager, las que están en curso o fallaron.
 * Lo descargado suena desde el archivo: [localDetails] lo da sin tocar la red.
 */
@Singleton
open class DownloadRepository @Inject constructor(
    private val dao: SongDao,
    private val workManager: Provider<WorkManager>,
    @ApplicationContext private val context: Provider<Context>,
) {
    /** Lo descargado, en el orden de la Biblioteca, con la portada local. */
    open val songs: Flow<List<Song>> get() = dao.observeAll().map { list -> list.map { it.toSong() } }

    /** Las canciones de una carpeta (sin las de sus subcarpetas), en su orden. */
    open fun songsIn(folderId: Long): Flow<List<Song>> =
        dao.observeAll().map { list -> list.filter { it.folderId == folderId }.map { it.toSong() } }.distinctUntilChanged()

    /** Deja las canciones de una carpeta en el orden de [urls]. */
    open suspend fun reorder(urls: List<String>) = dao.reorder(urls)

    /** Por URL: en qué carpeta de la Biblioteca está cada canción y cuánto ocupa en disco. */
    open val locations: Flow<Map<String, SongLocation>>
        get() = dao.observeAll().map { list ->
            list.associate { song ->
                val bytes = File(song.audioPath).length() + (song.artworkPath?.let { File(it).length() } ?: 0L)
                song.url to SongLocation(song.folderId, bytes)
            }
        }.flowOn(Dispatchers.IO)

    /** La carpeta de canciones y el espacio del dispositivo. Se recalcula con cada descarga terminada o borrada. */
    open val storage: Flow<StorageInfo>
        get() = dao.observeAll().map { storageOf(DownloadWorker.songsDir(context.get())) }.flowOn(Dispatchers.IO)

    /** Estado por URL de canción. Lo terminado gana; lo que está en curso gana a un fallo anterior. */
    open val states: Flow<Map<String, DownloadState>>
        get() = combine(dao.observeAll(), workManager.get().getWorkInfosByTagFlow(TAG)) { done, works ->
            buildMap {
                works.sortedBy { it.state != WorkInfo.State.FAILED }.forEach { work ->
                    val url = work.tags.firstOrNull { it.startsWith(URL_TAG) }?.removePrefix(URL_TAG) ?: return@forEach
                    when (work.state) {
                        WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> put(url, DownloadState.Queued)
                        WorkInfo.State.RUNNING -> put(
                            url,
                            DownloadState.Downloading(work.progress.getFloat(DownloadWorker.KEY_PROGRESS, -1f).takeIf { it >= 0 }),
                        )
                        WorkInfo.State.FAILED -> put(url, DownloadState.Failed)
                        WorkInfo.State.SUCCEEDED, WorkInfo.State.CANCELLED -> Unit
                    }
                }
                done.forEach { put(it.url, DownloadState.Done) }
            }
        }

    /** Encola la descarga. Si ya está en curso no hace nada; si falló antes, la reemplaza. */
    open fun download(song: Song, retry: Boolean = false) {
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .addTag(TAG)
            .addTag(URL_TAG + song.url)
            .setInputData(
                workDataOf(
                    DownloadWorker.KEY_URL to song.url,
                    DownloadWorker.KEY_TITLE to song.title,
                    DownloadWorker.KEY_ARTIST to song.artist,
                    DownloadWorker.KEY_DURATION to song.durationSeconds,
                    DownloadWorker.KEY_VIEWS to song.viewCount,
                    DownloadWorker.KEY_THUMBNAIL to song.thumbnailUrl,
                    DownloadWorker.KEY_ARTWORK to song.artworkUrl,
                ),
            )
            .build()
        workManager.get().enqueueUniqueWork(
            URL_TAG + song.url,
            if (retry) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            request,
        )
    }

    /** Cancela una descarga en curso: el worker borra su archivo a medias y el botón vuelve a ↓. */
    open fun cancel(songUrl: String) {
        workManager.get().cancelUniqueWork(URL_TAG + songUrl)
    }

    /** Borra el audio y la portada del almacenamiento y la quita de Room (y con eso, de la Biblioteca). */
    open suspend fun delete(songUrl: String) = withContext(Dispatchers.IO) {
        val song = dao.get(songUrl) ?: return@withContext
        File(song.audioPath).delete()
        song.artworkPath?.let { File(it).delete() }
        dao.delete(songUrl)
    }

    /** Audio local y datos guardados, o null si no está descargada (o se borró el archivo). */
    open suspend fun localDetails(songUrl: String): SongDetails? {
        val song = dao.get(songUrl) ?: return null
        val audio = File(song.audioPath).takeIf { it.exists() } ?: return null
        return SongDetails(audioUrl = audio.toUri().toString(), likeCount = song.likeCount, viewCount = song.viewCount)
    }

    private fun SongEntity.toSong(): Song {
        return Song(
            url = url,
            title = title,
            artist = artist,
            durationSeconds = durationSeconds,
            thumbnailUrl = thumbnailUrl,
            viewCount = viewCount,
            artworkUrl = artworkUrl,
            localArtwork = artworkPath?.let { File(it).toUri().toString() },
        )
    }

    companion object {
        private const val TAG = "download"
        private const val URL_TAG = "song:"

        /** Lo que ocupa [dir] (los .part en curso incluidos) y el espacio de su volumen. Crea la carpeta: sin ella el espacio da 0. */
        fun storageOf(dir: File): StorageInfo {
            dir.mkdirs()
            return StorageInfo(
                path = dir.absolutePath,
                songsBytes = dir.listFiles()?.sumOf { it.length() } ?: 0L,
                freeBytes = dir.usableSpace,
                totalBytes = dir.totalSpace,
            )
        }
    }
}
