package com.liro.ui.feature.library

import com.liro.data.local.db.dao.SongDao
import com.liro.data.local.db.entity.SongEntity
import com.liro.data.repository.DownloadRepository
import com.liro.model.DownloadState
import com.liro.model.Song
import com.liro.model.StorageInfo
import com.liro.ui.components.DOWNLOAD_CONFIRM_MS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import javax.inject.Provider

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    private object NoDao : SongDao {
        override fun observeAll(): Flow<List<SongEntity>> = error("no se usa")
        override suspend fun get(url: String): SongEntity? = error("no se usa")
        override suspend fun insert(song: SongEntity) = error("no se usa")
        override suspend fun delete(url: String) = error("no se usa")
    }

    /** Repositorio falso: anota cada descarga pedida y expone los estados que diga [states]. */
    private class FakeDownloads : DownloadRepository(NoDao, Provider { error("no se usa") }, Provider { error("no se usa") }) {
        val downloaded = mutableListOf<Pair<String, Boolean>>()
        val statesFlow = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
        override val songs: Flow<List<Song>> get() = flowOf(emptyList())
        override val states: Flow<Map<String, DownloadState>> get() = statesFlow
        override val storage: Flow<StorageInfo> get() = flowOf(STORAGE)
        val deleted = mutableListOf<String>()
        val cancelled = mutableListOf<String>()
        override fun download(song: Song, retry: Boolean) {
            downloaded += song.url to retry
        }
        override suspend fun delete(songUrl: String) {
            deleted += songUrl
        }
        override fun cancel(songUrl: String) {
            cancelled += songUrl
        }
    }

    private val repository = FakeDownloads()
    private val a = Song("a", "A", "Artista", 200)
    private val b = Song("b", "B", "Artista", 200)

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `el primer toque arma y el segundo descarga`() = runTest(dispatcher) {
        val vm = LibraryViewModel(repository)
        vm.onDownloadClick(a)
        assertEquals("a", vm.uiState.value.armedUrl)
        assertEquals(emptyList<Pair<String, Boolean>>(), repository.downloaded)
        vm.onDownloadClick(a)
        assertNull(vm.uiState.value.armedUrl)
        assertEquals(listOf("a" to false), repository.downloaded)
    }

    @Test
    fun `sin segundo toque se desarma a los 3 s`() = runTest(dispatcher) {
        val vm = LibraryViewModel(repository)
        vm.onDownloadClick(a)
        advanceTimeBy(DOWNLOAD_CONFIRM_MS - 1L)
        runCurrent()
        assertEquals("a", vm.uiState.value.armedUrl)
        advanceTimeBy(2)
        runCurrent()
        assertNull(vm.uiState.value.armedUrl)
        vm.onDownloadClick(a) // vuelve a armar, no descarga
        assertEquals(emptyList<Pair<String, Boolean>>(), repository.downloaded)
    }

    @Test
    fun `tocar otro boton cambia cual esta armado y reinicia la cuenta`() = runTest(dispatcher) {
        val vm = LibraryViewModel(repository)
        vm.onDownloadClick(a)
        advanceTimeBy(2_000)
        vm.onDownloadClick(b)
        assertEquals("b", vm.uiState.value.armedUrl)
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals("b", vm.uiState.value.armedUrl) // la cuenta de A no desarma a B
        vm.onDownloadClick(b)
        assertEquals(listOf("b" to false), repository.downloaded)
    }

    @Test
    fun `en curso o descargada no hace nada y un fallo se reintenta`() = runTest(dispatcher) {
        val vm = LibraryViewModel(repository)
        repository.statesFlow.value = mapOf("a" to DownloadState.Done, "b" to DownloadState.Failed)
        runCurrent()
        vm.onDownloadClick(a)
        assertNull(vm.uiState.value.armedUrl)
        vm.onDownloadClick(b)
        vm.onDownloadClick(b)
        assertEquals(listOf("b" to true), repository.downloaded)
    }

    @Test
    fun `borrar pide dos toques y sin el segundo se desarma`() = runTest(dispatcher) {
        val vm = LibraryViewModel(repository)
        vm.onDeleteClick(a)
        assertEquals("a", vm.uiState.value.armedDeleteUrl)
        advanceTimeBy(DOWNLOAD_CONFIRM_MS + 1L)
        runCurrent()
        assertNull(vm.uiState.value.armedDeleteUrl)
        vm.onDeleteClick(a)
        vm.onDeleteClick(a)
        runCurrent()
        assertNull(vm.uiState.value.armedDeleteUrl)
        assertEquals(listOf("a"), repository.deleted)
    }

    @Test
    fun `armar borrar desarma descargar y al reves`() = runTest(dispatcher) {
        val vm = LibraryViewModel(repository)
        vm.onDownloadClick(a)
        vm.onDeleteClick(b)
        assertNull(vm.uiState.value.armedUrl)
        assertEquals("b", vm.uiState.value.armedDeleteUrl)
        vm.onDownloadClick(a) // vuelve a armar, no descarga
        assertNull(vm.uiState.value.armedDeleteUrl)
        assertEquals(emptyList<Pair<String, Boolean>>(), repository.downloaded)
        runCurrent()
        assertEquals(emptyList<String>(), repository.deleted)
    }

    @Test
    fun `cancelar no pide confirmacion`() = runTest(dispatcher) {
        val vm = LibraryViewModel(repository)
        vm.onCancelDownload(a)
        assertEquals(listOf("a"), repository.cancelled)
    }

    @Test
    fun `expone la carpeta y el espacio`() = runTest(dispatcher) {
        val vm = LibraryViewModel(repository)
        runCurrent()
        assertEquals(STORAGE, vm.uiState.value.storage)
    }

    private companion object {
        val STORAGE = StorageInfo("/songs", songsBytes = 10, freeBytes = 50, totalBytes = 100)
    }
}
