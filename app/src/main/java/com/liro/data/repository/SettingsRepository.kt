package com.liro.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.liro.data.local.prefs.SettingsKeys
import com.liro.model.MiniPlayerDock
import com.liro.model.MiniPlayerLayout
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Preferencias de la app guardadas en DataStore. Clase abierta para poder sustituirla en los tests. */
@Singleton
open class SettingsRepository @Inject constructor(private val dataStore: DataStore<Preferences>) {

    open val storageExpanded: Flow<Boolean>
        get() = dataStore.data.map { it[SettingsKeys.STORAGE_EXPANDED] ?: true }

    open suspend fun setStorageExpanded(expanded: Boolean) {
        dataStore.edit { it[SettingsKeys.STORAGE_EXPANDED] = expanded }
    }

    open val miniPlayerLayout: Flow<MiniPlayerLayout>
        get() = dataStore.data.map {
            val default = MiniPlayerLayout()
            MiniPlayerLayout(
                compact = it[SettingsKeys.MINI_PLAYER_COMPACT] ?: default.compact,
                dock = MiniPlayerDock.entries.firstOrNull { d -> d.name == it[SettingsKeys.MINI_PLAYER_DOCK] } ?: default.dock,
            )
        }

    open suspend fun setMiniPlayerLayout(layout: MiniPlayerLayout) {
        dataStore.edit {
            it[SettingsKeys.MINI_PLAYER_COMPACT] = layout.compact
            it[SettingsKeys.MINI_PLAYER_DOCK] = layout.dock.name
        }
    }

    open val darkTheme: Flow<Boolean>
        get() = dataStore.data.map { it[SettingsKeys.DARK_THEME] ?: true }

    open suspend fun setDarkTheme(dark: Boolean) {
        dataStore.edit { it[SettingsKeys.DARK_THEME] = dark }
    }

    /** El toggle de Avance automático queda siempre encendido (Repetir sigue disponible y manda mientras está activo). */
    open val alwaysAutoNext: Flow<Boolean>
        get() = dataStore.data.map { it[SettingsKeys.ALWAYS_AUTO_NEXT] ?: false }

    open suspend fun setAlwaysAutoNext(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.ALWAYS_AUTO_NEXT] = enabled }
    }
}
