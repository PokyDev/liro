package com.liro.data.repository

import com.liro.data.local.db.dao.SongKindDao
import com.liro.data.local.db.entity.SongKindEntity
import com.liro.data.remote.youtube.YoutubeDataSource
import com.liro.data.remote.youtube.videoId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Qué canciones son videos musicales. La búsqueda ya lo sabe ([remember]); del resto se pregunta a YouTube ([resolve]). */
@Singleton
open class SongKindRepository @Inject constructor(
    private val dao: SongKindDao,
    private val youtube: YoutubeDataSource,
) {

    /** URLs de las que se sabe que son video. */
    open val videoUrls: Flow<Set<String>> get() = dao.videoUrls().map { it.toSet() }.distinctUntilChanged()

    open suspend fun remember(urls: Collection<String>, isVideo: Boolean) = dao.insert(urls.map { SongKindEntity(it, isVideo) })

    /** Pregunta por las de [urls] que aún no se conocen. Sin red no pasa nada: se vuelve a preguntar al verlas otra vez. */
    open suspend fun resolve(urls: Collection<String>) {
        val byId = (urls - dao.known(urls).toSet()).mapNotNull { url -> videoId(url)?.let { it to url } }.toMap()
        byId.keys.chunked(MAX_PER_REQUEST).forEach { ids ->
            val kinds = try {
                youtube.getVideoKinds(ids)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return
            }
            dao.insert(kinds.mapNotNull { (id, isVideo) -> byId[id]?.let { SongKindEntity(it, isVideo) } })
        }
    }

    private companion object {
        const val MAX_PER_REQUEST = 25
    }
}
