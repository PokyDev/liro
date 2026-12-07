package com.liro.ui.components

import android.icu.text.CompactDecimalFormat
import java.util.Locale

/** 1234567 → "1,2 M"; en español, como lo dice la gente. */
fun formatCount(count: Long): String =
    CompactDecimalFormat.getInstance(Locale.forLanguageTag("es"), CompactDecimalFormat.CompactStyle.SHORT).format(count)

/** 225000 → "3:45"; con horas, "1:02:05". Negativo (desconocido) → "". */
fun formatDuration(millis: Long): String {
    if (millis < 0) return ""
    val total = millis / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
