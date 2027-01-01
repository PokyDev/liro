package com.liro.data.repository

import com.liro.data.local.db.dao.LyricsDao
import com.liro.data.local.db.entity.LyricsEntity
import com.liro.data.local.db.entity.SongEntity
import com.liro.data.remote.lrclib.LrcLibDataSource
import com.liro.data.remote.lrclib.LrcLibEntry
import com.liro.data.remote.youtube.YoutubeDataSource
import com.liro.data.remote.youtube.videoId
import com.liro.model.Lyrics
import com.liro.model.SearchFilter
import com.liro.model.PlaybackIssue
import com.liro.model.Song
import com.liro.model.SongUnavailableException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * La letra de una canción, de la fuente más fiable a la menos: YouTube Music (por id: es la de esa subida), la misma canción en su
 * versión de audio y LRCLIB. Los videoclips casi nunca traen tiempos propios: se sacan de ahí solo si se puede comprobar que valen
 * para ese video; si no, la letra va sin sincronizar y se intenta comparando los dos audios ([LyricsAligner]).
 */
@Singleton
class LyricsRepository @Inject constructor(
    private val dao: LyricsDao,
    private val youtube: YoutubeDataSource,
    private val lrclib: LrcLibDataSource,
    private val aligner: LyricsAligner,
) {
    /** La letra de una descarga y la del reproductor pueden coincidir, y [aligner] solo puede con una. */
    private val syncing = Mutex()

    /** Las descargadas a las que les falta la letra o se les puede mejorar, las últimas primero. */
    suspend fun missingDownloads(): List<SongEntity> = dao.missingDownloads(System.currentTimeMillis() - RETRY_AFTER_MS, aligner.allowed)

    /**
     * null si no se encuentra. Falla solo si, además de no encontrarla, alguna fuente no respondió (sin red). Si sale sin tiempos y hay
     * una canción de la que sacarlos, llega primero así ([Lyrics.syncing]) y unos segundos después el resultado.
     */
    fun lyrics(song: Song): Flow<Lyrics?> = flow {
        val saved = dao.get(song.url)
        val valid = saved?.takeIf { it.synced || System.currentTimeMillis() - it.fetchedAt < RETRY_AFTER_MS }
        val found = valid ?: find(song, saved)
        val lyrics = found.toLyrics()
        if (lyrics == null || lyrics.synced || found.reference == null || !aligner.allowed) return@flow emit(lyrics)
        emit(lyrics.copy(syncing = true))
        emit(sync(found, found.reference) ?: lyrics)
    }

    private suspend fun find(song: Song, saved: LyricsEntity?): LyricsEntity {
        // Con la conexión bloqueada, buscar solo la alarga.
        if (youtube.blocked) return saved?.takeIf { it.lrc.isNotEmpty() } ?: throw SongUnavailableException(PlaybackIssue.BLOCKED)
        val search = Search(song)
        val found = search.run()
        val failure = search.failure?.takeIf { found?.synced != true }
        if (failure != null && found == null) return saved?.takeIf { it.lrc.isNotEmpty() } ?: throw failure
        // A medias caduca ya: con todas las fuentes puede salir mejor. Se guarda igual, para tenerla sin red.
        val fetchedAt = if (failure == null) System.currentTimeMillis() else 0
        val entity = LyricsEntity(song.url, found?.let { toLrc(it.lines) }.orEmpty(), found?.synced == true, fetchedAt, search.reference)
        dao.insert(entity)
        return entity
    }

    /** null si no suenan igual (y no se vuelve a comparar) o si algo falló (se intentará otra vez). */
    private suspend fun sync(found: LyricsEntity, reference: String): Lyrics? = syncing.withLock {
        // Mientras esperaba su turno puede haberla comparado el otro.
        val current = dao.get(found.url)
        if (current != null && (current.synced || current.reference == null)) current.toLyrics() else compare(found, reference)
    }

    private suspend fun compare(found: LyricsEntity, reference: String): Lyrics? = try {
        val timed = videoId(reference)?.let { youtube.getLyrics(it) }?.takeIf { it.synced }
        val lines = timed?.let { aligner.align(found.url, reference, it.lines) }
        dao.insert(if (lines == null) found.copy(reference = null) else found.copy(lrc = toLrc(lines), synced = true, reference = null))
        lines?.let { Lyrics(it, synced = true) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun LyricsEntity.toLyrics(): Lyrics? = parseLrc(lrc).ifEmpty { null }?.let { Lyrics(it, synced) }

    private inner class Search(private val song: Song) {
        /** La primera fuente que no respondió. */
        var failure: Exception? = null
            private set

        /** La canción con tiempos que puede servir para alinear este video. */
        var reference: String? = null
            private set

        suspend fun run(): Lyrics? {
            val id = videoId(song.url)
            val own = id?.let { ask { youtube.getLyrics(it) } }
            if (own?.synced == true) return own

            val query = "${normalize(song.title)} ${normalize(mainArtist(song.artist))}"
            val songs = ask { youtube.search(query, SearchFilter.MUSIC).songs }
            // En una subida de terceros el «artista» es el canal, y buscar por él despista: se prueba solo con el título.
            val references = sameSongs(songs).ifEmpty {
                sameSongs(ask { youtube.search(normalize(song.title.substringBefore('|')), SearchFilter.MUSIC).songs })
            }
            // La misma canción está subida varias veces (álbum, recopilatorios) y no todas traen tiempos.
            var reference = references.firstOrNull()
            var referenceLyrics: Lyrics? = null
            for (candidate in references.take(MAX_REFERENCES)) {
                val found = videoId(candidate.url)?.let { ask { youtube.getLyrics(it) } } ?: continue
                if (referenceLyrics != null && !found.synced) continue
                reference = candidate
                referenceLyrics = found
                if (found.synced) break
            }
            val timed = referenceLyrics?.takeIf { it.synced }
            if (timed != null && reference != null && sameTempo(song.title, reference.title) && song.durationSeconds in 1..MAX_ALIGN_SECONDS) {
                this.reference = reference.url
            }
            val sameTake = reference != null && sameVersion(song.title, reference.title)
            val duration = song.durationSeconds.toDouble()
            if (timed != null && sameTake && sameDuration(duration, reference.durationSeconds.toDouble())) return timed

            val entries = ask { lrclib.search(normalize(reference?.title ?: song.title), mainArtist(reference?.artist ?: song.artist)) }
                .orEmpty().of(song)
            // Sin respuesta de YouTube no se sabe si son copias: mejor sin sincronizar que mal.
            if (songs != null) pickTimed(entries, timed, duration)?.let { return it }

            return own ?: referenceLyrics?.copy(synced = false)
                ?: entries.firstNotNullOfOrNull { it.plain }?.let { Lyrics(parsePlain(it), synced = false) }
        }

        private fun sameSongs(found: List<Song>?): List<Song> = found.orEmpty().take(MAX_RESULTS)
            .filter { videoId(it.url) != videoId(song.url) && sameSong(song, it.title, it.artist) }

        private fun pickTimed(entries: List<LrcLibEntry>, reference: Lyrics?, duration: Double): Lyrics? {
            val candidates = entries
                .filter { sameDuration(it.durationSeconds, duration) && sameVersion(song.title, it.title) }
                .mapNotNull { it.synced }.map(::parseLrc).filter { it.isNotEmpty() }
            val lines = if (reference != null) pickShifted(candidates, reference.lines) else pickAgreed(candidates)
            return lines?.let { Lyrics(it, synced = true) }
        }

        private suspend fun <T> ask(request: suspend () -> T): T? = try {
            request()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (failure == null) failure = e
            null
        }
    }

    private companion object {
        const val MAX_RESULTS = 5
        const val MAX_REFERENCES = 3
        /** Más largo suele ser un recopilatorio: mucha descarga para una canción que sale varias veces. */
        const val MAX_ALIGN_SECONDS = 600L
        /** Las fuentes crecen: lo que no se encontró sincronizado se vuelve a buscar. */
        val RETRY_AFTER_MS = TimeUnit.DAYS.toMillis(7)
    }
}
