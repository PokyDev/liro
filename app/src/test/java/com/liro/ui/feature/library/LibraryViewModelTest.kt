package com.liro.ui.feature.library

import com.liro.data.local.db.dao.FolderDao
import com.liro.data.local.db.dao.SongDao
import com.liro.data.local.db.dao.SongPosition
import com.liro.data.local.db.entity.FolderEntity
import com.liro.data.local.db.entity.SongEntity
import com.liro.data.repository.DownloadRepository
import com.liro.data.repository.FolderRepository
import com.liro.model.Folder
import com.liro.data.repository.SettingsRepository
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.liro.model.DownloadState
import com.liro.model.Song
import com.liro.model.SongLocation
import com.liro.model.StorageInfo
import com.liro.ui.components.DOWNLOAD_CONFIRM_MS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
        override suspend fun positions(): List<SongPosition> = error("no se usa")
        override suspend fun setPosition(url: String, position: Long) = error("no se usa")
    }

    /** Repositorio falso: anota cada descarga pedida y expone los estados que diga [states]. */
    private class FakeDownloads : DownloadRepository(NoDao, Provider { error("no se usa") }, Provider { error("no se usa") }) {
        val downloaded = mutableListOf<Pair<String, Boolean>>()
        val statesFlow = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
        val songsFlow = MutableStateFlow<List<Song>>(emptyList())
        val locationsFlow = MutableStateFlow<Map<String, SongLocation>>(emptyMap())
        override val songs: Flow<List<Song>> get() = songsFlow
        /** Como un Room que no avisa: lo nuevo solo se ve al volver a leer. */
        var roomMissesChanges = false
        override val locations: Flow<Map<String, SongLocation>> get() = if (roomMissesChanges) flow { emit(locationsFlow.value) } else locationsFlow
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
        val reordered = mutableListOf<List<String>>()
        override suspend fun reorder(urls: List<String>) {
            reordered += urls
        }
        override fun cancel(songUrl: String) {
            cancelled += songUrl
        }
    }

    private val repository = FakeDownloads()
    private val a = Song("a", "A", "Artista", 200)
    private val b = Song("b", "B", "Artista", 200)

    /** Ajustes en memoria: sin DataStore. */
    private class FakeSettings : SettingsRepository(NoDataStore) {
        val expanded = MutableStateFlow(true)
        override val storageExpanded: Flow<Boolean> get() = expanded
        override suspend fun setStorageExpanded(expanded: Boolean) {
            this.expanded.value = expanded
        }
    }

    private object NoDataStore : DataStore<Preferences> {
        override val data: Flow<Preferences> get() = error("no se usa")
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = error("no se usa")
    }

    private val settings = FakeSettings()

    private object NoFolderDao : FolderDao {
        override fun observeAll(): Flow<List<FolderEntity>> = error("no se usa")
        override suspend fun all(): List<FolderEntity> = error("no se usa")
        override suspend fun insert(folder: FolderEntity): Long = error("no se usa")
        override suspend fun move(id: Long, parentId: Long, name: String): Int = error("no se usa")
        override suspend fun moveSongs(urls: Set<String>, folderId: Long) = error("no se usa")
        override suspend fun moveAllSongs(from: Long, to: Long) = error("no se usa")
        override suspend fun delete(id: Long) = error("no se usa")
    }

    /**
     * Carpetas en memoria: crear añade al flujo (rechaza repetidos entre hermanas como la base), borrar sube el
     * contenido al padre, mover cambia el padre (sin ciclos) o la carpeta de las canciones en [locations].
     */
    private class FakeFolders(val locations: MutableStateFlow<Map<String, SongLocation>>) : FolderRepository(NoFolderDao) {
        val foldersFlow = MutableStateFlow<List<Folder>>(emptyList())
        override val folders: Flow<List<Folder>> get() = foldersFlow
        override suspend fun create(name: String, parentId: Long): Boolean {
            if (foldersFlow.value.any { it.parentId == parentId && it.name.equals(name, ignoreCase = true) }) return false
            foldersFlow.value = listOf(Folder(foldersFlow.value.size + 1L, name, parentId)) + foldersFlow.value
            return true
        }
        override suspend fun delete(ids: Set<Long>) {
            ids.forEach { id ->
                val parent = foldersFlow.value.firstOrNull { it.id == id }?.parentId ?: return@forEach
                foldersFlow.value = foldersFlow.value.filter { it.id != id }.map { if (it.parentId == id) it.copy(parentId = parent) else it }
                locations.value = locations.value.mapValues { (_, l) -> if (l.folderId == id) l.copy(folderId = parent) else l }
            }
        }
        override suspend fun moveSongs(urls: Set<String>, folderId: Long) {
            locations.value += urls.associateWith { SongLocation(folderId, locations.value[it]?.bytes ?: 0) }
        }
        override suspend fun move(ids: Set<Long>, parentId: Long): Int {
            val parents = foldersFlow.value.associate { it.id to it.parentId }
            val movable = ids.filter { !isInside(parentId, it, parents) }
            foldersFlow.value = foldersFlow.value.map { if (it.id in movable) it.copy(parentId = parentId) else it }
            return movable.size
        }
    }

    private val folders = FakeFolders(repository.locationsFlow)
    private val f1 = Folder(1, "Bus")
    private val f2 = Folder(2, "Gym")

    private fun newVm() = LibraryViewModel(repository, folders, settings)

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `el primer toque arma y el segundo descarga`() = runTest(dispatcher) {
        val vm = newVm()
        vm.onDownloadClick(a)
        assertEquals("a", vm.uiState.value.armedUrl)
        assertEquals(emptyList<Pair<String, Boolean>>(), repository.downloaded)
        vm.onDownloadClick(a)
        assertNull(vm.uiState.value.armedUrl)
        assertEquals(listOf("a" to false), repository.downloaded)
    }

    @Test
    fun `sin segundo toque se desarma a los 3 s`() = runTest(dispatcher) {
        val vm = newVm()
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
        val vm = newVm()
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
    fun `descargar lo marcado arma, luego descarga solo lo que falta y avisa`() = runTest(dispatcher) {
        val vm = newVm()
        val c = Song("c", "C", "Artista", 200)
        repository.statesFlow.value = mapOf("a" to DownloadState.Done, "b" to DownloadState.Failed)
        runCurrent()
        assertEquals(false, vm.onDownloadSelectedClick(listOf(a, b, c)))
        assertEquals(true, vm.uiState.value.downloadSelectedArmed)
        assertEquals(emptyList<Pair<String, Boolean>>(), repository.downloaded)
        assertEquals(true, vm.onDownloadSelectedClick(listOf(a, b, c)))
        assertEquals(false, vm.uiState.value.downloadSelectedArmed)
        assertEquals(listOf("b" to true, "c" to false), repository.downloaded)
        assertEquals(LibraryNotice.DownloadsStarted(2), vm.uiState.value.notice)
    }

    @Test
    fun `descargar lo marcado se desarma a los 3 s`() = runTest(dispatcher) {
        val vm = newVm()
        vm.onDownloadSelectedClick(listOf(a))
        advanceTimeBy(DOWNLOAD_CONFIRM_MS + 1L)
        runCurrent()
        assertEquals(false, vm.uiState.value.downloadSelectedArmed)
        assertEquals(false, vm.onDownloadSelectedClick(listOf(a))) // vuelve a armar, no descarga
        assertEquals(emptyList<Pair<String, Boolean>>(), repository.downloaded)
    }

    @Test
    fun `en curso o descargada no hace nada y un fallo se reintenta`() = runTest(dispatcher) {
        val vm = newVm()
        repository.statesFlow.value = mapOf("a" to DownloadState.Done, "b" to DownloadState.Failed)
        runCurrent()
        vm.onDownloadClick(a)
        assertNull(vm.uiState.value.armedUrl)
        vm.onDownloadClick(b)
        vm.onDownloadClick(b)
        assertEquals(listOf("b" to true), repository.downloaded)
    }


    @Test
    fun `marcar la primera entra en seleccion y un toque marca o desmarca`() = runTest(dispatcher) {
        repository.songsFlow.value = listOf(a, b)
        val vm = newVm()
        runCurrent()
        vm.onToggleSelected(a)
        assertEquals(setOf("a"), vm.uiState.value.selectedUrls)
        vm.onToggleSelected(b)
        assertEquals(setOf("a", "b"), vm.uiState.value.selectedUrls)
        vm.onToggleSelected(a)
        vm.onToggleSelected(b)
        assertFalse(vm.uiState.value.isSelecting) // sin ninguna marcada se sale del modo
    }

    @Test
    fun `eliminar pide dos toques y sin el segundo no borra nada`() = runTest(dispatcher) {
        repository.songsFlow.value = listOf(a, b)
        val vm = newVm()
        runCurrent()
        vm.onToggleSelected(a)
        vm.onDeleteSelectedClick()
        assertTrue(vm.uiState.value.deleteArmed)
        advanceTimeBy(DOWNLOAD_CONFIRM_MS + 1L)
        runCurrent()
        assertFalse(vm.uiState.value.deleteArmed)
        assertEquals(setOf("a"), vm.uiState.value.selectedUrls) // la selección se conserva
        assertEquals(emptyList<String>(), repository.deleted)
    }

    @Test
    fun `el segundo toque borra todas las marcadas y avisa`() = runTest(dispatcher) {
        repository.songsFlow.value = listOf(a, b)
        val vm = newVm()
        runCurrent()
        vm.onToggleSelected(a)
        vm.onToggleSelected(b)
        vm.onDeleteSelectedClick()
        vm.onDeleteSelectedClick()
        runCurrent()
        assertEquals(setOf("a", "b"), repository.deleted.toSet())
        assertFalse(vm.uiState.value.isSelecting)
        assertFalse(vm.uiState.value.deleteArmed)
        assertEquals(LibraryNotice.SongsDeleted(2), vm.uiState.value.notice)
        vm.onNoticeShown()
        assertNull(vm.uiState.value.notice)
    }

    @Test
    fun `armar eliminar desarma descargar y al reves`() = runTest(dispatcher) {
        repository.songsFlow.value = listOf(a, b)
        val vm = newVm()
        runCurrent()
        vm.onDownloadClick(a)
        vm.onToggleSelected(b)
        vm.onDeleteSelectedClick()
        assertNull(vm.uiState.value.armedUrl)
        vm.onDownloadClick(a) // vuelve a armar, no descarga
        assertFalse(vm.uiState.value.deleteArmed)
        assertEquals(emptyList<Pair<String, Boolean>>(), repository.downloaded)
    }

    @Test
    fun `una cancion que desaparece deja de estar seleccionada`() = runTest(dispatcher) {
        repository.songsFlow.value = listOf(a, b)
        val vm = newVm()
        runCurrent()
        vm.onToggleSelected(a)
        vm.onToggleSelected(b)
        repository.songsFlow.value = listOf(b)
        runCurrent()
        assertEquals(setOf("b"), vm.uiState.value.selectedUrls)
    }

    @Test
    fun `limpiar la seleccion sale del modo`() = runTest(dispatcher) {
        repository.songsFlow.value = listOf(a)
        val vm = newVm()
        runCurrent()
        vm.onToggleSelected(a)
        vm.onClearSelection()
        assertFalse(vm.uiState.value.isSelecting)
    }

    @Test
    fun `plegar el almacenamiento se guarda`() = runTest(dispatcher) {
        val vm = newVm()
        runCurrent()
        assertTrue(vm.uiState.value.storageExpanded)
        vm.onToggleStorage()
        runCurrent()
        assertFalse(vm.uiState.value.storageExpanded)
        assertFalse(settings.expanded.value)
    }
    @Test
    fun `cancelar no pide confirmacion`() = runTest(dispatcher) {
        val vm = newVm()
        vm.onCancelDownload(a)
        assertEquals(listOf("a"), repository.cancelled)
    }

    @Test
    fun `expone la carpeta y el espacio`() = runTest(dispatcher) {
        val vm = newVm()
        runCurrent()
        assertEquals(STORAGE, vm.uiState.value.storage)
    }

    private companion object {
        val STORAGE = StorageInfo("/songs", songsBytes = 10, freeBytes = 50, totalBytes = 100)
    }

    @Test
    fun `crear carpeta pide dos toques y avisa`() = runTest(dispatcher) {
        val vm = newVm()
        runCurrent()
        vm.onFolderNameChange("  Para  el\nbus ")
        assertEquals("Para el bus ", vm.uiState.value.folderName) // limpio al escribir; el espacio final se recorta al crear
        vm.onCreateFolderClick()
        assertTrue(vm.uiState.value.createArmed)
        assertEquals(emptyList<Folder>(), folders.foldersFlow.value)
        vm.onCreateFolderClick()
        runCurrent()
        assertEquals(listOf("Para el bus"), vm.uiState.value.folders.map { it.name })
        assertEquals(LibraryNotice.FolderCreated("Para el bus"), vm.uiState.value.notice)
        assertEquals("", vm.uiState.value.folderName)
        assertFalse(vm.uiState.value.createArmed)
    }

    @Test
    fun `crear se desarma a los 3 s o al cambiar el nombre`() = runTest(dispatcher) {
        val vm = newVm()
        vm.onFolderNameChange("Gym")
        vm.onCreateFolderClick()
        advanceTimeBy(DOWNLOAD_CONFIRM_MS + 1L)
        runCurrent()
        assertFalse(vm.uiState.value.createArmed)
        vm.onCreateFolderClick()
        vm.onFolderNameChange("Gym2")
        assertFalse(vm.uiState.value.createArmed)
        vm.onCreateFolderClick() // vuelve a armar, no crea
        runCurrent()
        assertEquals(emptyList<Folder>(), folders.foldersFlow.value)
    }

    @Test
    fun `nombre vacio o repetido no arma`() = runTest(dispatcher) {
        folders.foldersFlow.value = listOf(f2)
        val vm = newVm()
        runCurrent()
        vm.onFolderNameChange("   ")
        vm.onCreateFolderClick()
        assertFalse(vm.uiState.value.createArmed)
        vm.onFolderNameChange("gym")
        assertTrue(vm.uiState.value.folderNameTaken)
        vm.onCreateFolderClick()
        assertFalse(vm.uiState.value.createArmed)
    }

    @Test
    fun `cerrar el menu descarta el nombre y desarma`() = runTest(dispatcher) {
        val vm = newVm()
        vm.onFolderNameChange("Gym")
        vm.onCreateFolderClick()
        vm.onCreateMenuDismiss()
        assertEquals("", vm.uiState.value.folderName)
        assertFalse(vm.uiState.value.createArmed)
    }

    @Test
    fun `canciones y carpetas no se marcan a la vez`() = runTest(dispatcher) {
        repository.songsFlow.value = listOf(a)
        folders.foldersFlow.value = listOf(f1, f2)
        val vm = newVm()
        runCurrent()
        vm.onToggleFolderSelected(f1)
        vm.onToggleFolderSelected(f2)
        assertEquals(setOf(1L, 2L), vm.uiState.value.selectedFolderIds)
        vm.onToggleSelected(a)
        assertEquals(emptySet<Long>(), vm.uiState.value.selectedFolderIds)
        assertEquals(setOf("a"), vm.uiState.value.selectedUrls)
        vm.onToggleFolderSelected(f1)
        assertEquals(emptySet<String>(), vm.uiState.value.selectedUrls)
        assertTrue(vm.uiState.value.isSelecting)
        vm.onToggleFolderSelected(f1)
        assertFalse(vm.uiState.value.isSelecting)
    }

    @Test
    fun `la pulsacion larga marca y no desmarca`() = runTest(dispatcher) {
        repository.songsFlow.value = listOf(a, b)
        val vm = newVm()
        runCurrent()
        vm.onStartDrag(a)
        assertEquals(setOf("a"), vm.uiState.value.selectedUrls)
        vm.onStartDrag(a)
        vm.onStartDrag(b)
        assertEquals(setOf("a", "b"), vm.uiState.value.selectedUrls)
    }

    @Test
    fun `eliminar lo marcado borra solo las carpetas`() = runTest(dispatcher) {
        repository.songsFlow.value = listOf(a)
        folders.foldersFlow.value = listOf(f1, f2)
        val vm = newVm()
        runCurrent()
        vm.onToggleFolderSelected(f1)
        vm.onDeleteSelectedClick()
        vm.onDeleteSelectedClick()
        runCurrent()
        assertEquals(listOf(f2), folders.foldersFlow.value)
        assertEquals(emptyList<String>(), repository.deleted)
        assertEquals(LibraryNotice.FoldersDeleted(1), vm.uiState.value.notice)
        assertFalse(vm.uiState.value.isSelecting)
    }

    // --- Carpetas con contenido ---

    private val rock = Folder(3, "Rock", parentId = 2) // dentro de Gym

    @Test
    fun `abrir una carpeta muestra solo lo suyo y Back sube`() = runTest(dispatcher) {
        val vm = newVm()
        repository.songsFlow.value = listOf(a, b)
        repository.locationsFlow.value = mapOf("a" to SongLocation(2, 10))
        folders.foldersFlow.value = listOf(f1, f2, rock)
        runCurrent()
        assertEquals(listOf(f1, f2), vm.uiState.value.visibleFolders)
        assertEquals(listOf(b), vm.uiState.value.visibleSongs)
        vm.onOpenFolder(f2)
        assertEquals(listOf(rock), vm.uiState.value.visibleFolders)
        assertEquals(listOf(a), vm.uiState.value.visibleSongs)
        vm.onOpenFolder(rock)
        assertEquals(listOf(f2, rock), vm.uiState.value.path)
        vm.onFolderBack()
        assertEquals(2L, vm.uiState.value.currentFolderId)
        vm.onFolderBack()
        assertEquals(Folder.ROOT, vm.uiState.value.currentFolderId)
    }

    @Test
    fun `abrir una carpeta suelta la seleccion`() = runTest(dispatcher) {
        val vm = newVm()
        repository.songsFlow.value = listOf(a)
        folders.foldersFlow.value = listOf(f1)
        runCurrent()
        vm.onToggleSelected(a)
        vm.onOpenFolder(f1)
        assertFalse(vm.uiState.value.isSelecting)
    }

    @Test
    fun `crear dentro de una carpeta y el nombre solo choca entre hermanas`() = runTest(dispatcher) {
        val vm = newVm()
        folders.foldersFlow.value = listOf(f2)
        runCurrent()
        vm.onOpenFolder(f2)
        vm.onFolderNameChange("gym")
        assertFalse(vm.uiState.value.folderNameTaken)
        vm.onCreateFolderClick()
        vm.onCreateFolderClick()
        runCurrent()
        assertEquals(2L, folders.foldersFlow.value.first { it.name == "gym" }.parentId)
    }

    @Test
    fun `mover canciones las cambia de carpeta, suelta la seleccion y avisa`() = runTest(dispatcher) {
        val vm = newVm()
        repository.songsFlow.value = listOf(a, b)
        folders.foldersFlow.value = listOf(f1, f2)
        runCurrent()
        vm.onToggleSelected(a)
        vm.onToggleSelected(b)
        vm.onMoveSelected(2)
        runCurrent()
        assertFalse(vm.uiState.value.isSelecting)
        assertEquals(emptyList<Song>(), vm.uiState.value.visibleSongs)
        assertEquals(listOf(a, b), vm.uiState.value.songsIn(2))
        assertEquals(LibraryNotice.Moved(2, folders = false, folderName = "Gym"), vm.uiState.value.notice)
    }

    @Test
    fun `reordenar una carpeta no mueve las de otras, suelta la marca y se guarda`() = runTest(dispatcher) {
        val vm = newVm()
        val c = Song("c", "C", "Artista", 200)
        repository.songsFlow.value = listOf(a, b, c)
        repository.locationsFlow.value = mapOf("b" to SongLocation(1, 0))
        folders.foldersFlow.value = listOf(f1)
        runCurrent()
        vm.onStartDrag(c)
        vm.onReorder(listOf("c", "a"))
        assertEquals(listOf(c, b, a), vm.uiState.value.songs)
        assertEquals(listOf(c, a), vm.uiState.value.visibleSongs)
        assertFalse(vm.uiState.value.isSelecting)
        runCurrent()
        assertEquals(listOf(listOf("c", "a")), repository.reordered)
    }

    @Test
    fun `mover a la raiz avisa sin nombre`() = runTest(dispatcher) {
        val vm = newVm()
        repository.songsFlow.value = listOf(a)
        repository.locationsFlow.value = mapOf("a" to SongLocation(1, 0))
        folders.foldersFlow.value = listOf(f1)
        runCurrent()
        vm.onOpenFolder(f1)
        vm.onToggleSelected(a)
        assertEquals(listOf(com.liro.ui.components.MoveTarget(Folder.ROOT, null, 0)), vm.uiState.value.moveTargets)
        vm.onMoveSelected(Folder.ROOT)
        runCurrent()
        assertEquals(LibraryNotice.Moved(1, folders = false, folderName = null), vm.uiState.value.notice)
        assertEquals(listOf(a), vm.uiState.value.songsIn(Folder.ROOT))
    }

    @Test
    fun `una carpeta no se puede mover dentro de si misma ni de una descendiente`() = runTest(dispatcher) {
        val vm = newVm()
        folders.foldersFlow.value = listOf(f1, f2, rock)
        runCurrent()
        vm.onToggleFolderSelected(f2)
        // Ni Gym ni Rock (dentro de Gym) son destino; la raíz tampoco: ya está ahí.
        assertEquals(listOf(1L), vm.uiState.value.moveTargets.map { it.id })
        vm.onMoveSelected(3)
        runCurrent()
        assertEquals(Folder.ROOT, folders.foldersFlow.value.first { it.id == 2L }.parentId)
        assertNull(vm.uiState.value.notice)
    }

    @Test
    fun `mover carpetas avisa con el numero de carpetas`() = runTest(dispatcher) {
        val vm = newVm()
        folders.foldersFlow.value = listOf(f1, f2)
        runCurrent()
        vm.onToggleFolderSelected(f1)
        vm.onMoveSelected(2)
        runCurrent()
        assertEquals(2L, folders.foldersFlow.value.first { it.id == 1L }.parentId)
        assertEquals(LibraryNotice.Moved(1, folders = true, folderName = "Gym"), vm.uiState.value.notice)
    }

    @Test
    fun `arrastrar una fila sin marcar la marca y desmarca el otro tipo`() = runTest(dispatcher) {
        val vm = newVm()
        repository.songsFlow.value = listOf(a, b)
        folders.foldersFlow.value = listOf(f1)
        runCurrent()
        vm.onToggleFolderSelected(f1)
        vm.onStartDrag(a)
        assertEquals(setOf("a"), vm.uiState.value.selectedUrls)
        assertEquals(emptySet<Long>(), vm.uiState.value.selectedFolderIds)
        vm.onStartDrag(a) // ya marcada: sigue marcada
        assertEquals(setOf("a"), vm.uiState.value.selectedUrls)
    }

    @Test
    fun `eliminar la carpeta abierta vuelve a la raiz y su contenido sube`() = runTest(dispatcher) {
        val vm = newVm()
        repository.songsFlow.value = listOf(a)
        repository.locationsFlow.value = mapOf("a" to SongLocation(2, 0))
        folders.foldersFlow.value = listOf(f2, rock)
        runCurrent()
        vm.onOpenFolder(f2)
        folders.delete(setOf(2))
        runCurrent()
        assertEquals(Folder.ROOT, vm.uiState.value.currentFolderId)
        assertEquals(listOf(a), vm.uiState.value.visibleSongs)
        assertEquals(listOf(rock.copy(parentId = Folder.ROOT)), vm.uiState.value.visibleFolders)
    }

    @Test
    fun `la tarjeta cuenta lo que ocupa la carpeta con sus subcarpetas`() = runTest(dispatcher) {
        val vm = newVm()
        repository.songsFlow.value = listOf(a, b)
        repository.locationsFlow.value = mapOf("a" to SongLocation(3, 100), "b" to SongLocation(2, 20))
        folders.foldersFlow.value = listOf(f2, rock)
        runCurrent()
        vm.onOpenFolder(f2)
        assertEquals(120L, vm.uiState.value.shownStorage?.songsBytes)
        assertEquals(FolderContent(songs = 1, folders = 1), vm.uiState.value.contentOf(f2))
    }

    @Test
    fun `arrastrando sobre la flecha sube un nivel sin soltar lo marcado`() = runTest(dispatcher) {
        val vm = newVm()
        repository.songsFlow.value = listOf(a)
        repository.locationsFlow.value = mapOf("a" to SongLocation(3, 0))
        folders.foldersFlow.value = listOf(f2, rock)
        runCurrent()
        vm.onOpenFolder(f2)
        vm.onOpenFolder(rock)
        vm.onStartDrag(a)
        vm.onDragUp()
        assertEquals(2L, vm.uiState.value.currentFolderId)
        assertEquals(setOf("a"), vm.uiState.value.selectedUrls)
        vm.onDragUp()
        assertEquals(Folder.ROOT, vm.uiState.value.currentFolderId)
        vm.onMoveSelected(Folder.ROOT)
        runCurrent()
        assertEquals(listOf(a), vm.uiState.value.visibleSongs)
    }

    @Test
    fun `deslizar hacia abajo vuelve a leer aunque Room no avise`() = runTest(dispatcher) {
        repository.roomMissesChanges = true
        repository.songsFlow.value = listOf(a)
        repository.locationsFlow.value = mapOf("a" to SongLocation(1, 0))
        folders.foldersFlow.value = listOf(f1)
        val vm = newVm()
        runCurrent()
        assertEquals(emptyList<Song>(), vm.uiState.value.visibleSongs)
        repository.locationsFlow.value = emptyMap() // cambia en la base, sin aviso
        runCurrent()
        assertEquals(emptyList<Song>(), vm.uiState.value.visibleSongs)
        vm.onRefresh()
        runCurrent()
        assertTrue(vm.uiState.value.refreshing)
        assertEquals(listOf(a), vm.uiState.value.visibleSongs)
        advanceTimeBy(LibraryViewModel.REFRESH_MIN_MS + 1)
        assertFalse(vm.uiState.value.refreshing)
    }

    @Test
    fun `mover vuelve a leer aunque Room no avise`() = runTest(dispatcher) {
        repository.roomMissesChanges = true
        repository.songsFlow.value = listOf(a, b)
        repository.locationsFlow.value = mapOf("a" to SongLocation(1, 0), "b" to SongLocation(1, 0))
        folders.foldersFlow.value = listOf(f1)
        val vm = newVm()
        runCurrent()
        vm.onOpenFolder(f1)
        vm.onToggleSelected(a)
        vm.onToggleSelected(b)
        vm.onMoveSelected(Folder.ROOT)
        runCurrent()
        assertEquals(emptyList<Song>(), vm.uiState.value.visibleSongs)
        vm.onFolderBack()
        assertEquals(listOf(a, b), vm.uiState.value.visibleSongs)
    }

    @Test
    fun `una carpeta abierta que ya no existe se muestra como la raiz`() {
        val state = LibraryUiState(songs = listOf(a), folders = listOf(f1), openedFolderId = 99, storage = STORAGE)
        assertEquals(Folder.ROOT, state.currentFolderId)
        assertEquals(listOf(a), state.visibleSongs)
        assertEquals(STORAGE, state.shownStorage)
    }
}
