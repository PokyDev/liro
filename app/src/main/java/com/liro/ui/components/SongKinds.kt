package com.liro.ui.components

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liro.data.repository.SongKindRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Qué canciones son video: lo pone `LiroNavHost` y cada [SongItem] mira la suya y avisa de que se ve ([onShown]). */
class SongKinds(val videoUrls: State<Set<String>> = mutableStateOf(emptySet()), val onShown: (String) -> Unit = {})

val LocalSongKinds = staticCompositionLocalOf { SongKinds() }

/** Junta las canciones que se van viendo y pregunta por ellas en grupo, no de una en una. */
@HiltViewModel
class SongKindsViewModel @Inject constructor(private val repository: SongKindRepository) : ViewModel() {

    val videoUrls: StateFlow<Set<String>> = repository.videoUrls.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private val shown = Channel<String>(Channel.UNLIMITED)

    init {
        viewModelScope.launch {
            for (first in shown) {
                delay(BATCH_MS)
                val urls = mutableSetOf(first)
                while (true) urls += shown.tryReceive().getOrNull() ?: break
                repository.resolve(urls)
            }
        }
    }

    fun onShown(url: String) {
        shown.trySend(url)
    }

    private companion object {
        const val BATCH_MS = 150L
    }
}
