package com.liro.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import com.liro.data.remote.youtube.youtubeMediaDataSourceFactory
import com.liro.data.repository.DownloadRepository
import com.liro.data.repository.SongRepository
import com.liro.data.remote.youtube.videoId
import com.liro.model.PlaybackIssue
import com.liro.model.Song
import com.liro.model.SongDetails
import com.liro.model.SongUnavailableException
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cada MediaItem lleva la URL de la página de la canción; al abrirla, ExoPlayer pide aquí la URL de audio, que se resuelve
 * en ese momento porque caduca en horas. Se guarda solo en memoria, junto a los detalles (likes, vistas) que ve la UI.
 */
@OptIn(UnstableApi::class)
@Singleton
class StreamResolver @Inject constructor(
    @ApplicationContext context: Context,
    private val repository: SongRepository,
    private val downloads: DownloadRepository,
) {
    private val _details = MutableStateFlow<Map<String, SongDetails>>(emptyMap())
    /** Detalles por URL de canción. ExoPlayer resuelve la siguiente antes de que acabe la actual: por eso es un mapa. */
    val details: StateFlow<Map<String, SongDetails>> = _details.asStateFlow()

    val dataSourceFactory: DataSource.Factory =
        ResolvingDataSource.Factory(youtubeMediaDataSourceFactory(context)) { spec -> resolve(spec) }

    /** YouTube bloqueó la conexión: ninguna canción sonaría, no solo esta. */
    val blocked: Boolean get() = repository.blocked

    /** Tras un 403 la URL guardada no sirve: la próxima apertura la pide otra vez. */
    fun invalidate(songUrl: String) = _details.update { it - songUrl }

    /** Canciones que YouTube negó: la próxima apertura busca otra subida del mismo tema. Se escribe en main, se lee en el hilo de carga. */
    private val alternatives = ConcurrentHashMap<String, AlternativeRequest>()

    fun useAlternative(song: Song, issue: PlaybackIssue) {
        alternatives[song.url] = AlternativeRequest("${song.title} ${song.artist}", song.durationSeconds, issue)
        invalidate(song.url)
    }

    // Corre en el hilo de carga de ExoPlayer: bloquear aquí no toca la UI.
    private fun resolve(spec: DataSpec): DataSpec {
        val songUrl = spec.uri.toString()
        if (spec.uri.path?.startsWith("/videoplayback") == true || spec.uri.scheme !in setOf("http", "https")) return spec
        // Una descarga borrada deja en caché un archivo que ya no existe: se resuelve otra vez (streaming).
        val cached = _details.value[songUrl]?.takeUnless { it.audioUrl.startsWith("file:") && !File(it.audioUrl.toUri().path.orEmpty()).exists() }
        val details = cached ?: try {
            // Descargada: suena desde el archivo, al instante y sin red.
            runBlocking {
                downloads.localDetails(songUrl)
                    ?: alternatives[songUrl]?.let { findAlternative(songUrl, it) }
                    ?: repository.getDetails(songUrl)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SongUnavailableException) {
            throw e // con su motivo: PlaybackService lo enseña
        } catch (e: Exception) {
            throw IOException("No se pudo resolver el audio de $songUrl", e)
        }
        // Solo las últimas canciones: la actual y la que ExoPlayer ya está preparando.
        _details.update { (it - songUrl).entries.toList().takeLast(MAX_CACHED - 1).associate { e -> e.key to e.value } + (songUrl to details) }
        return spec.withUri(details.audioUrl.toUri())
    }

    /** Prueba hasta [MAX_ALTERNATIVES] subidas parecidas; si ninguna suena, falla con el motivo de la original. */
    private suspend fun findAlternative(songUrl: String, request: AlternativeRequest): SongDetails {
        for (candidate in pickAlternatives(repository.searchAlternatives(request.query), songUrl, request.durationSeconds)) {
            try {
                return repository.getDetails(candidate.url).copy(alternative = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (blocked) throw SongUnavailableException(PlaybackIssue.BLOCKED)
                // la siguiente
            }
        }
        throw SongUnavailableException(request.issue)
    }

    private class AlternativeRequest(val query: String, val durationSeconds: Long, val issue: PlaybackIssue)

    private companion object {
        const val MAX_CACHED = 3
    }
}

private const val MAX_ALTERNATIVES = 3
private const val DURATION_TOLERANCE_S = 20

/**
 * Otras subidas del mismo tema, mejores primero: sin la original (mismo id de vídeo) ni repetidas, y las de duración
 * parecida (±20 s) antes que el resto.
 * shortcut: elige por búsqueda y duración, sin comparar el audio; si suena una versión equivocada, el usuario la salta.
 */
internal fun pickAlternatives(results: List<Song>, originalUrl: String, durationSeconds: Long): List<Song> {
    val originalId = videoId(originalUrl) ?: originalUrl
    val others = results.filter { (videoId(it.url) ?: it.url) != originalId }.distinctBy { videoId(it.url) ?: it.url }
    val (close, far) = others.partition {
        durationSeconds <= 0 || it.durationSeconds <= 0 || abs(it.durationSeconds - durationSeconds) <= DURATION_TOLERANCE_S
    }
    return (close + far).take(MAX_ALTERNATIVES)
}
