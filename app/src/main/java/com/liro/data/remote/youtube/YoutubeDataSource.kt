package com.liro.data.remote.youtube

import com.liro.model.Chart
import com.liro.model.ChartArtist
import com.liro.model.Song
import com.liro.model.SongDetails
import com.liro.model.SongPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/** Único punto de contacto con NewPipeExtractor: cuando YouTube rompa algo, el arreglo va aquí. */
class YoutubeDataSource(private val client: OkHttpClient) {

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

    /**
     * Lo más escuchado en el mundo esta semana: la lista «Top 100 Songs Global» de YouTube Music Global Charts.
     * (El endpoint de charts.youtube.com responde 403 fuera de su web; esta lista es pública y la lee NewPipe.)
     */
    suspend fun getChart(): Chart = withContext(Dispatchers.IO) {
        val items = PlaylistInfo.getInfo(service, GLOBAL_TOP_SONGS).relatedItems
        Chart(
            songs = items.take(CHART_SONGS).map { it.toSong().withHdArtwork() },
            artists = topArtists(items, CHART_ARTISTS),
        ).also { require(it.songs.isNotEmpty()) { "Ranking vacío: ¿cambió la lista de YouTube Music?" } }
    }

    /**
     * Las canciones de listas de vídeos traen miniaturas de 336×188: estiradas en el detalle se ven borrosas. YouTube
     * publica la del vídeo a 1280×720 (`maxresdefault`), pero no en todos los vídeos: se comprueba antes de usarla.
     */
    private fun Song.withHdArtwork(): Song {
        val id = artworkUrl?.let { VIDEO_THUMBNAIL.find(it)?.groupValues?.get(1) } ?: return this
        val hd = "https://i.ytimg.com/vi/$id/maxresdefault.jpg"
        val exists = runCatching {
            client.newCall(Request.Builder().url(hd).head().build()).execute().use { it.isSuccessful }
        }.getOrDefault(false)
        return if (exists) copy(artworkUrl = hd) else this
    }

    private fun StreamInfoItem.toSong(): Song {
        val best = thumbnails.maxByOrNull { it.height }?.url
        return Song(
            url = url,
            title = name,
            artist = artistName(uploaderName.orEmpty()),
            durationSeconds = duration,
            thumbnailUrl = best?.let { resizeArtwork(it, THUMBNAIL_PX) },
            viewCount = viewCount,
            artworkUrl = best?.let { resizeArtwork(it, ARTWORK_PX) },
        )
    }

    private companion object {
        const val THUMBNAIL_PX = 226 // fila de 56 dp en pantallas de hasta 4x
        const val ARTWORK_PX = 544 // portada grande del detalle
        const val CHART_SONGS = 5
        const val CHART_ARTISTS = 4
        val VIDEO_THUMBNAIL = Regex("""i\.ytimg\.com/vi/([^/]+)/""")
        const val GLOBAL_TOP_SONGS = "https://www.youtube.com/playlist?list=PL4fGSI1pDJn6puJdseH2Rt9sMvt9E2M4i"
    }
}

/**
 * YouTube Music sirve la portada cuadrada a 60–120 px (`…=w120-h120-l90-rj`); el mismo archivo existe a otro tamaño
 * cambiando esos parámetros. Otras URLs pasan tal cual.
 */
internal fun resizeArtwork(url: String, px: Int): String = url.replace(Regex("=w\\d+-h\\d+"), "=w$px-h$px")

/** En las listas, YouTube resume las colaboraciones como «Shakira and 2 more»: queda el artista principal. */
internal fun artistName(uploader: String): String = uploader.replace(Regex("""\s+(and|y)\s+\d+\s+(more|más)$"""), "")

/**
 * Artistas del momento: los que más canciones tienen en el top (a igualdad, el que aparece antes).
 * La foto es el avatar del canal, pedido a 240 px.
 */
internal fun topArtists(items: List<StreamInfoItem>, limit: Int): List<ChartArtist> = items
    .filter { !it.uploaderUrl.isNullOrEmpty() }
    .groupBy { it.uploaderUrl }
    .values
    .sortedByDescending { it.size } // sortedBy es estable: conserva el orden de aparición en los empates
    .take(limit)
    .map { songs ->
        val first = songs.first()
        ChartArtist(
            name = artistName(first.uploaderName.orEmpty()),
            imageUrl = first.uploaderAvatars.maxByOrNull { it.height }?.url?.replace(Regex("""=s\d+"""), "=s240"),
        )
    }
