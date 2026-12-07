package com.liro.data.remote.youtube

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper.getVisionOsUserAgent
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper.isVisionOsStreamingUrl
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper.isWebStreamingUrl
import java.util.concurrent.atomic.AtomicLong

/**
 * Fuente de datos para ExoPlayer. Las peticiones a googlevideo imitan al cliente de YouTube que generó
 * la URL (User-Agent, POST, parámetro `rn`); si no, YouTube responde 403 de forma intermitente.
 * Replica `YoutubeHttpDataSource` de la app NewPipe. Lo que no es de YouTube (archivos locales) pasa tal cual.
 */
@OptIn(UnstableApi::class)
fun youtubeMediaDataSourceFactory(context: Context): DataSource.Factory {
    val http = DefaultHttpDataSource.Factory()
        // Al ser POST, googlevideo puede redirigir (302) y la petición debe seguir siendo POST.
        .setKeepPostFor302Redirects(true)
        .setAllowCrossProtocolRedirects(true)
    val youtubeHttp = DataSource.Factory {
        val requestNumber = AtomicLong() // `rn` cuenta las peticiones de cada carga, como hace YouTube.
        ResolvingDataSource(http.createDataSource()) { it.asYoutubeRequest(requestNumber) }
    }
    return DefaultDataSource.Factory(context, youtubeHttp)
}

@OptIn(UnstableApi::class)
private fun DataSpec.asYoutubeRequest(requestNumber: AtomicLong): DataSpec {
    if (uri.path?.startsWith("/videoplayback") != true) return this
    val url = uri.toString()

    val headers = buildMap {
        put("User-Agent", if (isVisionOsStreamingUrl(url)) getVisionOsUserAgent(null) else DESKTOP_USER_AGENT)
        if (isWebStreamingUrl(url)) {
            put("Origin", YOUTUBE_URL)
            put("Referer", YOUTUBE_URL)
            put("Sec-Fetch-Dest", "empty")
            put("Sec-Fetch-Mode", "cors")
            put("Sec-Fetch-Site", "cross-site")
        }
    }
    return buildUpon()
        .setUri(if ("&rn=" in url) url else "$url&rn=${requestNumber.getAndIncrement()}")
        .setHttpMethod(DataSpec.HTTP_METHOD_POST)
        .setHttpBody(POST_BODY)
        .build()
        .withAdditionalHeaders(headers)
}

private const val YOUTUBE_URL = "https://www.youtube.com"

// Cuerpo que envían los clientes oficiales de YouTube en las peticiones de audio/vídeo.
private val POST_BODY = byteArrayOf(0x78, 0)
