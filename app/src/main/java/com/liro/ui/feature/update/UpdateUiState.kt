package com.liro.ui.feature.update

import android.net.Uri

/** Pantalla de actualización. El progreso de la descarga va aparte ([UpdateViewModel.downloaded]): cambia muy rápido. */
sealed interface UpdateUiState {
    /** Sin pantalla: no hay versión nueva, se ignoró o ya se cerró. */
    data object Hidden : UpdateUiState
    data class Available(val version: String, val sizeBytes: Long) : UpdateUiState
    data class Downloading(val version: String, val sizeBytes: Long) : UpdateUiState
    data class Verifying(val version: String) : UpdateUiState
    /** Android aún no deja a Liro instalar apps: hay que permitirlo en Ajustes. */
    data class NeedsPermission(val version: String) : UpdateUiState
    /** Se abre el instalador del sistema con [apk]. */
    data class Installing(val version: String, val apk: Uri) : UpdateUiState
    /** Se volvió del instalador sin instalar (cancelado o Back): se puede reabrir sin descargar otra vez. */
    data class InstallPending(val version: String, val apk: Uri) : UpdateUiState
    data class Failed(val version: String) : UpdateUiState
    data class Success(val version: String) : UpdateUiState
}
