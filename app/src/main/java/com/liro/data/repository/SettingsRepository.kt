package com.liro.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.liro.data.local.prefs.SettingsKeys
import com.liro.model.HomeSection
import com.liro.model.MiniPlayerLayout
import com.liro.model.SearchFilter
import com.liro.model.toggle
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

    open val favoritesHeroExpanded: Flow<Boolean>
        get() = dataStore.data.map { it[SettingsKeys.FAVORITES_HERO_EXPANDED] ?: true }

    open suspend fun setFavoritesHeroExpanded(expanded: Boolean) {
        dataStore.edit { it[SettingsKeys.FAVORITES_HERO_EXPANDED] = expanded }
    }

    open val miniPlayerLayout: Flow<MiniPlayerLayout>
        get() = dataStore.data.map {
            MiniPlayerLayout(compact = it[SettingsKeys.MINI_PLAYER_COMPACT] ?: MiniPlayerLayout().compact)
        }

    open suspend fun setMiniPlayerLayout(layout: MiniPlayerLayout) {
        dataStore.edit { it[SettingsKeys.MINI_PLAYER_COMPACT] = layout.compact }
    }

    open val playerImmersive: Flow<Boolean>
        get() = dataStore.data.map { it[SettingsKeys.PLAYER_IMMERSIVE] ?: true }

    open suspend fun setPlayerImmersive(immersive: Boolean) {
        dataStore.edit { it[SettingsKeys.PLAYER_IMMERSIVE] = immersive }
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

    /** Búsquedas con las que se tocó un resultado (o se pulsó Buscar), la más nueva primero. */
    open val recentSearches: Flow<List<String>>
        get() = dataStore.data.map { prefs ->
            prefs[SettingsKeys.RECENT_SEARCHES]?.split('\n')?.filter { it.isNotBlank() }.orEmpty()
        }

    /** La pone primera (sin repetirla, sin distinguir mayúsculas) y guarda como máximo [MAX_RECENT_SEARCHES]. */
    open suspend fun addRecentSearch(query: String) {
        val q = query.trim().replace('\n', ' ')
        if (q.isEmpty()) return
        dataStore.edit { prefs ->
            val old = prefs[SettingsKeys.RECENT_SEARCHES]?.split('\n').orEmpty()
            prefs[SettingsKeys.RECENT_SEARCHES] = (listOf(q) + old.filter { it.isNotBlank() && !it.equals(q, ignoreCase = true) })
                .take(MAX_RECENT_SEARCHES)
                .joinToString("\n")
        }
    }

    /** Qué muestra Buscar; nunca vacío. */
    open val searchFilters: Flow<Set<SearchFilter>>
        get() = dataStore.data.map { it.searchFilters() }

    /** Dentro de `edit`: dos toques seguidos parten cada uno de lo que dejó el anterior. */
    open suspend fun toggleSearchFilter(filter: SearchFilter) {
        dataStore.edit { prefs ->
            prefs[SettingsKeys.SEARCH_FILTERS] = prefs.searchFilters().toggle(filter).map { it.name }.toSet()
        }
    }

    private fun Preferences.searchFilters(): Set<SearchFilter> {
        val names = this[SettingsKeys.SEARCH_FILTERS].orEmpty()
        return SearchFilter.entries.filter { it.name in names }.toSet().ifEmpty { SearchFilter.Default }
    }

    /** Cuántas canciones se pusieron desde cada sección de Inicio. */
    open val homeSectionPlays: Flow<Map<HomeSection, Int>>
        get() = dataStore.data.map { prefs ->
            HomeSection.entries.associateWith { prefs[SettingsKeys.homeSectionPlays(it.name)] ?: 0 }
        }

    open suspend fun addHomeSectionPlay(section: HomeSection) {
        val key = SettingsKeys.homeSectionPlays(section.name)
        dataStore.edit { it[key] = (it[key] ?: 0) + 1 }
    }

    /** Versión enviada al instalador del sistema; null cuando no hay ninguna pendiente. */
    open val pendingUpdateVersion: Flow<String?>
        get() = dataStore.data.map { it[SettingsKeys.PENDING_UPDATE_VERSION] }

    open suspend fun setPendingUpdateVersion(version: String?) {
        dataStore.edit {
            if (version == null) it.remove(SettingsKeys.PENDING_UPDATE_VERSION) else it[SettingsKeys.PENDING_UPDATE_VERSION] = version
        }
    }

    private companion object {
        const val MAX_RECENT_SEARCHES = 20
    }
}
