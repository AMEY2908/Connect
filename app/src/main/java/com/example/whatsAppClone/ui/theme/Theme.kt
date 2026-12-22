package com.example.whatsAppClone.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import android.content.Context
import android.app.Activity
import androidx.core.view.WindowCompat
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
    primary = Color(0xFF86DCCE), onPrimary = Color(0xFF003A33),
    primaryContainer = Color(0xFF194B48), onPrimaryContainer = Color(0xFFE1FFF9),
    secondary = Color(0xFFB2D5D0), secondaryContainer = Color(0xFF304D50),
    onSecondaryContainer = Color(0xFFD9FFFA),
    background = Color(0xFF111819), onBackground = Color(0xFFE6EEEE),
    surface = Color(0xFF161F21), onSurface = Color(0xFFE6EEEE),
    surfaceVariant = Color(0xFF263235), onSurfaceVariant = Color(0xFFBCCDCB),
    surfaceContainer = Color(0xFF1D282A), surfaceContainerHigh = Color(0xFF243032),
    surfaceContainerHighest = Color(0xFF2B383A), surfaceContainerLow = Color(0xFF192325),
    surfaceTint = Color(0xFF86DCCE), surfaceDim = Color(0xFF101819),
    surfaceBright = Color(0xFF344143), surfaceContainerLowest = Color(0xFF0B1213),
    tertiary = Color(0xFFADCBF8), onTertiary = Color(0xFF103153),
    outline = Color(0xFF899D9C), outlineVariant = Color(0xFF3A4A4C)
)

class DisplayOptions(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("connect_display", Context.MODE_PRIVATE)
    var mode by mutableStateOf(prefs.getString("mode", "System") ?: "System")
        private set
    var previews by mutableStateOf(prefs.getBoolean("previews", true))
        private set

    fun choose(value: String) {
        mode = value
        prefs.edit().putString("mode", value).apply()
    }
    fun showPreviews(value: Boolean) {
        previews = value
        prefs.edit().putBoolean("previews", value).apply()
    }
}

val LocalDisplay = staticCompositionLocalOf<DisplayOptions> { error("Connect theme required") }

@Composable
fun WhatsAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val options = remember(context) { DisplayOptions(context) }
    val dark = when (options.mode) {
        "Dark" -> true
        "Light" -> false
        else -> darkTheme
    }
    SideEffect {
        (context as? Activity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    CompositionLocalProvider(LocalDisplay provides options) {
        MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme,
            typography = Typography, content = content)
    }
}
