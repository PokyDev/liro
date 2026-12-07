package com.liro.ui.feature.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.liro.R
import com.liro.ui.components.EmptyState
import com.liro.ui.components.HeaderBar
import com.liro.ui.theme.LiroTheme

@Composable
fun SettingsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets.displayCutout.union(WindowInsets.ime),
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
        EmptyState(
            illustration = R.drawable.ic_empty_settings,
            title = stringResource(R.string.settings_empty_title),
            message = stringResource(R.string.settings_empty_message),
            modifier = Modifier.padding(innerPadding),
        )
    }
}

@Preview(name = "Oscuro", showSystemUi = true)
@Composable
private fun SettingsScreenPreview() {
    LiroTheme { SettingsScreen(onBack = {}) }
}
