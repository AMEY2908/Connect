package com.example.whatsAppClone.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val ConnectBlue = Color(0xFF2563EB)
private val LightScheme = lightColorScheme(
    primary = ConnectBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE9FF),
    onPrimaryContainer = Color(0xFF143A79),
    secondary = Color(0xFF536A95),
    surface = Color.White,
    surfaceVariant = Color(0xFFF0F4FA),
    background = Color(0xFFF8FAFF),
    onBackground = Color(0xFF111827),
    onSurface = Color(0xFF111827)
)
private val DarkScheme = darkColorScheme(
    primary = Color(0xFF90B4FF),
    onPrimary = Color(0xFF123B83),
    primaryContainer = Color(0xFF17417A),
    onPrimaryContainer = Color(0xFFDAE7FF),
    secondary = Color(0xFFB7C8E8),
    background = Color(0xFF101827),
    surface = Color(0xFF172236),
    surfaceVariant = Color(0xFF253449)
)

@Composable
fun WhatsAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    // Keep a stable Connect colour identity instead of device-dependent dynamic colours.
    MaterialTheme(colorScheme = if (darkTheme) DarkScheme else LightScheme,
        typography = Typography, content = content)
}
