package com.liro.data.remote.lrclib

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Una letra subida por la comunidad: [synced] en formato LRC, [plain] sin tiempos; null la que no tenga. */
data class LrcLibEntry(
    val id: Long,
    val title: String,
    val artist: String,
    val durationSeconds: Double,
    val synced: String?,
    val plain: String?,
)

/** LRCLIB: letras abiertas, sin clave ni cuota. Solo se le manda título y artista. */
@Singleton
class LrcLibDataSource @Inject constructor(private val client: OkHttpClient) {

    /** Las dos búsquedas que ofrece: cada una da 20 como mucho, y las de los videoclips solo suelen salir en la libre. */
    suspend fun search(title: String, artist: String): List<LrcLibEntry> = coroutineScope {
        listOf(mapOf("track_name" to title, "artist_name" to artist), mapOf("q" to "$title $artist"))
            .map { async { request(it) } }
            .awaitAll()
            .flatten()
            .distinctBy { it.id }
    }

    private suspend fun request(params: Map<String, String>): List<LrcLibEntry> = withContext(Dispatchers.IO) {
        val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .apply { params.forEach { (name, value) -> addQueryParameter(name, value) } }
            .build()
        client.newCall(Request.Builder().url(url).header("User-Agent", "Liro").build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("LRCLIB ${response.code}")
            val json = JSONArray(response.body.string())
            (0 until json.length()).map { json.getJSONObject(it) }.map {
                LrcLibEntry(
                    id = it.getLong("id"),
                    title = it.optString("trackName"),
                    artist = it.optString("artistName"),
                    durationSeconds = it.optDouble("duration", -1.0),
                    synced = it.text("syncedLyrics"),
                    plain = it.text("plainLyrics"),
                )
            }
        }
    }

    // optString devuelve "null" si el campo es null.
    private fun JSONObject.text(name: String): String? = if (isNull(name)) null else getString(name).ifBlank { null }
}
