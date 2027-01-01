package com.liro.data.repository

import com.liro.data.remote.youtube.YoutubeDataSource
import com.liro.data.remote.youtube.videoId
import com.liro.model.Song
import com.liro.model.SongPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * El mix de una canción: lo que suena después de ella. Parte del mix de YouTube Music y lo acerca a los gustos del
 * usuario con su historial, sin servidor. Lo que suena desde la Biblioteca o Favoritos va en su orden y solo lo usa al terminar ([resume]).
 */
@Singleton
class MixRepository @Inject constructor(
    private val youtube: YoutubeDataSource,
    private val listening: ListeningRepository,
    private val downloads: DownloadRepository,
    private val favorites: FavoritesRepository,
) {

    /**
     * [seed] primero, luego [local] (la sección de Inicio de donde se tocó; vacío desde Buscar) y luego el mix
     * de YouTube. Con [keepOrder], [local] va en su orden; si no, de lo que más gusta a lo que menos.
     * Sin red, el mix sigue con el resto de lo descargado. [SongPage.next] trae más canciones, nunca repetidas.
     */
    suspend fun mix(seed: Song, local: List<Song>, keepOrder: Boolean = false): SongPage = build(seed, local, keepOrder, emptySet())

    private suspend fun build(seed: Song, local: List<Song>, keepOrder: Boolean, queued: Set<String>): SongPage {
        val taste = Taste(listening.frequent(FREQUENT_SONGS).first(), favorites.recent.first())
        val library = downloads.songs.first()
        val remote = try {
            youtube.getMix(seed.url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        val songs = buildMix(seed, local, remote?.songs ?: library, taste, injectFavorites = remote != null, keepOrder)
            .filter { it.key !in queued }
            .map { library.versionOf(it) }
        val seen = songs.mapTo(queued.toMutableSet()) { it.key }
        return SongPage(songs, remote?.next?.let { more(it, seen, taste, library) })
    }

    /**
     * El mix de [seed] sin nada de lo que ya está en [queue]: lo que sigue a la última descargada, o el mismo mix otra vez (la
     * app se cerró y se perdió [SongPage.next]).
     */
    suspend fun resume(seed: Song, queue: List<Song>): SongPage =
        build(seed, emptyList(), keepOrder = false, queued = queue.mapTo(mutableSetOf()) { it.key })

    // Las páginas del mix repiten parte de las anteriores: se piden más hasta encontrar canciones nuevas.
    private fun more(
        next: suspend () -> SongPage,
        seen: MutableSet<String>,
        taste: Taste,
        library: List<Song>,
    ): suspend () -> SongPage = {
        var page = next()
        var fresh = page.songs.filter { seen.add(it.key) }
        var tries = 1
        while (fresh.isEmpty() && page.next != null && tries++ < MAX_EMPTY_PAGES) {
            page = page.next!!()
            fresh = page.songs.filter { seen.add(it.key) }
        }
        SongPage(rankRemote(fresh, taste).map { library.versionOf(it) }, page.next?.let { more(it, seen, taste, library) })
    }

    // La versión descargada trae la portada local: se ve y suena sin red.
    private fun List<Song>.versionOf(song: Song): Song = firstOrNull { it.key == song.key } ?: song

    private companion object {
        const val FREQUENT_SONGS = 200
        const val MAX_EMPTY_PAGES = 3
    }
}

/** Identidad de una canción venga de donde venga (youtube.com o music.youtube.com). */
internal val Song.key: String get() = videoId(url) ?: url

/** Lo que el historial y el corazón dicen de los gustos del usuario. [hearted]: las favoritas, la más reciente primero. */
internal class Taste(frequent: List<Pair<Song, Int>>, hearted: List<Song> = emptyList()) {
    private val heartedKeys = hearted.mapTo(HashSet()) { it.key }
    private val songPlays = frequent.associate { (song, plays) -> song.key to plays }
    private val artistPlays = withHearted(frequent, hearted)
        .groupingBy { it.first.artist.lowercase() }.fold(0) { sum, (_, plays) -> sum + plays }
    /** Las del corazón y luego las escuchadas más de una vez (la más escuchada primero), sin repetir. */
    val favorites = (hearted + frequent.filter { it.second >= 2 }.map { it.first }).distinctBy { it.key }

    /** Cuánto le gusta: la canción cuenta doble que su artista, y el corazón la adelanta lo más que se puede. */
    fun score(song: Song): Int = 2 * (songPlays[song.key] ?: 0) +
        (if (song.key in heartedKeys) HEART_SONG_BONUS else 0) +
        (artistPlays[song.artist.lowercase()] ?: 0)
}

/** Una favorita cuenta como [HEART_ARTIST_PLAYS] escuchas para su artista. Al final: la imagen sigue saliendo de lo escuchado. */
internal fun withHearted(frequent: List<Pair<Song, Int>>, hearted: List<Song>): List<Pair<Song, Int>> =
    frequent + hearted.map { it to HEART_ARTIST_PLAYS }

private const val HEART_SONG_BONUS = 6 // = MAX_NUDGE: una favorita sube todo lo que el mix permite
private const val HEART_ARTIST_PLAYS = 2

/**
 * [seed], [local] de lo que más gusta a lo que menos (o en su orden, con [keepOrder]), y [remote] en el orden de
 * YouTube con lo que gusta adelantado (como mucho [MAX_NUDGE] puestos: el mix conserva su ambiente). Con
 * [injectFavorites], cada pocas canciones entra una de las favoritas del usuario de un artista que ya está en el mix.
 * Sin repetidas.
 */
internal fun buildMix(
    seed: Song,
    local: List<Song>,
    remote: List<Song>,
    taste: Taste,
    injectFavorites: Boolean,
    keepOrder: Boolean = false,
): List<Song> {
    val seen = mutableSetOf(seed.key)
    val ownSongs = (if (keepOrder) local else local.sortedByDescending { taste.score(it) }).filter { seen.add(it.key) }
    val others = rankRemote(remote, taste).filter { seen.add(it.key) }.toMutableList()
    if (injectFavorites) {
        val artists = (others + seed).mapTo(mutableSetOf()) { it.artist.lowercase() }
        taste.favorites
            .filter { it.artist.lowercase() in artists && seen.add(it.key) }
            .take(MAX_FAVORITES)
            .forEachIndexed { i, song -> others.add(minOf(FAVORITE_EVERY * (i + 1) - 1, others.size), song) }
    }
    return listOf(seed) + ownSongs + others
}

internal fun rankRemote(songs: List<Song>, taste: Taste): List<Song> =
    songs.withIndex().sortedBy { (i, song) -> i - minOf(taste.score(song), MAX_NUDGE) }.map { it.value }

private const val MAX_NUDGE = 6
private const val MAX_FAVORITES = 5
private const val FAVORITE_EVERY = 4
