package io.github.nero8eye.kuchizeedel.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import io.github.nero8eye.kuchizeedel.data.settings.ThemeMode

private val LightColors = lightColorScheme(
    primary = Color(0xFFB5452B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBD1),
    onPrimaryContainer = Color(0xFF3B0900),
    secondary = Color(0xFF77574E),
    secondaryContainer = Color(0xFFFFDBD1),
    tertiary = Color(0xFF6C5D2F),
    background = Color(0xFFFFF8F6),
    surface = Color(0xFFFFF8F6)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFB4A1),
    onPrimary = Color(0xFF5F1604),
    primaryContainer = Color(0xFF8F2F17),
    onPrimaryContainer = Color(0xFFFFDBD1),
    secondary = Color(0xFFE7BDB2),
    secondaryContainer = Color(0xFF5D4037),
    tertiary = Color(0xFFD8C58D)
)

/** Colors offered for shopping lists. */
val ListColors: List<Long> = listOf(
    0xFFB5452BL, 0xFFD08A1FL, 0xFF5E8C31L, 0xFF2E7D6BL,
    0xFF2F6FB5L, 0xFF6A4FB5L, 0xFFB5407AL, 0xFF6D6D6DL
)

@Composable
fun KuchizeedelTheme(themeMode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val colors = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dark -> dynamicDarkColorScheme(context)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> dynamicLightColorScheme(context)
        dark -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = colors, content = content)
}
