package com.liro.data.remote.youtube

import com.liro.model.Song
import com.liro.model.SongDetails
import com.liro.model.SongPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/** Único punto de contacto con NewPipeExtractor: cuando YouTube rompa algo, el arreglo va aquí. */
class YoutubeDataSource(client: OkHttpClient) {

    init {
        NewPipe.init(OkHttpDownloader(client))
    }

    private val service = ServiceList.YouTube

    /** Busca en YouTube Music (solo canciones). Cada página trae ~20; [SongPage.next] pide la siguiente. */
    suspend fun search(query: String): SongPage = withContext(Dispatchers.IO) {
        val handler = service.searchQHFactory.fromQuery(
            query,
            listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
            "",
        )
        val info = SearchInfo.getInfo(service, handler)
        page(handler, info.relatedItems, info.nextPage)
    }

    private fun page(handler: SearchQueryHandler, items: List<InfoItem>, nextPage: Page?): SongPage = SongPage(
        songs = items.filterIsInstance<StreamInfoItem>().map { it.toSong() },
        next = nextPage?.takeIf { Page.isValid(it) }?.let { next ->
            {
                withContext(Dispatchers.IO) {
                    val more = SearchInfo.getMoreItems(service, handler, next)
                    page(handler, more.items, more.nextPage)
                }
            }
        },
    )

    /**
     * Audio reproducible, likes y vistas de [songUrl] en una sola petición.
     * La URL de audio caduca en horas: resolver justo antes de usarla y no guardarla.
     */
    suspend fun getDetails(songUrl: String): SongDetails = withContext(Dispatchers.IO) {
        val info = StreamInfo.getInfo(service, songUrl)
        val audioUrl = info.audioStreams
            // Solo descarga directa (sin DASH/HLS): es lo que sirve tanto para streaming como para guardar el archivo.
            .filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl }
            .maxByOrNull { it.averageBitrate }
            ?.content
            ?: error("No hay stream de audio para $songUrl")
        SongDetails(audioUrl = audioUrl, likeCount = info.likeCount, viewCount = info.viewCount)
    }

    private fun StreamInfoItem.toSong(): Song {
        val best = thumbnails.maxByOrNull { it.height }?.url
        return Song(
            url = url,
            title = name,
            artist = uploaderName.orEmpty(),
            durationSeconds = duration,
            thumbnailUrl = best?.let { resizeArtwork(it, THUMBNAIL_PX) },
            viewCount = viewCount,
            artworkUrl = best?.let { resizeArtwork(it, ARTWORK_PX) },
        )
    }

    private companion object {
        const val THUMBNAIL_PX = 226 // fila de 56 dp en pantallas de hasta 4x
        const val ARTWORK_PX = 544 // portada grande del detalle
    }
}

/**
 * YouTube Music sirve la portada cuadrada a 60–120 px (`…=w120-h120-l90-rj`); el mismo archivo existe a otro tamaño
 * cambiando esos parámetros. Otras URLs pasan tal cual.
 */
internal fun resizeArtwork(url: String, px: Int): String = url.replace(Regex("=w\\d+-h\\d+"), "=w$px-h$px")
