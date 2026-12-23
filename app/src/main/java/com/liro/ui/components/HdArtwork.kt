package com.liro.ui.components

import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.ImageResult
import coil3.size.pxOrElse
import com.liro.model.hdArtwork

/**
 * Cada portada, con la calidad que pide el sitio donde se ve: las filas siguen con la miniatura y lo grande pide la versión HD.
 * No todos los videos la tienen: entonces, la de siempre.
 */
internal object HdArtwork : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val url = chain.request.data as? String ?: return chain.proceed()
        val hd = hdArtwork(url, maxOf(chain.size.width.pxOrElse { 0 }, chain.size.height.pxOrElse { 0 }))
        if (hd == url) return chain.proceed()
        val result = chain.withRequest(chain.request.newBuilder().data(hd).build()).proceed()
        return if (result is ErrorResult) chain.proceed() else result
    }
}
