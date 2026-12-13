package com.liro.ui.feature.settings

data class SettingsUiState(
    /** null hasta leerlo de DataStore: la app no se dibuja con un tema y salta al otro. */
    val darkTheme: Boolean? = null,
    val alwaysAutoNext: Boolean = false,
)
