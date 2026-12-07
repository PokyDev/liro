package com.liro.ui.feature.home

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.liro.R
import com.liro.ui.components.EmptyState
import com.liro.ui.theme.LiroTheme

// Sin estado todavía: XRoute y ViewModel llegan cuando la pestaña tenga contenido real.
@Composable
fun HomeScreen(modifier: Modifier = Modifier) {
    EmptyState(
        illustration = R.drawable.ic_empty_home,
        title = stringResource(R.string.home_empty_title),
        message = stringResource(R.string.home_empty_message),
        modifier = modifier,
    )
}

@Preview(name = "Oscuro", showSystemUi = true)
@Composable
private fun HomeScreenPreview() {
    LiroTheme {
        Surface(color = MaterialTheme.colorScheme.background) { HomeScreen() }
    }
}
