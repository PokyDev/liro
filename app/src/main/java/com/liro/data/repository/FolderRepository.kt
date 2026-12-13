package com.liro.data.repository

import com.liro.data.local.db.dao.FolderDao
import com.liro.data.local.db.entity.FolderEntity
import com.liro.model.Folder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Carpetas de la Biblioteca y qué hay en cada una. Solo toca Room: los archivos no se mueven nunca.
 * Una canción está en una sola carpeta; eliminar una carpeta sube su contenido a la que la contenía.
 */
@Singleton
open class FolderRepository @Inject constructor(private val dao: FolderDao) {

    open val folders: Flow<List<Folder>>
        get() = dao.observeAll().map { list -> list.map { Folder(it.id, it.name, it.parentId) } }

    /** false si el nombre queda vacío al limpiarlo o ya hay una hermana con ese nombre (sin distinguir mayúsculas). */
    open suspend fun create(name: String, parentId: Long = Folder.ROOT): Boolean {
        val clean = cleanFolderName(name).trim()
        if (clean.isEmpty()) return false
        return dao.insert(FolderEntity(name = clean, createdAt = System.currentTimeMillis(), parentId = parentId)) != -1L
    }

    open suspend fun moveSongs(urls: Set<String>, folderId: Long) = dao.moveSongs(urls, folderId)

    /**
     * Mueve las carpetas a [parentId]. No mueve una carpeta dentro de sí misma o de una descendiente, ni una cuyo
     * nombre ya exista en el destino. Devuelve cuántas movió.
     */
    open suspend fun move(ids: Set<Long>, parentId: Long): Int {
        val all = dao.all().associateBy { it.id }
        val parents = all.mapValues { it.value.parentId }
        return ids.count { id ->
            val folder = all[id] ?: return@count false
            !isInside(parentId, id, parents) && dao.move(id, parentId, folder.name) == 1
        }
    }

    /** Sus canciones y subcarpetas suben a la carpeta que la contenía. */
    open suspend fun delete(ids: Set<Long>) = dao.deleteKeepingContents(ids)

    companion object {
        /**
         * Lo que se puede escribir como nombre: sin caracteres de control (saltos de línea incluidos), sin espacios
         * repetidos ni al inicio, y como mucho [Folder.MAX_NAME_LENGTH]. El espacio final se conserva para poder seguir
         * escribiendo; [create] lo recorta.
         */
        fun cleanFolderName(raw: String): String = raw
            .map { if (it.isISOControl() || it.isWhitespace()) ' ' else it }
            .joinToString("")
            .replace(Regex(" {2,}"), " ")
            .trimStart()
            .take(Folder.MAX_NAME_LENGTH)
            .let { if (it.lastOrNull()?.isHighSurrogate() == true) it.dropLast(1) else it } // sin medio emoji al cortar

        /** [folder] es [ancestor] o está dentro de ella, a cualquier profundidad. [parents]: id → parentId. */
        fun isInside(folder: Long, ancestor: Long, parents: Map<Long, Long>): Boolean =
            generateSequence(folder) { parents[it] }.take(parents.size + 1).any { it == ancestor }
    }
}
