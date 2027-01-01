package com.liro.data.remote.youtube

import android.media.MediaCodecList
import android.os.Build
import com.liro.model.CommunityPlaylist
import com.liro.model.LyricLine
import com.liro.model.Lyrics
import com.liro.model.PlaybackIssue
import com.liro.model.SearchFilter
import com.liro.model.Song
import com.liro.model.THUMBNAIL_PX
import com.liro.model.resizeArtwork
import com.liro.model.SongDetails
import com.liro.model.SongPage
import com.liro.model.SongStats
import com.liro.model.SongUnavailableException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.schabi.newpipe.extractor.MediaFormat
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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.Locale
import org.json.JSONObject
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
    private val block = YoutubeBlock()

    /** YouTube tomó la conexión por un bot hace poco. Lo que no pide el usuario ([requireNotBlocked]) espera, para no alargarlo. */
    val blocked: Boolean get() = block.active

    private fun requireNotBlocked() {
        if (blocked) throw SongUnavailableException(PlaybackIssue.BLOCKED)
    }

    private fun Response.requireSuccess(name: String) {
        if (code == 429) block.mark()
        if (!isSuccessful) throw IOException("$name $code")
    }

    /** Busca en YouTube Music canciones o videos musicales. Cada página trae ~20; [SongPage.next] pide la siguiente. */
    suspend fun search(query: String, filter: SearchFilter): SongPage = withContext(Dispatchers.IO) {
        val handler = service.searchQHFactory.fromQuery(
            query,
            listOf(
                when (filter) {
                    SearchFilter.MUSIC -> YoutubeSearchQueryHandlerFactory.MUSIC_SONGS
                    SearchFilter.VIDEO -> YoutubeSearchQueryHandlerFactory.MUSIC_VIDEOS
                },
            ),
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

    private fun streamInfo(songUrl: String): StreamInfo = try {
        StreamInfo.getInfo(service, songUrl).also { block.clear() }
    } catch (e: Exception) {
        val issue = issueOf(e) ?: throw e
        if (issue == PlaybackIssue.BLOCKED) block.mark()
        throw SongUnavailableException(issue, e)
    }

    /** Solo descarga directa (sin DASH/HLS): es lo que sirve tanto para streaming como para guardar el archivo. */
    private fun StreamInfo.directAudio() = audioStreams.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl }

    /**
     * El audio que menos pesa, para analizarlo y no para oírlo. M4A antes que Opus: Android lo decodifica tres veces más rápido.
     * Caduca como el de [getDetails].
     */
    suspend fun getLightAudioUrl(songUrl: String): String = withContext(Dispatchers.IO) {
        requireNotBlocked()
        streamInfo(songUrl).directAudio()
            .minWithOrNull(compareBy({ it.format != MediaFormat.M4A }, { it.averageBitrate }))
            ?.content
            ?: throw SongUnavailableException(PlaybackIssue.UNAVAILABLE)
    }

    /**
     * Audio reproducible, likes y vistas de [songUrl] en una sola petición.
     * La URL de audio caduca en horas: resolver justo antes de usarla y no guardarla.
     */
    suspend fun getDetails(songUrl: String): SongDetails = withContext(Dispatchers.IO) {
        val info = streamInfo(songUrl)
        val audioUrl = info.directAudio()
            .maxByOrNull { it.averageBitrate }
            ?.content
            ?: throw SongUnavailableException(PlaybackIssue.UNAVAILABLE)
        val videoUrl = pickClip(
            info.videoOnlyStreams
                .filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl }
                // El lado corto: un video vertical de 1080p mide 1920 de alto.
                .map { ClipFormat(it.content, codec = it.codec.orEmpty(), height = minOf(it.width, it.height)) },
            vp9 = hardwareVp9,
        )
        SongDetails(audioUrl = audioUrl, likeCount = info.likeCount, viewCount = info.viewCount, videoUrl = videoUrl)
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
     * Cuáles de [ids] son videos musicales y cuáles la pista de audio. NewPipe no lo da y en un mix las dos llegan
     * iguales: se pregunta a la cola de YouTube Music, que lo dice de varias a la vez. Las que no conoce no salen.
     */
    suspend fun getVideoKinds(ids: List<String>): Map<String, Boolean> = withContext(Dispatchers.IO) {
        requireNotBlocked()
        val body = """{"context":{"client":{"clientName":"WEB_REMIX","clientVersion":"$MUSIC_CLIENT_VERSION"}},""" +
            """"videoIds":[${ids.joinToString(",") { "\"$it\"" }}]}"""
        val request = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/music/get_queue?prettyPrint=false")
            .header("Origin", "https://music.youtube.com")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            response.requireSuccess("get_queue")
            parseVideoKinds(response.body.string(), ids)
        }
    }

    /**
     * Vistas y likes de [id], también de las pistas de audio; null si YouTube no la conoce. La máscara recorta la respuesta
     * de la página del vídeo (~400 KB) a esos dos textos (~300 bytes); en inglés, para leerlos siempre igual.
     */
    suspend fun getStats(id: String): SongStats? = withContext(Dispatchers.IO) {
        requireNotBlocked()
        val body = """{"context":{"client":{"clientName":"WEB","clientVersion":"$WEB_CLIENT_VERSION","hl":"en"}},"videoId":"$id"}"""
        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/next?prettyPrint=false")
            .header("X-Goog-FieldMask", STATS_FIELDS)
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            response.requireSuccess("next")
            parseStats(response.body.string())
        }
    }

    /**
     * La letra que YouTube Music tiene para [id]; null si no la tiene. Con tiempos en casi todas las canciones y en pocos videoclips.
     * Los tiempos solo se los da a su app de Android. Las máscaras dejan ~9 KB de los ~640 de la respuesta.
     */
    suspend fun getLyrics(id: String): Lyrics? = withContext(Dispatchers.IO) {
        requireNotBlocked()
        val page = music("next", "WEB_REMIX", MUSIC_CLIENT_VERSION, """"videoId":"$id"""", LYRICS_TAB_FIELDS)
        val tab = LYRICS_ID.find(page)?.value ?: return@withContext null
        parseLyrics(music("browse", "ANDROID_MUSIC", MUSIC_ANDROID_VERSION, """"browseId":"$tab"""", LYRICS_FIELDS))
    }

    private fun music(endpoint: String, client: String, version: String, params: String, fields: String): String {
        val body = """{"context":{"client":{"clientName":"$client","clientVersion":"$version"}},$params}"""
        val request = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/$endpoint?prettyPrint=false")
            .header("X-Goog-FieldMask", fields)
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        return this.client.newCall(request).execute().use { response ->
            response.requireSuccess(endpoint)
            response.body.string()
        }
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
        const val MUSIC_CLIENT_VERSION = "1.20260901.01.00"
        const val MUSIC_ANDROID_VERSION = "7.21.50"
        val LYRICS_ID = Regex("MPLY[\\w-]+")
        const val LYRICS_TAB_FIELDS = "contents.singleColumnMusicWatchNextResultsRenderer.tabbedRenderer" +
            ".watchNextTabbedResultsRenderer.tabs.tabRenderer.endpoint.browseEndpoint.browseId"
        const val LYRICS_FIELDS =
            "contents.elementRenderer.newElement.type.componentType.model.timedLyricsModel.lyricsData.timedLyricsData"
        const val WEB_CLIENT_VERSION = "2.20260901.01.00"
        const val STATS_FIELDS = "contents.twoColumnWatchNextResults.results.results.contents.videoPrimaryInfoRenderer(" +
            "viewCount.videoViewCountRenderer.viewCount," +
            "videoActions.menuRenderer.topLevelButtons.segmentedLikeDislikeButtonViewModel.likeButtonViewModel.likeButtonViewModel" +
            ".toggleButtonViewModel.toggleButtonViewModel.defaultButtonViewModel.buttonViewModel.accessibilityText)"
        const val ARTWORK_PX = 544 // portada grande del detalle
        val VIDEO_THUMBNAIL = Regex("""i\.ytimg\.com/vi/([^/]+)/""")
        const val HD_ARTWORK = "maxresdefault.jpg"
        // Pública y legible por NewPipe (el endpoint de charts.youtube.com responde 403 fuera de su web).
        const val GLOBAL_TOP_SONGS = "https://www.youtube.com/playlist?list=PL4fGSI1pDJn6puJdseH2Rt9sMvt9E2M4i"
    }
}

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

/** De la respuesta de `get_queue`: `ATV` es la pista de audio; clips, directos y subidas de usuarios son video. */
internal fun parseVideoKinds(json: String, ids: Collection<String>): Map<String, Boolean> =
    VIDEO_KIND.findAll(json).map { it.groupValues }
        .filter { (_, id) -> id in ids } // cada canción puede traer también su clip, que no se pidió
        .associate { (_, id, type) -> id to (type != "ATV") }

private val VIDEO_KIND = Regex(
    """"videoId":"([\w-]{11})"[^{}]*"watchEndpointMusicSupportedConfigs":\{"watchEndpointMusicConfig":\{[^}]*"musicVideoType":"MUSIC_VIDEO_TYPE_(\w+)"""",
)

/** De la respuesta de `next`: «148,437,765 views» y «like this video along with 1,354,886 other people». */
internal fun parseStats(json: String): SongStats? {
    fun number(regex: Regex) = regex.find(json)?.groupValues?.get(1)?.replace(",", "")?.toLongOrNull() ?: -1
    return SongStats(views = number(VIEWS), likes = number(LIKES)).takeIf { it.views >= 0 || it.likes >= 0 }
}

/** De la respuesta de `browse`: frases con su tiempo o, en muchos videoclips, sin él. */
private fun parseLyrics(json: String): Lyrics? {
    val path = listOf("contents", "elementRenderer", "newElement", "type", "componentType", "model", "timedLyricsModel", "lyricsData")
    val data = path.fold(JSONObject(json) as JSONObject?) { node, key -> node?.optJSONObject(key) }?.optJSONArray("timedLyricsData")
        ?: return null
    val rows = (0 until data.length()).map { data.getJSONObject(it) }
    val synced = rows.any { it.has("cueRange") }
    val lines = rows
        .filter { !synced || it.has("cueRange") }
        .map { LyricLine(it.optJSONObject("cueRange")?.optString("startTimeMilliseconds")?.toLongOrNull() ?: 0, it.optString("lyricLine").trim()) }
        .filter { it.text.isNotEmpty() }
    return Lyrics(lines, synced).takeIf { lines.isNotEmpty() }
}

private val VIEWS = Regex(""""([\d,]+) views?"""")
private val LIKES = Regex("""along with ([\d,]+) other""")

internal data class ClipFormat(val url: String, val codec: String, val height: Int) {
    val bytes: Long = Regex("""[?&]clen=(\d+)""").find(url)?.groupValues?.get(1)?.toLongOrNull() ?: 0
}

/**
 * El video del clip: hasta 1080p, el mejor que no pase de 60 MB y, a igual calidad, el más ligero; si todos pasan (una hora de
 * concierto), el más ligero. AVC lo decodifica el hardware de cualquier teléfono; VP9, el de casi todos ([vp9]), y a 1080p pesa
 * la mitad: más o menos lo que AVC a 720p.
 */
internal fun pickClip(formats: List<ClipFormat>, vp9: Boolean): String? {
    val small = formats.filter { it.height in 1..1080 }
    val pool = small.filter { it.codec.startsWith("avc1") || (vp9 && it.codec == "vp9") }.ifEmpty { small }
    return (
        pool.filter { it.bytes <= MAX_CLIP_BYTES }.maxWithOrNull(compareBy({ it.height }, { -it.bytes }))
            ?: pool.minByOrNull { it.bytes }
        )?.url
}

/** Por software, 1080p iría a tirones en un teléfono modesto. */
private val hardwareVp9: Boolean by lazy {
    MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { codec ->
        !codec.isEncoder && codec.supportedTypes.any { it.equals("video/x-vnd.on2.vp9", ignoreCase = true) } &&
            if (Build.VERSION.SDK_INT >= 29) codec.isHardwareAccelerated else !codec.name.startsWith("OMX.google.")
    }
}

private const val MAX_CLIP_BYTES = 60L shl 20

/** El id de 11 caracteres de una URL de YouTube o YT Music. */
internal fun videoId(url: String): String? = Regex("""[?&]v=([\w-]{11})""").find(url)?.groupValues?.get(1)

internal fun musicUrl(videoId: String) = "https://music.youtube.com/watch?v=$videoId"
