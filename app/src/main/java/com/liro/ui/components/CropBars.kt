package com.liro.ui.components

import android.graphics.Bitmap
import coil3.size.Size
import coil3.transform.Transformation
import com.liro.model.letterbox

/**
 * Quita las franjas de cine de las miniaturas de videos. Las portadas cuadradas no se tocan: un disco con el fondo negro es así.
 */
internal object CropBars : Transformation() {
    override val cacheKey = "cropBars"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        if (input.width < input.height * 1.2f) return input
        val bar = ((input.letterbox() ?: 0f) * input.height).toInt()
        return if (bar == 0) input else Bitmap.createBitmap(input, 0, bar, input.width, input.height - bar * 2)
    }
}
