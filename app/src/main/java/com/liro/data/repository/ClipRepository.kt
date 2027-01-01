package com.liro.data.repository

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import com.liro.data.download.downloadStream
import com.liro.data.remote.youtube.videoId
import com.liro.model.Clip
import com.liro.model.ClipError
import com.liro.model.ClipStatus
import com.liro.model.PlaybackIssue
import com.liro.model.SongUnavailableException
import com.liro.model.letterbox
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * El videoclip de la canción que suena, bajado entero a la caché: verlo o quitarlo ya no depende de la red y sus fallos
 * no tocan la música. Uno a la vez: otra canción cancela el anterior. Usar desde el hilo principal.
 */
@OptIn(UnstableApi::class)
@Singleton
class ClipRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val songs: SongRepository,
) {
    private val _state = MutableStateFlow<Clip?>(null)
    /** null: la canción que suena no tiene videoclip (o aún no se sabe). */
    val state: StateFlow<Clip?> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private val dir = File(context.cacheDir, "clips")

    /** Red con internet comprobado por Android, no solo un Wi-Fi conectado. */
    val online: Flow<Boolean> = callbackFlow {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            private var validated = false
            private var blocked = false

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                validated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                trySend(validated && !blocked)
            }

            // Hay red, pero no para Liro: ahorro de datos o un permiso de red quitado por el sistema.
            override fun onBlockedStatusChanged(network: Network, blocked: Boolean) {
                this.blocked = blocked
                trySend(validated && !blocked)
            }

            override fun onLost(network: Network) {
                validated = false
                trySend(false)
            }
        }
        trySend(false) // sin red no llega ningún aviso
        manager.registerDefaultNetworkCallback(callback)
        awaitClose { manager.unregisterNetworkCallback(callback) }
    }.distinctUntilChanged()

    /** Empieza a sonar una canción Video: su clip baja ya, salvo si está descargada o la red es de uso medido (datos
     * móviles), que espera a que se pida ([load]). */
    fun prepare(songUrl: String, videoUrl: String?, downloaded: Boolean) {
        val metered = context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered
        if (!downloaded && !metered || fileOf(songUrl).exists()) return start(songUrl, videoUrl, downloaded)
        _state.value = Clip(songUrl, ClipStatus.Idle, onDemand = true)
    }

    /** Lo pide el usuario: la primera vez en una descargada o con datos móviles, o tras un fallo. */
    fun load() {
        val clip = _state.value ?: return
        start(clip.songUrl, videoUrl = null, clip.onDemand)
    }

    /** Otra canción, o ninguna: lo que estuviera bajando se cancela. */
    fun clear() {
        job?.cancel()
        _state.value = null
    }

    /** El archivo no se puede reproducir: fuera, y el próximo intento lo baja de nuevo. */
    fun discard(songUrl: String) {
        fileOf(songUrl).delete()
        publish(songUrl, ClipStatus.Failed(ClipError.Unknown))
    }

    private fun start(songUrl: String, videoUrl: String?, onDemand: Boolean) {
        _state.value = Clip(songUrl, ClipStatus.Loading(), onDemand)
        val previous = job
        job = scope.launch {
            previous?.cancelAndJoin() // nunca dos escribiendo a la vez en la carpeta
            val status = try {
                val file = fetch(songUrl, videoUrl)
                ClipStatus.Ready(file, letterboxOf(file))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ClipStatus.Failed(clipErrorOf(e))
            }
            publish(songUrl, status)
        }
    }

    private fun publish(songUrl: String, status: ClipStatus) =
        _state.update { if (it?.songUrl == songUrl) it.copy(status = status) else it }

    private suspend fun fetch(songUrl: String, videoUrl: String?): File {
        val target = fileOf(songUrl)
        if (target.exists()) return target.also { it.setLastModified(System.currentTimeMillis()) }
        dir.mkdirs()
        // Restos de una descarga que murió con la app: solo hay una a la vez, así que ninguno está en uso.
        dir.listFiles { file -> file.name.endsWith(".part") }?.forEach { it.delete() }
        val part = File(dir, "${target.name}.part")
        suspend fun download(url: String) =
            downloadStream(context, url, part) { publish(songUrl, ClipStatus.Loading(it)) }
        try {
            // Un 403 suele ser una URL rechazada: se resuelve otra vez, una sola vez, como con el audio.
            try {
                download(videoUrl ?: resolve(songUrl))
            } catch (e: HttpDataSource.InvalidResponseCodeException) {
                if (e.responseCode != 403) throw e
                download(resolve(songUrl))
            }
            if (!part.renameTo(target)) throw IOException("No se pudo guardar $target")
        } finally {
            part.delete()
        }
        dir.listFiles().orEmpty().sortedByDescending { it.lastModified() }.drop(MAX_CLIPS).forEach { it.delete() }
        return target
    }

    /** Se mira en varios momentos y manda la franja más fina: una escena oscura no pasa por franja. Sin saberlo, 0. */
    private fun letterboxOf(file: File): Float = try {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.path)
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
            LETTERBOX_SAMPLES.mapNotNull { retriever.getFrameAtTime((ms * 1000 * it).toLong())?.letterbox() }.minOrNull() ?: 0f
        } finally {
            retriever.release()
        }
    } catch (_: Exception) {
        0f
    }

    private suspend fun resolve(songUrl: String): String {
        if (songs.blocked) throw SongUnavailableException(PlaybackIssue.BLOCKED)
        return songs.getDetails(songUrl).videoUrl ?: throw NoClipException()
    }

    // ".hd": los .mp4 que queden de antes son a 720p y se van solos con el límite de la carpeta.
    private fun fileOf(songUrl: String) = File(dir, "${videoId(songUrl) ?: songUrl.hashCode().toUInt().toString(16)}.hd")

    private companion object {
        /** Los últimos vistos: volver a uno no gasta datos. */
        const val MAX_CLIPS = 5
        val LETTERBOX_SAMPLES = listOf(0.15f, 0.3f, 0.45f, 0.6f, 0.75f)
    }
}

internal class NoClipException : IOException("La canción no trae video")

@OptIn(UnstableApi::class)
internal fun clipErrorOf(
    error: Throwable,
    httpCode: Int? = (error as? HttpDataSource.InvalidResponseCodeException)?.responseCode,
): ClipError {
    if (httpCode != null) return ClipError.Http(httpCode)
    for (it in generateSequence(error) { e -> e.cause?.takeIf { cause -> cause !== e } }) {
        when {
            it is NoClipException -> return ClipError.NoVideo
            it is SongUnavailableException && it.issue == PlaybackIssue.OFFLINE -> return ClipError.Offline
            it is UnknownHostException || it is SocketException || it is SocketTimeoutException -> return ClipError.Offline
        }
    }
    return ClipError.Unknown
}
