package com.liro.ui.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liro.data.repository.HomeRepository
import com.liro.data.repository.SettingsRepository
import com.liro.model.HomeSection
import com.liro.model.Song
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Inicio: cada sección carga por su cuenta y aparece en cuanto llega. Se carga al abrir la app y al deslizar hacia
 * abajo; en cada carga las secciones se ordenan por cuánto se escucha desde cada una.
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val home: HomeRepository,
    private val settings: SettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val jobs = mutableMapOf<HomeSection, Job>()

    init {
        load()
    }

    /** Deslizar hacia abajo: otras canciones y otro orden. El indicador dura al menos [MIN_REFRESH_MS]. */
    fun onRefresh() {
        if (_uiState.value.refreshing) return
        _uiState.update { it.copy(refreshing = true) }
        viewModelScope.launch {
            val started = System.currentTimeMillis()
            load().joinAll()
            delay((MIN_REFRESH_MS - (System.currentTimeMillis() - started)).coerceAtLeast(0))
            _uiState.update { it.copy(refreshing = false) }
        }
    }

    fun onRetry(section: HomeSection) {
        loadSection(section, showLoading = true)
    }

    /** Se puso una canción desde [section]: cuenta para ordenar Inicio la próxima vez. */
    fun onPlayFrom(section: HomeSection) {
        viewModelScope.launch { settings.addHomeSectionPlay(section) }
    }

    fun onToggleSelected(song: Song) = _uiState.update {
        it.copy(selected = if (song.url in it.selected) it.selected - song.url else it.selected + (song.url to song))
    }

    fun onClearSelection() = _uiState.update { it.copy(selected = emptyMap()) }

    private fun load(): List<Job> {
        viewModelScope.launch {
            val order = sectionOrder(settings.homeSectionPlays.first())
            _uiState.update { it.copy(order = order) }
        }
        return HomeSection.entries.map(::loadSection)
    }

    private fun loadSection(section: HomeSection, showLoading: Boolean = false): Job = when (section) {
        HomeSection.FOR_YOU -> fetch(section, showLoading, { it.forYou }, { s, v -> s.copy(forYou = v) }) {
            home.forYou().ifEmpty { error("Sin canciones") }
        }
        HomeSection.COMMUNITY -> fetch(section, showLoading, { it.community }, { s, v -> s.copy(community = v) }) {
            home.community()
        }
        HomeSection.MIXES -> fetch(section, showLoading, { it.mixes }, { s, v -> s.copy(mixes = v) }) { home.mixes() }
    }

    private fun <T> fetch(
        section: HomeSection,
        showLoading: Boolean,
        get: (HomeUiState) -> SectionState<T>,
        set: (HomeUiState, SectionState<T>) -> HomeUiState,
        load: suspend () -> T,
    ): Job {
        jobs[section]?.cancel()
        if (showLoading) _uiState.update { set(it, SectionState.Loading) }
        return viewModelScope.launch {
            val result = try {
                SectionState.Ready(load())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SectionState.Error
            }
            // Al recargar sin red, lo que ya se veía se queda.
            _uiState.update { if (result is SectionState.Ready || get(it) !is SectionState.Ready) set(it, result) else it }
        }.also { jobs[section] = it }
    }

    private companion object {
        const val MIN_REFRESH_MS = 700L
    }
}
