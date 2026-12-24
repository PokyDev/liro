package com.liro.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore

/** Un único archivo de ajustes por proceso: DataStore exige una sola instancia por archivo. */
val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

object SettingsKeys {
    /** El contenedor de almacenamiento de la Biblioteca, expandido o minimizado. */
    val STORAGE_EXPANDED = booleanPreferencesKey("storage_card_expanded")

    /** La cabecera de Favoritos, expandida o minimizada. */
    val FAVORITES_HERO_EXPANDED = booleanPreferencesKey("favorites_hero_expanded")

    /** El mini-player, minimizado o no. */
    val MINI_PLAYER_COMPACT = booleanPreferencesKey("mini_player_compact")

    /** El detalle, con la portada o el video a pantalla llena o enteros. */
    val PLAYER_IMMERSIVE = booleanPreferencesKey("player_immersive")

    /** Ajustes: tema oscuro y Avance automático siempre activado. */
    val DARK_THEME = booleanPreferencesKey("dark_theme")
    val ALWAYS_AUTO_NEXT = booleanPreferencesKey("always_auto_next")

    /** Búsquedas recientes, la más nueva primero, separadas por saltos de línea (una query no los tiene). */
    val RECENT_SEARCHES = stringPreferencesKey("recent_searches")

    /** Qué muestra Buscar: nombres de [com.liro.model.SearchFilter]. */
    val SEARCH_FILTERS = stringSetPreferencesKey("search_filters")

    /** Versión que Liro descargó y mandó al instalador: si al arrancar es la instalada, se anuncia el éxito. */
    val PENDING_UPDATE_VERSION = stringPreferencesKey("pending_update_version")

    /** Cuántas canciones se pusieron desde cada sección de Inicio ([com.liro.model.HomeSection]): ordenan Inicio. */
    fun homeSectionPlays(section: String) = intPreferencesKey("home_plays_$section")
}
