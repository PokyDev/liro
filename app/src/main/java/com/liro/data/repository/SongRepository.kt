package com.liro.data.repository

import com.liro.data.remote.youtube.YoutubeDataSource
import com.liro.model.SearchFilter
import com.liro.model.Song
import com.liro.model.SongDetails
import com.liro.model.SongPage
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

@Singleton
open class SongRepository @Inject constructor(
    private val youtube: YoutubeDataSource,
    private val kinds: SongKindRepository,
) {

    /** Resultados de los [filters] elegidos; con varios, una sola lista intercalada. */
    open suspend fun search(query: String, filters: Set<SearchFilter>): SongPage =
        mergePages(filters.sorted().map { filter -> { youtube.search(query, filter).rememberKind(filter == SearchFilter.VIDEO) } })

    /** La búsqueda ya dice si son videos: se apunta (también en las páginas siguientes) y no hay que preguntarlo. */
    private suspend fun SongPage.rememberKind(isVideo: Boolean): SongPage {
        kinds.remember(songs.map { it.url }, isVideo)
        return SongPage(songs, next?.let { more -> { more().rememberKind(isVideo) } })
    }

    /** YouTube bloqueó la conexión: ver [YoutubeDataSource.blocked]. */
    val blocked: Boolean get() = youtube.blocked

    open suspend fun getDetails(songUrl: String): SongDetails = youtube.getDetails(songUrl)

    open suspend fun searchAlternatives(query: String): List<Song> = youtube.searchAlternatives(query)
}

/**
 * Pide las páginas a la vez y las intercala sin repetidas. La siguiente junta las de quienes aún tengan; null cuando
 * se acaban todas. Si una falla, falla todo: así Reintentar no deja una lista a medias.
 */
internal suspend fun mergePages(requests: List<suspend () -> SongPage>): SongPage {
    val pages = coroutineScope { requests.map { async { it() } }.awaitAll() }
    val next = pages.mapNotNull { it.next }
    return SongPage(
        songs = interleave(pages.map { it.songs }) { it.url },
        next = if (next.isEmpty()) null else ({ mergePages(next) }),
    )
}
