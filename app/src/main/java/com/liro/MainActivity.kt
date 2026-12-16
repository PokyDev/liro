package com.liro

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liro.ui.feature.settings.SettingsViewModel
import com.liro.ui.feature.update.UpdateRoute
import com.liro.ui.feature.update.UpdateViewModel
import com.liro.ui.navigation.LiroNavHost
import com.liro.ui.theme.LiroTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    /** Se llegó desde la notificación del reproductor: hay que abrir el detalle. */
    private var openPlayerRequest by mutableStateOf(false)

    private val update: UpdateViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIntent(intent)
        enableEdgeToEdge()
        keepSplashUntilUpdateChecked()
        setContent {
            val settings: SettingsViewModel = hiltViewModel()
            val state by settings.uiState.collectAsStateWithLifecycle()
            // Hasta leer el tema guardado no se dibuja nada (un frame): así no parpadea el otro tema.
            val darkTheme = state.darkTheme ?: return@setContent
            LiroTheme(darkTheme = darkTheme) {
                Box {
                    LiroNavHost(
                        darkTheme = darkTheme,
                        onToggleTheme = settings::onToggleTheme,
                        openPlayerRequest = openPlayerRequest,
                        onOpenPlayerHandled = { openPlayerRequest = false },
                    )
                    UpdateRoute(update)
                }
            }
        }
    }

    /**
     * El splash del sistema sigue mientras no se dibuja el primer frame: se retiene hasta saber si hay versión nueva
     * (como mucho 2 s, lo limita [UpdateViewModel]). Patrón de la plataforma, sin la librería core-splashscreen.
     */
    private fun keepSplashUntilUpdateChecked() {
        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (!update.ready.value) return false
                content.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        })
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent) {
        if (intent.getBooleanExtra(EXTRA_OPEN_PLAYER, false)) openPlayerRequest = true
    }

    companion object {
        const val EXTRA_OPEN_PLAYER = "com.liro.OPEN_PLAYER"
    }
}
