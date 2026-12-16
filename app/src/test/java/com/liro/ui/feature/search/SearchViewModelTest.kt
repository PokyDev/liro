package com.liro.ui.feature.search

import com.liro.data.remote.youtube.YoutubeDataSource
import com.liro.data.local.db.dao.PlayDao
import com.liro.data.repository.ListeningRepository
import com.liro.data.repository.SettingsRepository
import com.liro.data.repository.SongRepository
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.liro.model.Artist
import com.liro.model.ListeningFavorites
import com.liro.model.Song
import com.liro.model.SongDetails
import com.liro.model.SongPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    /** Repositorio falso: responde lo que diga [results] y anota cada búsqueda. */
    private class FakeRepository : SongRepository(YoutubeDataSource(OkHttpClient())) {
        val queries = mutableListOf<String>()
        var results: (String) -> List<Song> = { listOf(Song("u-$it", it, "Artista", 200)) }
        var nextPage: (suspend () -> SongPage)? = null
        override suspend fun search(query: String): SongPage {
            queries += query
            return SongPage(results(query), nextPage)
        }
        override suspend fun getDetails(songUrl: String): SongDetails = error("no se usa")
    }

    private val repository = FakeRepository()

    /** Un DAO que falla si alguien lo toca: los falsos de abajo no lo usan. */
    private inline fun <reified T> unused(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, _, _ -> error("no se usa") } as T

    private inner class FakeListening : ListeningRepository(unused<PlayDao>()) {
        val flow = MutableStateFlow(emptyList<Song>())
        override val recent: Flow<List<Song>> get() = flow
        val favoritesFlow = MutableStateFlow(ListeningFavorites())
        override val favorites: Flow<ListeningFavorites> get() = favoritesFlow
    }

    /** Búsquedas recientes en memoria, con la misma regla que el repositorio real (primera, sin repetir). */
    private class FakeSettings : SettingsRepository(NoDataStore) {
        val recent = MutableStateFlow(emptyList<String>())
        override val recentSearches: Flow<List<String>> get() = recent
        override suspend fun addRecentSearch(query: String) {
            recent.value = listOf(query) + recent.value.filter { !it.equals(query, ignoreCase = true) }
        }
    }

    private object NoDataStore : DataStore<Preferences> {
        override val data: Flow<Preferences> get() = error("no se usa")
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = error("no se usa")
    }

    private val listening = FakeListening()
    private val settings = FakeSettings()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `busca una sola vez cuando se deja de escribir`() = runTest(dispatcher) {
        val vm = SearchViewModel(repository, listening, settings)
        vm.onQueryChange("so")
        advanceTimeBy(200)
        vm.onQueryChange("soda")
        advanceTimeBy(399)
        runCurrent()
        assertEquals(emptyList<String>(), repository.queries)
        advanceUntilIdle()
        assertEquals(listOf("soda"), repository.queries)
        assertEquals(SearchResults.Success(listOf(Song("u-soda", "soda", "Artista", 200))), vm.uiState.value.results)
    }

    @Test
    fun `query corta o vacía no busca y queda en Idle`() = runTest(dispatcher) {
        val vm = SearchViewModel(repository, listening, settings)
        vm.onQueryChange(" a ")
        advanceUntilIdle()
        assertEquals(emptyList<String>(), repository.queries)
        assertEquals(SearchResults.Idle, vm.uiState.value.results)
    }

    @Test
    fun `sin resultados da Empty y un fallo da Error que se puede reintentar`() = runTest(dispatcher) {
        val vm = SearchViewModel(repository, listening, settings)
        repository.results = { emptyList() }
        vm.onQueryChange("zzzz")
        advanceUntilIdle()
        assertEquals(SearchResults.Empty, vm.uiState.value.results)

        repository.results = { error("sin red") }
        vm.onQueryChange("soda")
        advanceUntilIdle()
        assertEquals(SearchResults.Error, vm.uiState.value.results)

        repository.results = { listOf(Song("u", "Soda", "Soda Stereo", 1)) }
        vm.onRetry()
        advanceUntilIdle()
        assertEquals(listOf("zzzz", "soda", "soda"), repository.queries)
        assertEquals(SearchResults.Success(listOf(Song("u", "Soda", "Soda Stereo", 1))), vm.uiState.value.results)
    }

    @Test
    fun `la X deja todo como al entrar y salir de la pestaña solo recoge el campo`() = runTest(dispatcher) {
        val vm = SearchViewModel(repository, listening, settings)
        vm.onOpenSearch()
        vm.onQueryChange("soda")
        advanceUntilIdle()

        vm.onLeaveTab()
        assertEquals(false, vm.uiState.value.isSearchOpen)
        assertEquals("soda", vm.uiState.value.query)

        vm.onOpenSearch()
        vm.onCloseSearch()
        advanceUntilIdle()
        assertEquals(SearchUiState(home = SearchHome(emptyList(), ListeningFavorites())), vm.uiState.value)
    }

    @Test
    fun `muestra de 10 en 10 y pide la página siguiente solo cuando se acaba lo recibido`() = runTest(dispatcher) {
        val songs = List(25) { Song("u$it", "Canción $it", "Artista", 200) }
        var pagesRequested = 0
        repository.results = { songs.take(20) }
        repository.nextPage = {
            pagesRequested++
            SongPage(songs.drop(20), next = null)
        }
        val vm = SearchViewModel(repository, listening, settings)
        vm.onQueryChange("soda")
        advanceUntilIdle()
        assertEquals(SearchResults.Success(songs.take(10), canLoadMore = true), vm.uiState.value.results)

        vm.onLoadMore()
        advanceUntilIdle()
        assertEquals(SearchResults.Success(songs.take(20), canLoadMore = true), vm.uiState.value.results)
        assertEquals(0, pagesRequested)

        vm.onLoadMore()
        advanceUntilIdle()
        assertEquals(SearchResults.Success(songs, canLoadMore = false), vm.uiState.value.results)
        assertEquals(1, pagesRequested)
    }

    @Test
    fun `si falla la página siguiente la lista queda igual y se puede reintentar`() = runTest(dispatcher) {
        val songs = List(10) { Song("u$it", "Canción $it", "Artista", 200) }
        repository.results = { songs }
        var online = false
        repository.nextPage = { if (online) SongPage(listOf(Song("x", "X", "Artista", 200)), next = null) else error("sin red") }
        val vm = SearchViewModel(repository, listening, settings)
        vm.onQueryChange("soda")
        advanceUntilIdle()

        vm.onLoadMore()
        advanceUntilIdle()
        assertEquals(SearchResults.Success(songs, canLoadMore = true, loadMoreFailed = true), vm.uiState.value.results)

        online = true
        vm.onLoadMore()
        advanceUntilIdle()
        assertEquals(SearchResults.Success(songs + Song("x", "X", "Artista", 200)), vm.uiState.value.results)
    }

    @Test
    fun `lo reciente y lo favorito llegan al estado y se conservan al cerrar la búsqueda`() = runTest(dispatcher) {
        val favorites = ListeningFavorites(listOf(Song("t", "Hit", "Artista", -1) to 3), listOf(Artist("Artista", null, 3)))
        val recent = listOf(Song("r", "Soda", "Soda Stereo", 1))
        val vm = SearchViewModel(repository, listening, settings)
        listening.flow.value = recent
        listening.favoritesFlow.value = favorites
        advanceUntilIdle()
        assertEquals(SearchHome(recent, favorites), vm.uiState.value.home)

        vm.onOpenSearch()
        vm.onCloseSearch()
        assertEquals(SearchHome(recent, favorites), vm.uiState.value.home)
    }

    @Test
    fun `marcar sobrevive a otra busqueda y salir de la pestana o cerrar lo suelta`() = runTest(dispatcher) {
        val vm = SearchViewModel(repository, listening, settings)
        val a = Song("a", "A", "Artista", 200)
        val b = Song("b", "B", "Artista", 200)
        vm.onToggleSelected(a)
        vm.onToggleSelected(b)
        vm.onToggleSelected(a)
        assertEquals(listOf(b), vm.uiState.value.selected.values.toList())
        vm.onQueryChange("otra")
        advanceUntilIdle()
        assertEquals(true, vm.uiState.value.isSelecting)
        vm.onLeaveTab()
        assertEquals(false, vm.uiState.value.isSelecting)
        vm.onToggleSelected(a)
        vm.onCloseSearch()
        assertEquals(false, vm.uiState.value.isSelecting)
    }

    @Test
    fun `las recientes que coinciden se sugieren mientras se escribe y se van al lanzarse la busqueda`() = runTest(dispatcher) {
        settings.recent.value = listOf("Soda Stereo", "Shakira", "sodas", "soda", "Sodastereo", "Bad Bunny", "a soda b", "soda x")
        val vm = SearchViewModel(repository, listening, settings)
        vm.onOpenSearch()
        vm.onQueryChange("sod")
        runCurrent()
        // Contienen lo escrito, la más nueva primero y como mucho 5.
        assertEquals(listOf("Soda Stereo", "sodas", "soda", "Sodastereo", "a soda b"), vm.uiState.value.suggestions)

        vm.onQueryChange("soda")
        runCurrent()
        // La idéntica no se sugiere.
        assertEquals(listOf("Soda Stereo", "sodas", "Sodastereo", "a soda b", "soda x"), vm.uiState.value.suggestions)

        advanceUntilIdle()
        assertEquals(emptyList<String>(), vm.uiState.value.suggestions)

        // Sigue escribiendo: vuelven las que coinciden, sin distinguir mayúsculas.
        vm.onQueryChange("sodaS")
        assertEquals(listOf("Sodastereo"), vm.uiState.value.suggestions)

        vm.onLeaveTab()
        vm.onQueryChange("so")
        assertEquals(emptyList<String>(), vm.uiState.value.suggestions)
    }

    @Test
    fun `guardar la busqueda la pone primera sin repetirla y no guarda textos cortos`() = runTest(dispatcher) {
        settings.recent.value = listOf("Shakira", "Soda Stereo")
        val vm = SearchViewModel(repository, listening, settings)
        vm.onQueryChange("  soda stereo ")
        vm.onSaveSearch()
        vm.onQueryChange("a")
        vm.onSaveSearch()
        advanceUntilIdle()
        assertEquals(listOf("soda stereo", "Shakira"), settings.recent.value)
        assertEquals(listOf("soda stereo", "Shakira"), vm.uiState.value.recentSearches)
    }
}
