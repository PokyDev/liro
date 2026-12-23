package com.liro.model

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs

/**
 * Las franjas negras de cine que ya vienen dentro de la imagen: qué parte del alto ocupa cada una, o null si no se puede saber
 * (una escena a oscuras). [rows]: el brillo (0–255) que no pasan tres cuartas partes de cada fila, porque en la franja suele ir
 * un logo (VEVO). Las franjas de cine miden lo mismo arriba y abajo: si no, es la propia imagen.
 */
internal fun letterbox(rows: IntArray): Float? {
    val top = rows.indexOfFirst { it > BLACK }
    if (top < 0) return null
    val bottom = rows.size - 1 - rows.indexOfLast { it > BLACK }
    val bar = maxOf(top, bottom)
    return when {
        abs(top - bottom) > rows.size * TOLERANCE || bar > rows.size * MAX_BAR -> null
        bar < rows.size * MIN_BAR -> 0f
        else -> (bar + 1f) / rows.size // una fila más: la del borde mezcla negro e imagen
    }
}

/** Igual, para una imagen que se puede leer (no de hardware). */
fun Bitmap.letterbox(): Float? {
    val small = Bitmap.createScaledBitmap(this, SAMPLE_WIDTH, SAMPLE_HEIGHT, true)
    val pixels = IntArray(SAMPLE_WIDTH * SAMPLE_HEIGHT)
    small.getPixels(pixels, 0, SAMPLE_WIDTH, 0, 0, SAMPLE_WIDTH, SAMPLE_HEIGHT)
    if (small !== this) small.recycle()
    return letterbox(
        IntArray(SAMPLE_HEIGHT) { row ->
            val light = IntArray(SAMPLE_WIDTH) { x ->
                pixels[row * SAMPLE_WIDTH + x].let { maxOf(Color.red(it), Color.green(it), Color.blue(it)) }
            }
            light.sort()
            light[SAMPLE_WIDTH * 3 / 4]
        },
    )
}

private const val SAMPLE_WIDTH = 64
private const val SAMPLE_HEIGHT = 180
private const val BLACK = 16 // comprimido, el negro no es exactamente cero
private const val TOLERANCE = 0.015f
private const val MIN_BAR = 0.02f
private const val MAX_BAR = 0.25f
