package com.liro.ui.feature.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liro.R
import com.liro.ui.components.HeaderBar
import com.liro.ui.components.ThemeIcon
import com.liro.ui.theme.LiroTheme

/** El tema llega de fuera (lo usa toda la app); el resto, del ViewModel de la Activity. */
@Composable
fun SettingsRoute(
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsScreen(
        darkTheme = darkTheme,
        alwaysAutoNext = state.alwaysAutoNext,
        onBack = onBack,
        onToggleTheme = onToggleTheme,
        onAlwaysAutoNextChange = viewModel::onAlwaysAutoNextChange,
    )
}

@Composable
fun SettingsScreen(
    darkTheme: Boolean,
    alwaysAutoNext: Boolean,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    onAlwaysAutoNextChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets.safeDrawing,
        // Misma barra que el header principal: la flecha queda donde empieza el imagotipo.
        topBar = {
            HeaderBar(Modifier.padding(start = 8.dp)) {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.back),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.settings),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        },
    ) { innerPadding ->
        Column(
            Modifier
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
        ) {
            SectionTitle(R.string.settings_section_appearance)
            // LiroTheme congela la pantalla en una captura al cambiar de tema: si cambiara ya, la onda del toque quedaría
            // a medias en la captura. El switch responde al momento y el tema cambia cuando la onda ya se expandió.
            var wantDark by remember(darkTheme) { mutableStateOf(darkTheme) }
            val currentDark by rememberUpdatedState(darkTheme)
            val scope = rememberCoroutineScope()
            SettingRow(
                title = stringResource(R.string.settings_dark_theme),
                checked = wantDark,
                onCheckedChange = { dark ->
                    wantDark = dark
                    scope.launch {
                        delay(RIPPLE_EXPAND_MS)
                        if (wantDark != currentDark) onToggleTheme() // dos toques rápidos se anulan
                    }
                },
                icon = { tint -> ThemeIcon(wantDark, tint) },
            )
            Spacer(Modifier.height(16.dp))
            SectionTitle(R.string.settings_section_playback)
            SettingRow(
                title = stringResource(R.string.settings_always_auto_next),
                description = stringResource(R.string.settings_always_auto_next_description),
                checked = alwaysAutoNext,
                onCheckedChange = onAlwaysAutoNextChange,
                icon = { tint -> Icon(painterResource(R.drawable.ic_auto_next), contentDescription = null, tint = tint) },
            )
        }
    }
}

@Composable
private fun SectionTitle(text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(horizontal = EdgePadding, vertical = 8.dp)
            .semantics { heading() },
    )
}

/** Fila entera tocable con un Switch: el icono se tiñe del acento cuando la opción está encendida. */
@Composable
private fun SettingRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: @Composable (tint: Color) -> Unit,
    description: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val tint by animateColorAsState(if (checked) colors.tertiary else colors.onSurfaceVariant, tween(200), label = "settingIcon")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = EdgePadding, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // El icono es decoración: TalkBack lee el título, la descripción y el estado del Switch.
        Box(Modifier.size(24.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
            icon(tint)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            description?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant) }
        }
        Switch(
            checked = checked,
            onCheckedChange = null, // la fila entera es el control
            colors = SwitchDefaults.colors(
                // Mint como relleno con contenido Charcoal: vale en los dos temas.
                checkedTrackColor = colors.primaryContainer,
                checkedThumbColor = colors.onPrimaryContainer,
                checkedIconColor = colors.primaryContainer,
            ),
        )
    }
}

private val EdgePadding = 16.dp

/** La onda de Material 3 tarda 225 ms en expandirse; un margen para que termine antes de la captura del tema. */
private const val RIPPLE_EXPAND_MS = 300L

@Preview(name = "Oscuro", showSystemUi = true)
@Composable
private fun SettingsScreenDarkPreview() {
    LiroTheme(darkTheme = true) { SettingsScreen(true, alwaysAutoNext = true, onBack = {}, onToggleTheme = {}, onAlwaysAutoNextChange = {}) }
}

@Preview(name = "Claro", showSystemUi = true)
@Composable
private fun SettingsScreenLightPreview() {
    LiroTheme(darkTheme = false) { SettingsScreen(false, alwaysAutoNext = false, onBack = {}, onToggleTheme = {}, onAlwaysAutoNextChange = {}) }
}
