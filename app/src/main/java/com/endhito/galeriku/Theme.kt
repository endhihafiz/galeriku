package com.endhito.galeriku

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// A · Putih Lapang (terang) / B · Gelap Sinematik — palet sama persis v1.6
private val LightColors = lightColorScheme(
    primary = Color(0xFF2563EB), onPrimary = Color.White,
    primaryContainer = Color(0xFFEEF3F9), onPrimaryContainer = Color(0xFF111827),
    background = Color(0xFFF8FAFC), onBackground = Color(0xFF111827),
    surface = Color.White, onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFEEF3F9), onSurfaceVariant = Color(0xFF5B6472),
    outline = Color(0xFFE2E8F0), outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFE11D48), onError = Color.White,
    secondaryContainer = Color(0xFFDBEAFE), onSecondaryContainer = Color(0xFF1E3A8A)
)
private val DarkColors = darkColorScheme(
    primary = Color(0xFFFBBF24), onPrimary = Color(0xFF1A1405),
    primaryContainer = Color(0xFF212E42), onPrimaryContainer = Color(0xFFF8FAFC),
    background = Color(0xFF0F141B), onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF182130), onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF212E42), onSurfaceVariant = Color(0xFF9AA7B8),
    outline = Color(0xFF26334A), outlineVariant = Color(0xFF26334A),
    error = Color(0xFFE11D48), onError = Color.White,
    secondaryContainer = Color(0xFF212E42), onSecondaryContainer = Color(0xFFFBBF24)
)

@Composable
fun GaleriKuTheme(mode: String, content: @Composable () -> Unit) {
    val dark = when (mode) { "gelap" -> true; "terang" -> false; else -> isSystemInDarkTheme() }
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
}
