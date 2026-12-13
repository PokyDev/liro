package com.liro.ui.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liro.data.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Ámbito de la Activity: el tema lo usa toda la app, no solo la pantalla de Ajustes. */
@HiltViewModel
class SettingsViewModel @Inject constructor(private val settings: SettingsRepository) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = combine(settings.darkTheme, settings.alwaysAutoNext) { dark, always ->
        SettingsUiState(darkTheme = dark, alwaysAutoNext = always)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SettingsUiState())

    fun onToggleTheme() {
        val dark = uiState.value.darkTheme ?: return
        viewModelScope.launch { settings.setDarkTheme(!dark) }
    }

    fun onAlwaysAutoNextChange(enabled: Boolean) {
        viewModelScope.launch { settings.setAlwaysAutoNext(enabled) }
    }
}
