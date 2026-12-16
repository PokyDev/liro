package com.liro.model

/** Última versión publicada en GitHub Releases: lo que la UI necesita para ofrecer la actualización. */
data class AppRelease(
    /** Sin la "v" del tag: se compara con el versionName instalado ("1.2-alpha"). */
    val version: String,
    val apkUrl: String,
    val apkSize: Long,
)
