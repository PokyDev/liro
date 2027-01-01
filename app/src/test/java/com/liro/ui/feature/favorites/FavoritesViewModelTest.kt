package com.liro.ui.feature.favorites

import com.liro.data.local.db.dao.FavoriteDao
import com.liro.data.local.db.dao.PlaylistDao
import com.liro.data.repository.FavoritesRepository
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.liro.data.repository.PlaylistRepository
import com.liro.data.repository.SettingsRepository
import com.liro.model.Playlist
import com.liro.model.Song
import com.liro.ui.components.DOWNLOAD_CONFIRM_MS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class FavoritesViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    private inline fun <reified T> unused(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, _, _ -> error("no se usa") } as T

    private class FakeFavorites : FavoritesRepository(unusedDao()) {
        val list = MutableStateFlow(emptyList<Song>())
        override val favoriteUrls: Flow<Set<String>> get() = list.map { songs -> songs.mapTo(HashSet()) { it.url } }
        override val songs: Flow<List<Song>> get() = list
        override suspend fun add(song: Song) { list.value += song }
        override suspend fun reorder(urls: List<String>) { list.value = urls.map { url -> list.value.first { it.url == url } } }
        override suspend fun remove(url: String) = remove(setOf(url))
        override suspend fun remove(urls: Set<String>) { list.value = list.value.filter { it.url !in urls } }

        companion object {
            fun unusedDao(): FavoriteDao =
                Proxy.newProxyInstance(FavoriteDao::class.java.classLoader, arrayOf(FavoriteDao::class.java)) { _, _, _ -> error("no se usa") } as FavoriteDao
        }
    }

    /** Listas en memoria: lo que importa aquí es qué pide el ViewModel, no el SQL. */
    private inner class FakePlaylists(private val favorites: FakeFavorites) : PlaylistRepository(unused<PlaylistDao>()) {
        val names = MutableStateFlow(mapOf<Long, String>())
        val content = MutableStateFlow(mapOf<Long, List<String>>())
        override val songs: Flow<Map<Long, List<Song>>>
            get() = content.map { c -> c.mapValues { (_, urls) -> urls.map { url -> favorites.list.value.first { it.url == url } } } }
        override val playlists: Flow<List<Playlist>>
            get() = names.map { n -> n.map { (id, name) -> Playlist(id, name, content.value[id].orEmpty().size) } }
        override suspend fun create(name: String): Boolean {
            names.value += (names.value.size + 1L) to name
            return true
        }
        override suspend fun add(urls: List<String>, playlistId: Long): Int {
            val present = content.value[playlistId].orEmpty()
            val fresh = urls.filter { it !in present }
            content.value += playlistId to present + fresh
            return fresh.size
        }
        override suspend fun reorder(playlistId: Long, urls: List<String>) { content.value += playlistId to urls }
        override suspend fun removeFrom(playlistId: Long, urls: Set<String>) {
            content.value += playlistId to content.value[playlistId].orEmpty().filter { it !in urls }
        }
        override suspend fun delete(ids: Set<Long>) {
            names.value -= ids
            content.value -= ids
        }
    }

    private val song = Song("u1", "Tití me preguntó", "Bad Bunny", 243)
    private val three = (1..3).map { Song("u$it", "Canción $it", "Artista", 200) }

    /** Ajustes en memoria: sin DataStore. */
    private class FakeSettings : SettingsRepository(NoDataStore) {
        val heroExpanded = MutableStateFlow(true)
        override val favoritesHeroExpanded: Flow<Boolean> get() = heroExpanded
        override suspend fun setFavoritesHeroExpanded(expanded: Boolean) { heroExpanded.value = expanded }
    }

    private object NoDataStore : DataStore<Preferences> {
        override val data: Flow<Preferences> get() = error("no se usa")
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = error("no se usa")
    }

    private val settings = FakeSettings()

    private fun viewModel(favorites: FakeFavorites = FakeFavorites()) = FavoritesViewModel(favorites, FakePlaylists(favorites), settings)

    @Test
    fun `minimizar la cabecera cambia al momento y se recuerda`() = runTest(dispatcher) {
        val vm = viewModel()
        runCurrent()
        vm.onToggleHero()
        assertEquals(false, vm.uiState.value.heroExpanded)
        runCurrent()
        assertEquals(false, settings.heroExpanded.value)
        vm.onToggleHero()
        runCurrent()
        assertEquals(true, settings.heroExpanded.value)
    }

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `marcar la añade y desmarcar pide confirmar`() = runTest(dispatcher) {
        val repo = FakeFavorites()
        val vm = viewModel(repo)
        vm.onFavoriteClick(song)
        runCurrent()
        assertEquals(setOf("u1"), vm.uiState.value.urls)

        vm.onFavoriteClick(song)
        runCurrent()
        assertEquals(song, vm.uiState.value.removing)
        assertEquals(listOf(song), repo.list.value) // aún no se quita

        vm.onConfirmRemove()
        advanceUntilIdle()
        assertNull(vm.uiState.value.removing)
        assertEquals(emptySet<String>(), vm.uiState.value.urls)
    }

    @Test
    fun `sin confirmar a tiempo se cancela y sigue favorita`() = runTest(dispatcher) {
        val repo = FakeFavorites().apply { list.value = listOf(song) }
        val vm = viewModel(repo)
        runCurrent()
        vm.onFavoriteClick(song)
        advanceTimeBy(DOWNLOAD_CONFIRM_MS - 1L)
        assertEquals(song, vm.uiState.value.removing)
        advanceTimeBy(2)
        assertNull(vm.uiState.value.removing)
        assertEquals(setOf("u1"), vm.uiState.value.urls)
    }

    @Test
    fun `canciones y listas no se marcan a la vez`() = runTest(dispatcher) {
        val vm = viewModel(FakeFavorites().apply { list.value = three })
        vm.onPlaylistNameChange("Gym")
        vm.onCreatePlaylistClick()
        vm.onCreatePlaylistClick()
        runCurrent()
        val gym = vm.uiState.value.playlists.single()
        assertEquals(FavoritesNotice.PlaylistCreated("Gym"), vm.uiState.value.notice)

        vm.onToggleSelected(three[0])
        vm.onTogglePlaylistSelected(gym)
        assertEquals(emptySet<String>(), vm.uiState.value.selectedUrls)
        vm.onToggleSelected(three[1])
        assertEquals(emptySet<Long>(), vm.uiState.value.selectedPlaylistIds)
    }

    @Test
    fun `añadir a una lista sigue el orden de la vista, sin repetir, y la cancion sigue favorita`() = runTest(dispatcher) {
        val favorites = FakeFavorites().apply { list.value = three }
        val vm = viewModel(favorites)
        vm.onPlaylistNameChange("Gym")
        vm.onCreatePlaylistClick()
        vm.onCreatePlaylistClick()
        runCurrent()
        vm.onToggleSelected(three[2])
        vm.onToggleSelected(three[0])
        vm.onAddSelected(1)
        runCurrent()
        assertEquals(FavoritesNotice.Added(2, "Gym"), vm.uiState.value.notice)
        assertEquals(listOf("u1", "u3"), vm.uiState.value.playlistSongs[1L]!!.map { it.url })
        assertEquals(3, vm.uiState.value.songs!!.size)

        vm.onStartDrag(three[0])
        vm.onAddSelected(1)
        runCurrent()
        assertEquals(FavoritesNotice.Added(0, "Gym"), vm.uiState.value.notice)
    }

    @Test
    fun `las favoritas se reordenan al momento y una nueva va al final`() = runTest(dispatcher) {
        val favorites = FakeFavorites().apply { list.value = three }
        val vm = viewModel(favorites)
        runCurrent()
        vm.onReorder(listOf("u3", "u1", "u2"))
        assertEquals(listOf("u3", "u1", "u2"), vm.uiState.value.visibleSongs!!.map { it.url })
        runCurrent()
        assertEquals(listOf("u3", "u1", "u2"), favorites.list.value.map { it.url })
        vm.onFavoriteClick(Song("u4", "Nueva", "Artista", 200))
        runCurrent()
        assertEquals(listOf("u3", "u1", "u2", "u4"), vm.uiState.value.visibleSongs!!.map { it.url })
    }

    @Test
    fun `dentro de una lista se reordena y quitar pide dos toques y solo la saca de la lista`() = runTest(dispatcher) {
        val favorites = FakeFavorites().apply { list.value = three }
        val vm = viewModel(favorites)
        vm.onPlaylistNameChange("Gym")
        vm.onCreatePlaylistClick()
        vm.onCreatePlaylistClick()
        runCurrent()
        three.forEach(vm::onToggleSelected)
        vm.onAddSelected(1)
        runCurrent()
        vm.onOpenPlaylist(vm.uiState.value.playlists.single())

        vm.onReorder(listOf("u3", "u1", "u2"))
        runCurrent()
        assertEquals(listOf("u3", "u1", "u2"), vm.uiState.value.visibleSongs!!.map { it.url })

        vm.onToggleSelected(three[0])
        vm.onRemoveSelectedClick()
        assertTrue(vm.uiState.value.removeArmed)
        vm.onRemoveSelectedClick()
        runCurrent()
        assertEquals(listOf("u3", "u2"), vm.uiState.value.visibleSongs!!.map { it.url })
        assertEquals(FavoritesNotice.RemovedFromPlaylist(1, "Gym"), vm.uiState.value.notice)
        assertEquals(3, favorites.list.value.size)
    }

    @Test
    fun `quitar de favoritas desde la pestaña, sin confirmar a tiempo, no quita nada`() = runTest(dispatcher) {
        val favorites = FakeFavorites().apply { list.value = three }
        val vm = viewModel(favorites)
        runCurrent()
        vm.onToggleSelected(three[1])
        vm.onRemoveSelectedClick()
        advanceTimeBy(DOWNLOAD_CONFIRM_MS + 1L)
        vm.onRemoveSelectedClick() // vuelve a armar, no quita
        runCurrent()
        assertEquals(3, favorites.list.value.size)
        vm.onRemoveSelectedClick()
        runCurrent()
        assertEquals(listOf("u1", "u3"), favorites.list.value.map { it.url })
        assertEquals(FavoritesNotice.Removed(1), vm.uiState.value.notice)
        assertEquals(emptySet<String>(), vm.uiState.value.selectedUrls)
    }
}
