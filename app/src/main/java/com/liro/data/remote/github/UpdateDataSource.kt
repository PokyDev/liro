package com.liro.data.remote.github

import com.liro.model.AppRelease
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/** API pública de releases de GitHub (sin token: 60 peticiones/hora por IP, de sobra para una por arranque). */
@Singleton
class UpdateDataSource @Inject constructor(private val client: OkHttpClient) {

    /** La última release estable (`/latest` omite prereleases y borradores); null si no trae un APK. */
    suspend fun latestRelease(): AppRelease? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(LATEST_URL)
            .header("Accept", "application/vnd.github+json")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("GitHub ${response.code}")
            val json = JSONObject(response.body.string())
            val assets = json.getJSONArray("assets")
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                .firstOrNull { it.getString("name").endsWith(".apk") } ?: return@withContext null
            AppRelease(
                version = normalizeTag(json.getString("tag_name")),
                apkUrl = apk.getString("browser_download_url"),
                apkSize = apk.getLong("size"),
            )
        }
    }

    /** Descarga a [target] pasando por un .part: un APK a medias nunca queda con el nombre final. */
    suspend fun download(url: String, target: File, onProgress: (Long) -> Unit) = withContext(Dispatchers.IO) {
        target.parentFile?.mkdirs()
        val part = File(target.path + ".part")
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("APK ${response.code}")
            response.body.byteStream().use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        total += read
                        onProgress(total)
                    }
                }
            }
        }
        if (!part.renameTo(target)) throw IOException("rename")
    }

    private companion object {
        const val LATEST_URL = "https://api.github.com/repos/PokyDev/liro/releases/latest"
    }
}

/** "v1.2-alpha" → "1.2-alpha", para compararlo con el versionName. */
fun normalizeTag(tag: String): String = tag.trim().removePrefix("v").removePrefix("V")
