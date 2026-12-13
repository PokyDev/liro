package com.liro.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore

/** Un único archivo de ajustes por proceso: DataStore exige una sola instancia por archivo. */
val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

object SettingsKeys {
    /** El contenedor de almacenamiento de la Biblioteca, expandido o minimizado. */
    val STORAGE_EXPANDED = booleanPreferencesKey("storage_card_expanded")

    /** El mini-player: minimizado, dónde está anclado (nombre de MiniPlayerDock). */
    val MINI_PLAYER_COMPACT = booleanPreferencesKey("mini_player_compact")
    val MINI_PLAYER_DOCK = stringPreferencesKey("mini_player_dock")

    /** Ajustes: tema oscuro y Avance automático siempre activado. */
    val DARK_THEME = booleanPreferencesKey("dark_theme")
    val ALWAYS_AUTO_NEXT = booleanPreferencesKey("always_auto_next")
}
