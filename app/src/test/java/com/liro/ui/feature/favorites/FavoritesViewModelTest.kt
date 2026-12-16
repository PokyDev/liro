package com.liro.ui.feature.favorites

import com.liro.data.local.db.dao.FavoriteDao
import com.liro.data.repository.FavoritesRepository
import com.liro.model.Song
import com.liro.ui.components.DOWNLOAD_CONFIRM_MS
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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class FavoritesViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    private class FakeFavorites : FavoritesRepository(
        Proxy.newProxyInstance(FavoriteDao::class.java.classLoader, arrayOf(FavoriteDao::class.java)) { _, _, _ -> error("no se usa") } as FavoriteDao,
    ) {
        val urls = MutableStateFlow(emptySet<String>())
        override val favoriteUrls: Flow<Set<String>> get() = urls
        override suspend fun add(song: Song) { urls.value += song.url }
        override suspend fun remove(url: String) { urls.value -= url }
    }

    private val song = Song("u1", "Tití me preguntó", "Bad Bunny", 243)

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `marcar la añade y desmarcar pide confirmar`() = runTest(dispatcher) {
        val repo = FakeFavorites()
        val vm = FavoritesViewModel(repo)
        vm.onFavoriteClick(song)
        runCurrent()
        assertEquals(setOf("u1"), vm.uiState.value.urls)

        vm.onFavoriteClick(song)
        runCurrent()
        assertEquals(song, vm.uiState.value.removing)
        assertEquals(setOf("u1"), repo.urls.value) // aún no se quita

        vm.onConfirmRemove()
        advanceUntilIdle()
        assertNull(vm.uiState.value.removing)
        assertEquals(emptySet<String>(), vm.uiState.value.urls)
    }

    @Test
    fun `sin confirmar a tiempo se cancela y sigue favorita`() = runTest(dispatcher) {
        val repo = FakeFavorites().apply { urls.value = setOf("u1") }
        val vm = FavoritesViewModel(repo)
        runCurrent()
        vm.onFavoriteClick(song)
        advanceTimeBy(DOWNLOAD_CONFIRM_MS - 1L)
        assertEquals(song, vm.uiState.value.removing)
        advanceTimeBy(2)
        assertNull(vm.uiState.value.removing)
        assertEquals(setOf("u1"), vm.uiState.value.urls)
    }
}
