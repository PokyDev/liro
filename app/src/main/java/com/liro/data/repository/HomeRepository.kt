package com.liro.data.repository

import com.liro.data.remote.youtube.YoutubeDataSource
import com.liro.model.CommunityPlaylist
import com.liro.model.ListenedMix
import com.liro.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/**
 * Las secciones de Inicio, cada una por separado (la UI muestra cada una en cuanto llega). Mezclan YouTube con el
 * historial del usuario, sin servidor; cada carga elige otras semillas, así que recargar cambia lo que se ve.
 * Abierta para sustituirla en los tests.
 */
@Singleton
open class HomeRepository @Inject constructor(
    private val youtube: YoutubeDataSource,
    private val listening: ListeningRepository,
    private val favorites: FavoritesRepository,
) {

    private suspend fun taste() = Taste(listening.frequent(HISTORY).first(), favorites.songs.first())

    /**
     * Canciones del momento para ti: hits de tu país (si no tiene ranking, los mundiales en tu alfabeto) y, intercaladas,
     * recomendadas por tus favoritas (las del corazón y las que más escuchas).
     */
    open suspend fun forYou(): List<Song> = coroutineScope {
        val taste = taste()
        val heard = listening.recent.first().mapTo(mutableSetOf()) { it.key }
        val seeds = taste.favorites.shuffled().take(FOR_YOU_SEEDS)
        val personal = async { mixesOf(seeds) }
        val hits = youtube.getRegionalTop()?.songs ?: sameScript(youtube.getGlobalTop().songs, Locale.getDefault())
        val songs = forYouSongs(hits, personal.await(), taste, heard + seeds.map { it.key }, Random.Default)
        youtube.withHdArtwork(songs)
    }

    /** Playlists de la comunidad de tus artistas (sin historial, de búsquedas generales), con sus canciones. */
    open suspend fun community(): List<CommunityPlaylist> = coroutineScope {
        val artists = favoriteArtists(listening.frequent(HISTORY).first(), FAVORITE_ARTISTS, favorites.songs.first()).map { it.name }
        val queries = (artists.ifEmpty { DEFAULT_QUERIES }).shuffled().take(PLAYLIST_QUERIES)
        val found = queries.map { q -> async { orEmpty { youtube.searchPlaylists(q) } } }.awaitAll()
        val picked = interleave(found) { it.url }.take(PLAYLIST_CANDIDATES)
        val playlists = picked.map { found ->
            async {
                val playlist = try {
                    youtube.getCommunityPlaylist(found)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    found // sin canciones: se descarta abajo
                }
                // shortcut: solo el mosaico y las filas que se ven llevan portada grande (sin las bandas negras de la
                // miniatura); el resto de la cola se ve borrosa en el detalle.
                val shown = youtube.withHdArtwork(playlist.songs.take(PLAYLIST_COVERS))
                playlist.copy(songs = shown + playlist.songs.drop(PLAYLIST_COVERS))
            }
        }.awaitAll()
        playlists.filter { it.songs.size >= PLAYLIST_ROWS }.take(PLAYLISTS)
            .ifEmpty { error("Sin playlists de la comunidad") }
    }

    /** Tu mix: tus últimas escuchas al principio, intercaladas con el mix de algunas de ellas. Vacío sin historial. */
    open suspend fun mixes(): ListenedMix = coroutineScope {
        val recent = listening.recent.first()
        if (recent.isEmpty()) return@coroutineScope ListenedMix()
        val frequent = listening.frequent(HISTORY).first()
        val taste = Taste(frequent, favorites.songs.first())
        val recommended = mixesOf(recent.shuffled().take(MIX_SEEDS))
        val songs = youtube.withHdArtwork(listenedSongs(recent, recommended, taste))
        val plays = frequent.associate { (song, plays) -> song.key to plays }
        ListenedMix(songs, recent.mapNotNull { song -> plays[song.key]?.let { song.url to it } }.toMap())
    }

    /** Los mixes de YouTube de [seeds], por turnos. Uno que falla no impide los demás. */
    private suspend fun mixesOf(seeds: List<Song>): List<Song> = coroutineScope {
        interleave(seeds.map { seed -> async { orEmpty { youtube.getMix(seed.url).songs } } }.awaitAll()) { it.key }
    }

    private suspend fun <T> orEmpty(block: suspend () -> List<T>): List<T> = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        emptyList()
    }

    private companion object {
        const val HISTORY = 200
        const val FOR_YOU_SEEDS = 2
        const val MIX_SEEDS = 3
        const val FAVORITE_ARTISTS = 6
        const val PLAYLIST_QUERIES = 3
        const val PLAYLIST_CANDIDATES = 7 // alguna puede fallar o venir casi vacía
        const val PLAYLISTS = 5
        const val PLAYLIST_ROWS = 3
        const val PLAYLIST_COVERS = 4
        val DEFAULT_QUERIES = listOf("éxitos del momento", "top hits", "reggaeton", "pop en español", "rock clásico")
    }
}

/** Lo que cabe en un carrusel de Inicio: 5 páginas de 4. */
internal const val HOME_SONGS = 20
private const val HIT_POOL = 50

/** Las listas por turnos (una de cada una), sin repetidas según [key]. */
internal fun <T> interleave(lists: List<List<T>>, key: (T) -> Any): List<T> {
    val seen = mutableSetOf<Any>()
    return (0 until (lists.maxOfOrNull { it.size } ?: 0))
        .flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }
        .filter { seen.add(key(it)) }
}

/**
 * Para ti, de [HOME_SONGS]: un hit, una recomendada, y así. Los hits salen de los [HIT_POOL] primeros en otro orden en
 * cada carga, con los de tus artistas adelantados; las recomendadas, sin lo de [exclude] (lo que ya escuchaste hace poco).
 * Sin recomendadas, solo hits.
 */
internal fun forYouSongs(hits: List<Song>, personal: List<Song>, taste: Taste, exclude: Set<String>, random: Random): List<Song> {
    val shownHits = rankRemote(hits.take(HIT_POOL).shuffled(random), taste)
    val fresh = personal.filter { it.key !in exclude }
    val mixed = interleave(listOf(shownHits, fresh)) { it.key }
    // Al acabarse una de las dos, completa la otra (interleave ya lo hace) hasta llenar el carrusel.
    return mixed.take(HOME_SONGS)
}

/**
 * Sin las canciones escritas en un alfabeto que no es el latino ni el del idioma de [locale] (en un teléfono en español,
 * fuera devanagari, tamil, coreano…). El alfabeto del idioma se saca de cómo se escribe su propio nombre («русский»).
 */
internal fun sameScript(songs: List<Song>, locale: Locale): List<Song> {
    val native = locale.getDisplayLanguage(locale).firstOrNull { it.isLetter() }?.let { Character.UnicodeScript.of(it.code) }
    val allowed = setOfNotNull(Character.UnicodeScript.LATIN, Character.UnicodeScript.COMMON, Character.UnicodeScript.INHERITED, native)
    return songs.filter { song ->
        (song.title + song.artist).codePoints().allMatch { Character.UnicodeScript.of(it) in allowed }
    }
}

/**
 * Tu mix, de [HOME_SONGS]: tus [recent] (la más reciente primero) intercaladas con [recommended], así quedan en las
 * primeras páginas; luego solo recomendadas, con lo que te gusta adelantado.
 */
internal fun listenedSongs(recent: List<Song>, recommended: List<Song>, taste: Taste): List<Song> {
    val recentKeys = recent.mapTo(mutableSetOf()) { it.key }
    val others = rankRemote(recommended.filter { it.key !in recentKeys }, taste)
    return interleave(listOf(recent, others)) { it.key }.take(HOME_SONGS)
}
