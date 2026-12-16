package com.liro.data.repository

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.liro.data.remote.github.UpdateDataSource
import com.liro.model.AppRelease
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Qué mostrar al arrancar. */
sealed interface UpdateCheck {
    data object None : UpdateCheck
    data class Available(val release: AppRelease) : UpdateCheck
    /** Se instaló la versión que Liro descargó en el arranque anterior. */
    data class JustUpdated(val version: String) : UpdateCheck
}

/**
 * Comprueba, descarga y prepara la instalación de la última release de GitHub. Instalarla la hace el instalador del
 * sistema, que cierra Liro: por eso se guarda la versión pendiente y el éxito se anuncia en el siguiente arranque.
 */
@Singleton
class UpdateRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val source: UpdateDataSource,
    private val settings: SettingsRepository,
) {
    val installedVersion: String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    private val apkFile get() = File(context.cacheDir, "update/liro.apk")

    suspend fun check(): UpdateCheck {
        val pending = settings.pendingUpdateVersion.first()
        if (pending != null) {
            settings.setPendingUpdateVersion(null)
            apkFile.delete()
        }
        val release = runCatching { source.latestRelease() }.getOrNull()
        return decideUpdate(installedVersion, pending, release)
    }

    suspend fun download(release: AppRelease, onProgress: (Long) -> Unit) {
        apkFile.delete()
        source.download(release.apkUrl, apkFile, onProgress)
    }

    /** Que el archivo sea Liro y la versión anunciada; la firma la comprueba el instalador del sistema. */
    suspend fun verify(release: AppRelease): Boolean = withContext(Dispatchers.IO) {
        val info = context.packageManager.getPackageArchiveInfo(apkFile.path, 0)
        info?.packageName == RELEASE_PACKAGE && info.versionName == release.version
    }

    /** Antes de abrir el instalador: el siguiente arranque sabrá si la instalación llegó a hacerse. */
    suspend fun markPending(release: AppRelease) = settings.setPendingUpdateVersion(release.version)

    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun apkUri(): Uri = FileProvider.getUriForFile(context, "${context.packageName}.update", apkFile)

    private companion object {
        /** El APK de GitHub es siempre la release, también cuando se actualiza desde la debug (com.liro.debug). */
        const val RELEASE_PACKAGE = "com.liro"
    }
}

/** Pura, para los tests: la marca de "recién actualizada" gana; si no, hay aviso cuando la release no es la instalada. */
fun decideUpdate(installed: String, pending: String?, release: AppRelease?): UpdateCheck = when {
    pending != null && pending == installed -> UpdateCheck.JustUpdated(installed)
    release != null && release.version != installed -> UpdateCheck.Available(release)
    else -> UpdateCheck.None
}
