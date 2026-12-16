package com.liro.ui.feature.home

import com.liro.model.CommunityPlaylist
import com.liro.model.HomeSection
import com.liro.model.ListenedMix
import com.liro.model.Song

data class HomeUiState(
    /** Orden de las secciones: se decide al cargar (o recargar), nunca mientras se escucha. */
    val order: List<HomeSection> = HomeSection.entries,
    val forYou: SectionState<List<Song>> = SectionState.Loading,
    val community: SectionState<List<CommunityPlaylist>> = SectionState.Loading,
    val mixes: SectionState<ListenedMix> = SectionState.Loading,
    /** Deslizar hacia abajo: lo de antes sigue a la vista hasta que llega lo nuevo. */
    val refreshing: Boolean = false,
    /** Canciones marcadas para descargar, por URL (la misma en dos secciones es una sola marca). */
    val selected: Map<String, Song> = emptyMap(),
) {
    val isSelecting: Boolean get() = selected.isNotEmpty()

    /** Ninguna sección pudo cargar (sin red): se ve un solo aviso en vez de tres. */
    val offline: Boolean
        get() = forYou is SectionState.Error && community is SectionState.Error && mixes !is SectionState.Ready
}

sealed interface SectionState<out T> {
    data object Loading : SectionState<Nothing>
    data class Ready<T>(val data: T) : SectionState<T>
    data object Error : SectionState<Nothing>
}

/** Las secciones de la que más se escucha a la que menos; a igualdad, en su orden por defecto. */
internal fun sectionOrder(plays: Map<HomeSection, Int>): List<HomeSection> =
    HomeSection.entries.sortedByDescending { plays[it] ?: 0 } // estable: conserva el orden por defecto en los empates
