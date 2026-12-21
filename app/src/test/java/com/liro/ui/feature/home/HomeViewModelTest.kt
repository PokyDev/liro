package com.liro.ui.feature.home

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.liro.data.local.db.dao.FavoriteDao
import com.liro.data.local.db.dao.PlayDao
import com.liro.data.remote.youtube.YoutubeDataSource
import com.liro.data.repository.FavoritesRepository
import com.liro.data.repository.HomeRepository
import com.liro.data.repository.ListeningRepository
import com.liro.data.repository.SettingsRepository
import com.liro.model.CommunityPlaylist
import com.liro.model.HomeSection
import com.liro.model.ListenedMix
import com.liro.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    private inline fun <reified T> unused(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, _, _ -> error("no se usa") } as T

    private object NoDataStore : DataStore<Preferences> {
        override val data: Flow<Preferences> get() = error("no se usa")
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = error("no se usa")
    }

    /** Inicio falso: cada sección responde lo que digan sus variables, o falla con [online] = false. */
    private inner class FakeHome : HomeRepository(YoutubeDataSource(OkHttpClient()), ListeningRepository(unused<PlayDao>()), FavoritesRepository(unused<FavoriteDao>())) {
        var online = true
        var forYou = List(20) { Song("f$it", "F$it", "A", 200) }
        override suspend fun forYou(): List<Song> = if (online) forYou else error("sin red")
        override suspend fun community(): List<CommunityPlaylist> = if (online) emptyList() else error("sin red")
        override suspend fun mixes(): ListenedMix = if (online) ListenedMix() else error("sin red")
    }

    private class FakeSettings : SettingsRepository(NoDataStore) {
        val plays = MutableStateFlow(HomeSection.entries.associateWith { 0 })
        override val homeSectionPlays: Flow<Map<HomeSection, Int>> get() = plays
        override suspend fun addHomeSectionPlay(section: HomeSection) {
            plays.value = plays.value + (section to plays.value.getValue(section) + 1)
        }
    }

    private val home = FakeHome()
    private val settings = FakeSettings()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `las secciones se ordenan por uso al recargar, no al momento`() = runTest(dispatcher) {
        val viewModel = HomeViewModel(home, settings)
        advanceUntilIdle()
        assertEquals(HomeSection.entries, viewModel.uiState.value.order)

        repeat(2) { viewModel.onPlayFrom(HomeSection.COMMUNITY) }
        viewModel.onPlayFrom(HomeSection.MIXES)
        advanceUntilIdle()
        assertEquals(HomeSection.entries, viewModel.uiState.value.order)

        viewModel.onRefresh()
        advanceUntilIdle()
        assertEquals(listOf(HomeSection.COMMUNITY, HomeSection.MIXES, HomeSection.FOR_YOU), viewModel.uiState.value.order)
        assertEquals(false, viewModel.uiState.value.refreshing)
    }

    @Test
    fun `recargar sin red conserva lo que ya se veia y sin nada avisa`() = runTest(dispatcher) {
        home.online = false
        val viewModel = HomeViewModel(home, settings)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.offline)

        home.online = true
        viewModel.onRefresh()
        advanceUntilIdle()
        assertEquals(home.forYou, (viewModel.uiState.value.forYou as SectionState.Ready).data)

        home.online = false
        viewModel.onRefresh()
        advanceUntilIdle()
        assertEquals(home.forYou, (viewModel.uiState.value.forYou as SectionState.Ready).data)
    }

    @Test
    fun `sin historial el mix queda listo y vacio, y reintentar una seccion solo carga esa`() = runTest(dispatcher) {
        val viewModel = HomeViewModel(home, settings)
        advanceUntilIdle()
        assertEquals(ListenedMix(), (viewModel.uiState.value.mixes as SectionState.Ready).data)

        home.forYou = listOf(Song("n", "Nueva", "B", 100))
        viewModel.onRetry(HomeSection.FOR_YOU)
        assertEquals(SectionState.Loading, viewModel.uiState.value.forYou)
        advanceUntilIdle()
        assertEquals(home.forYou, (viewModel.uiState.value.forYou as SectionState.Ready).data)
    }
}
