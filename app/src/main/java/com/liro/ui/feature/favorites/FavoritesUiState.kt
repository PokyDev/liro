package com.liro.ui.feature.favorites

import com.liro.model.Song

/** [urls]: las favoritas. [removing]: la que espera confirmar "¿Eliminar de favoritos?"; null si no hay hoja. */
data class FavoritesUiState(
    val urls: Set<String> = emptySet(),
    val removing: Song? = null,
)
