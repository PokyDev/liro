package com.liro.model

/** Cómo dejó el usuario el mini-player: minimizado o no, y en qué anclaje. */
data class MiniPlayerLayout(
    val compact: Boolean = false,
    val dock: MiniPlayerDock = MiniPlayerDock.Bottom,
)

/** Dónde está anclado: bajo el header o sobre la barra de navegación. */
enum class MiniPlayerDock { Top, Bottom }
