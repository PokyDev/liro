package com.liro.ui.feature.search

import com.liro.data.remote.youtube.YoutubeDataSource
import com.liro.data.local.db.dao.ChartDao
import com.liro.data.local.db.dao.PlayDao
import com.liro.data.repository.ChartRepository
import com.liro.data.repository.ListeningRepository
import com.liro.data.repository.SongRepository
import com.liro.model.Chart
import com.liro.model.ChartArtist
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
    }

    /** Ranking guardado en [flow]; [refresh] hace lo que diga [onRefresh]. */
    private inner class FakeCharts : ChartRepository(unused<ChartDao>(), YoutubeDataSource(OkHttpClient())) {
        val flow = MutableStateFlow(Chart())
        var onRefresh: suspend () -> Unit = {}
        override val chart: Flow<Chart> get() = flow
        override suspend fun refresh() = onRefresh()
    }

    private val listening = FakeListening()
    private val charts = FakeCharts()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `busca una sola vez cuando se deja de escribir`() = runTest(dispatcher) {
        val vm = SearchViewModel(repository, listening, charts)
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
        val vm = SearchViewModel(repository, listening, charts)
        vm.onQueryChange(" a ")
        advanceUntilIdle()
        assertEquals(emptyList<String>(), repository.queries)
        assertEquals(SearchResults.Idle, vm.uiState.value.results)
    }

    @Test
    fun `sin resultados da Empty y un fallo da Error que se puede reintentar`() = runTest(dispatcher) {
        val vm = SearchViewModel(repository, listening, charts)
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
        val vm = SearchViewModel(repository, listening, charts)
        vm.onOpenSearch()
        vm.onQueryChange("soda")
        advanceUntilIdle()

        vm.onLeaveTab()
        assertEquals(false, vm.uiState.value.isSearchOpen)
        assertEquals("soda", vm.uiState.value.query)

        vm.onOpenSearch()
        vm.onCloseSearch()
        advanceUntilIdle()
        assertEquals(SearchUiState(home = SearchHome(emptyList(), Chart())), vm.uiState.value)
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
        val vm = SearchViewModel(repository, listening, charts)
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
        repository.nextPage = { error("sin red") }
        val vm = SearchViewModel(repository, listening, charts)
        vm.onQueryChange("soda")
        advanceUntilIdle()

        vm.onLoadMore()
        advanceUntilIdle()
        assertEquals(SearchResults.Success(songs, canLoadMore = true), vm.uiState.value.results)
    }

    @Test
    fun `lo reciente y el ranking llegan al estado y se conservan al cerrar la búsqueda`() = runTest(dispatcher) {
        val chart = Chart(listOf(Song("t", "Hit", "Artista", -1)), listOf(ChartArtist("Artista", null, 10)))
        val recent = listOf(Song("r", "Soda", "Soda Stereo", 1))
        val vm = SearchViewModel(repository, listening, charts)
        listening.flow.value = recent
        charts.flow.value = chart
        advanceUntilIdle()
        assertEquals(SearchHome(recent, chart, isChartLoading = false), vm.uiState.value.home)

        vm.onOpenSearch()
        vm.onCloseSearch()
        assertEquals(SearchHome(recent, chart, isChartLoading = false), vm.uiState.value.home)
    }

    @Test
    fun `sin red el ranking guardado sigue y deja de cargar`() = runTest(dispatcher) {
        val saved = Chart(listOf(Song("t", "Hit", "Artista", -1)))
        charts.flow.value = saved
        var refreshed = false
        charts.onRefresh = { refreshed = true; error("sin red") }
        val vm = SearchViewModel(repository, listening, charts)
        advanceUntilIdle()
        assertEquals(true, refreshed)
        assertEquals(saved, vm.uiState.value.home.chart)
        assertEquals(false, vm.uiState.value.home.isChartLoading)
    }
}
