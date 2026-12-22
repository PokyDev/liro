package com.liro.data.remote.youtube

import com.liro.model.CommunityPlaylist
import com.liro.model.PlaybackIssue
import com.liro.model.Song
import com.liro.model.SongDetails
import com.liro.model.SongPage
import com.liro.model.SongUnavailableException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException
import org.schabi.newpipe.extractor.exceptions.PaidContentException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException
import org.schabi.newpipe.extractor.exceptions.UnsupportedContentInCountryException
import org.schabi.newpipe.extractor.exceptions.YoutubeMusicPremiumContentException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/**
 * Único punto de contacto con NewPipeExtractor: cuando YouTube rompa algo, el arreglo va aquí. Con [country] (ISO,
 * p. ej. «MX») todas las peticiones salen con ese país: búsqueda, mixes, playlists y rankings son los de la región.
 */
class YoutubeDataSource(private val client: OkHttpClient, private val country: String? = null) {

    init {
        NewPipe.init(
            OkHttpDownloader(client),
            Localization.fromLocale(Locale.getDefault()),
            country?.let(::ContentCountry) ?: ContentCountry.DEFAULT,
        )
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
        val info = try {
            StreamInfo.getInfo(service, songUrl)
        } catch (e: Exception) {
            throw SongUnavailableException(issueOf(e) ?: throw e, e)
        }
        val audioUrl = info.audioStreams
            // Solo descarga directa (sin DASH/HLS): es lo que sirve tanto para streaming como para guardar el archivo.
            .filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl }
            .maxByOrNull { it.averageBitrate }
            ?.content
            ?: throw SongUnavailableException(PlaybackIssue.UNAVAILABLE)
        SongDetails(audioUrl = audioUrl, likeCount = info.likeCount, viewCount = info.viewCount)
    }

    /** Otras subidas de [query] para cuando YouTube niega una: canciones y luego videos musicales (lyric, oficial…). */
    suspend fun searchAlternatives(query: String): List<Song> = coroutineScope {
        listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS, YoutubeSearchQueryHandlerFactory.MUSIC_VIDEOS)
            .map { filter ->
                async(Dispatchers.IO) {
                    runCatching {
                        val handler = service.searchQHFactory.fromQuery(query, listOf(filter), "")
                        SearchInfo.getInfo(service, handler).relatedItems.filterIsInstance<StreamInfoItem>().map { it.toSong() }
                    }.getOrDefault(emptyList())
                }
            }
            .awaitAll()
            .flatten()
    }

    /**
     * El mix que YouTube Music arma a partir de [songUrl] (mismo artista, artistas y estilos parecidos), con la canción
     * primero. Las páginas no se acaban y se repiten en parte: quien las junta quita las repetidas.
     */
    suspend fun getMix(songUrl: String): SongPage {
        val id = videoId(songUrl) ?: error("Sin id de vídeo: $songUrl")
        return getPlaylist("https://music.youtube.com/watch?v=$id&list=RDAMVM$id", hdArtwork = true)
    }

    /** Lo más escuchado en el mundo esta semana: la lista «Top 100 Songs Global» de YouTube Music Charts. */
    suspend fun getGlobalTop(): SongPage = getPlaylist(GLOBAL_TOP_SONGS)

    /** Lo más escuchado esta semana en el país del usuario («Top 100 Songs <país>»), o null si su país no tiene ranking. */
    suspend fun getRegionalTop(): SongPage? =
        TOP_SONGS_BY_COUNTRY[country]?.let { getPlaylist("https://www.youtube.com/playlist?list=$it") }

    /**
     * Las canciones de una lista (mix, ranking o playlist de la comunidad), en su orden. Con [hdArtwork] se busca la
     * portada grande de cada una (una petición por canción); sin él, quien muestre pocas la pide con [withHdArtwork].
     */
    suspend fun getPlaylist(url: String, hdArtwork: Boolean = false): SongPage = withContext(Dispatchers.IO) {
        val info = PlaylistInfo.getInfo(service, url)
        playlistPage(url, info.relatedItems, info.nextPage, hdArtwork)
    }

    private suspend fun playlistPage(url: String, items: List<StreamInfoItem>, nextPage: Page?, hdArtwork: Boolean): SongPage {
        // Con la URL de YT Music, como la búsqueda: así se reconocen las ya descargadas.
        val songs = items.mapNotNull { item -> videoId(item.url)?.let { item.toSong().copy(url = musicUrl(it)) } }
        return SongPage(
            songs = if (hdArtwork) withHdArtwork(songs) else songs,
            next = nextPage?.takeIf { Page.isValid(it) }?.let { next ->
                {
                    withContext(Dispatchers.IO) {
                        val more = PlaylistInfo.getMoreItems(service, url, next)
                        playlistPage(url, more.items, more.nextPage, hdArtwork)
                    }
                }
            },
        )
    }

    /** Playlists de la comunidad de YouTube Music para [query], sin canciones ni recuento (los trae [getCommunityPlaylist]). */
    suspend fun searchPlaylists(query: String): List<CommunityPlaylist> = withContext(Dispatchers.IO) {
        val handler = service.searchQHFactory.fromQuery(query, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_PLAYLISTS), "")
        SearchInfo.getInfo(service, handler).relatedItems.filterIsInstance<PlaylistInfoItem>().map {
            CommunityPlaylist(url = it.url, title = it.name, author = artistName(it.uploaderName.orEmpty()), songCount = -1)
        }
    }

    /**
     * [playlist] con su primera página de canciones y cuántas tiene. NewPipe no da las vistas de una playlist (y la
     * búsqueda no da el recuento): se pide aquí, al abrirla.
     */
    suspend fun getCommunityPlaylist(playlist: CommunityPlaylist): CommunityPlaylist = withContext(Dispatchers.IO) {
        val info = PlaylistInfo.getInfo(service, playlist.url)
        val page = playlistPage(playlist.url, info.relatedItems, null, hdArtwork = false)
        playlist.copy(songCount = info.streamCount, songs = page.songs)
    }

    /**
     * Las canciones de listas de vídeos traen miniaturas de 336×188: estiradas en el detalle se ven borrosas. YouTube
     * publica la del vídeo a 1280×720 (`maxresdefault`), pero no en todos los vídeos: se comprueba antes de usarla.
     * Las comprobaciones van en paralelo: una página del mix trae ~25 canciones.
     */
    suspend fun withHdArtwork(songs: List<Song>): List<Song> = coroutineScope {
        songs.map { async(Dispatchers.IO) { it.withHdArtwork() } }.awaitAll()
    }

    private fun Song.withHdArtwork(): Song {
        if (artworkUrl?.endsWith(HD_ARTWORK) == true) return this // ya comprobada (p. ej. viene de un mix)
        val id = artworkUrl?.let { VIDEO_THUMBNAIL.find(it)?.groupValues?.get(1) } ?: return this
        val hd = "https://i.ytimg.com/vi/$id/$HD_ARTWORK"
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
        val VIDEO_THUMBNAIL = Regex("""i\.ytimg\.com/vi/([^/]+)/""")
        const val HD_ARTWORK = "maxresdefault.jpg"
        // Pública y legible por NewPipe (el endpoint de charts.youtube.com responde 403 fuera de su web).
        const val GLOBAL_TOP_SONGS = "https://www.youtube.com/playlist?list=PL4fGSI1pDJn6puJdseH2Rt9sMvt9E2M4i"
    }
}

/**
 * YouTube Music sirve la portada cuadrada a 60–120 px (`…=w120-h120-l90-rj`); el mismo archivo existe a otro tamaño
 * cambiando esos parámetros. Otras URLs pasan tal cual.
 */
internal fun resizeArtwork(url: String, px: Int): String = url.replace(Regex("=w\\d+-h\\d+"), "=w$px-h$px")

/**
 * En las listas, YouTube resume las colaboraciones como «Shakira and 2 more», y algunos canales se llaman
 * «Queen Official» o «Queen - Topic»: queda el artista.
 */
internal fun artistName(uploader: String): String =
    uploader.replace(Regex("""\s+(and|y)\s+\d+\s+(more|más)$|\s+Official$|\s+-\s+Topic$"""), "")

/** El motivo de un error de NewPipe al abrir una canción; null si no es de los que se explican (se relanza tal cual). */
private fun issueOf(e: Throwable): PlaybackIssue? = when (e) {
    is GeographicRestrictionException, is UnsupportedContentInCountryException -> PlaybackIssue.REGION
    is YoutubeMusicPremiumContentException, is PaidContentException -> PlaybackIssue.PREMIUM
    is AgeRestrictedContentException -> PlaybackIssue.AGE
    is PrivateContentException -> PlaybackIssue.PRIVATE
    is ContentNotAvailableException -> PlaybackIssue.UNAVAILABLE
    is ReCaptchaException, is SignInConfirmNotBotException -> PlaybackIssue.BLOCKED
    is UnknownHostException, is SocketTimeoutException, is ConnectException -> PlaybackIssue.OFFLINE
    else -> e.cause?.takeIf { it !== e }?.let(::issueOf)
}

/** El id de 11 caracteres de una URL de YouTube o YT Music. */
internal fun videoId(url: String): String? = Regex("""[?&]v=([\w-]{11})""").find(url)?.groupValues?.get(1)

internal fun musicUrl(videoId: String) = "https://music.youtube.com/watch?v=$videoId"
