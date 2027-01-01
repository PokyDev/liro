package com.liro.data.repository

import com.liro.data.local.db.dao.SongStatsDao
import com.liro.data.local.db.entity.SongStatsEntity
import com.liro.data.remote.youtube.YoutubeDataSource
import com.liro.data.remote.youtube.videoId
import com.liro.model.SongStats
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** Vistas y likes de las canciones que se ven en las listas: las búsquedas y los mixes de YouTube no los traen. */
@Singleton
class SongStatsRepository @Inject constructor(
    private val dao: SongStatsDao,
    private val youtube: YoutubeDataSource,
) {

    val stats: Flow<Map<String, SongStats>>
        get() = dao.all().map { rows -> rows.associate { it.url to SongStats(it.views, it.likes) } }.flowOn(Dispatchers.Default)

    private val inFlight: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Pide las de [urls] que faltan o ya son viejas. Sin red no pasa nada: se vuelve a preguntar al verlas otra vez. */
    suspend fun resolve(urls: Collection<String>) {
        val fresh = dao.fresh(urls, System.currentTimeMillis() - MAX_AGE_MS).toSet()
        val pending = urls.filter { it !in fresh && inFlight.add(it) }
        try {
            for ((index, chunk) in pending.chunked(PARALLEL).withIndex()) {
                if (index > 0) delay(PAUSE_MS)
                val results = coroutineScope { chunk.map { url -> async { fetch(url) } }.awaitAll() }
                if (results.all { it.isFailure }) return
                dao.insert(results.mapNotNull { it.getOrNull() })
            }
        } finally {
            inFlight -= pending.toSet()
        }
    }

    /** Éxito con null: YouTube responde, pero de esa no dice nada. */
    private suspend fun fetch(url: String): Result<SongStatsEntity?> = try {
        val stats = videoId(url)?.let { youtube.getStats(it) }
        Result.success(stats?.let { SongStatsEntity(url, it.views, it.likes, System.currentTimeMillis()) })
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private companion object {
        // Despacio: es una petición por canción, y en ráfaga YouTube toma la conexión por un bot.
        const val PARALLEL = 2
        const val PAUSE_MS = 1_000L
        val MAX_AGE_MS = TimeUnit.DAYS.toMillis(30)
    }
}
