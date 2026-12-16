package com.liro.ui.feature.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liro.data.repository.UpdateCheck
import com.liro.data.repository.UpdateRepository
import com.liro.model.AppRelease
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * Ámbito de la Activity: la comprueba una vez por arranque y retiene el splash del sistema hasta decidir ([ready]),
 * como mucho [CHECK_TIMEOUT_MS]. Una respuesta más tardía se descarta para no tapar la app mientras se usa.
 */
@HiltViewModel
class UpdateViewModel @Inject constructor(private val repository: UpdateRepository) : ViewModel() {

    private val _uiState = MutableStateFlow<UpdateUiState>(UpdateUiState.Hidden)
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    /** Bytes descargados del APK. */
    private val _downloaded = MutableStateFlow(0L)
    val downloaded: StateFlow<Long> = _downloaded.asStateFlow()

    private var release: AppRelease? = null
    private var job: Job? = null

    init {
        viewModelScope.launch {
            val check = withTimeoutOrNull(CHECK_TIMEOUT_MS) { repository.check() }
            _uiState.value = when (check) {
                is UpdateCheck.Available -> {
                    release = check.release
                    UpdateUiState.Available(check.release.version, check.release.apkSize)
                }
                is UpdateCheck.JustUpdated -> UpdateUiState.Success(check.version)
                UpdateCheck.None, null -> UpdateUiState.Hidden
            }
            _ready.value = true
        }
    }

    fun onUpdate() {
        val release = release ?: return
        job?.cancel()
        job = viewModelScope.launch {
            _downloaded.value = 0L
            _uiState.value = UpdateUiState.Downloading(release.version, release.apkSize)
            try {
                repository.download(release) { _downloaded.value = it }
                _uiState.value = UpdateUiState.Verifying(release.version)
                if (!repository.verify(release)) {
                    _uiState.value = UpdateUiState.Failed(release.version)
                    return@launch
                }
                repository.markPending(release)
                install(release)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.value = UpdateUiState.Failed(release.version)
            }
        }
    }

    /** Volvió de Ajustes: si ya se permite, sigue solo; si no, se queda pidiéndolo. */
    fun onPermissionReturned() {
        release?.let(::install)
    }

    /** Volvió del instalador sin que Android cerrara Liro: no se instaló. */
    fun onInstallerReturned() {
        val state = _uiState.value as? UpdateUiState.Installing ?: return
        _uiState.value = UpdateUiState.InstallPending(state.version, state.apk)
    }

    fun onInstallAgain() {
        val state = _uiState.value as? UpdateUiState.InstallPending ?: return
        _uiState.value = UpdateUiState.Installing(state.version, state.apk)
    }

    /** Ignorar, Ahora no y Entendido: la pantalla se desvanece y queda la app. */
    fun onDismiss() {
        job?.cancel()
        _uiState.value = UpdateUiState.Hidden
    }

    private fun install(release: AppRelease) {
        _uiState.value = if (repository.canInstall()) {
            UpdateUiState.Installing(release.version, repository.apkUri())
        } else {
            UpdateUiState.NeedsPermission(release.version)
        }
    }

    private companion object {
        const val CHECK_TIMEOUT_MS = 2_000L
    }
}
