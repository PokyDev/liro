package com.liro.ui.theme

import androidx.compose.ui.graphics.Color

// Paleta de marca. Solo se usa aquí y en Theme.kt: los composables leen MaterialTheme.colorScheme.*
val Charcoal = Color(0xFF1D1E22)
val Slate = Color(0xFF94A3BB)
val Mint = Color(0xFF5EF0BB)

// Derivados para el tema oscuro
val OffWhite = Color(0xFFEEF0F4)
val CharcoalLowest = Color(0xFF17181B)
val CharcoalLow = Color(0xFF232428)
val CharcoalContainer = Color(0xFF2A2C32)
val CharcoalHigh = Color(0xFF33353C)
val CharcoalHighest = Color(0xFF3C3F47)
val CharcoalOutlineVariant = Color(0xFF3E434D)
val SlateLight = Color(0xFFCBD5E3) // texto secundario sobre una imagen: deja usar un velo más ligero que Slate
val MintDark = Color(0xFF006C4C) // Mint legible sobre fondo claro (inversePrimary del snackbar en oscuro)

// Derivados para el tema claro
val White = Color(0xFFFFFFFF)
val Cloud = Color(0xFFF5F7FA)
val CloudLow = Color(0xFFEFF2F6)
val CloudContainer = Color(0xFFE9EDF2)
val CloudHigh = Color(0xFFE3E8EE)
val CloudHighest = Color(0xFFDDE3EA)
val SlateDark = Color(0xFF5B6B84) // texto secundario en claro: 5.4:1 sobre blanco
