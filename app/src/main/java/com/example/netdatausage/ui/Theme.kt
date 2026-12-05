package com.example.netdatausage.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.netdatausage.data.Preferences
import com.example.netdatausage.data.ThemeMode
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

// Light theme - clean, high contrast, professional
private val LightColors = lightColorScheme(
    primary = Color(0xFF1E3A5F),        // Deep navy
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A5F),
    secondary = Color(0xFF2563EB),      // Blue
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0E7FF),
    onSecondaryContainer = Color(0xFF1E3A8A),
    tertiary = Color(0xFF047857),       // Emerald green (>= 4.5:1 with white)
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD1FAE5),
    onTertiaryContainer = Color(0xFF064E3B),
    error = Color(0xFFDC2626),          // Red
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
    background = Color(0xFFF8FAFC),     // Slate 50
    onBackground = Color(0xFF0F172A),   // Slate 950
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9), // Slate 100
    onSurfaceVariant = Color(0xFF475569), // Slate 600
    outline = Color(0xFFCBD5E1),        // Slate 300
    outlineVariant = Color(0xFFE2E8F0), // Slate 200
    inverseSurface = Color(0xFF1E293B),
    inverseOnSurface = Color(0xFFF8FAFC),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFF1F5F9),
    surfaceContainerHighest = Color(0xFFE2E8F0),
)

// Dark theme - easy on eyes, good contrast
private val DarkColors = darkColorScheme(
    primary = Color(0xFF9FC5F8),        // Light blue
    onPrimary = Color(0xFF0F172A),
    primaryContainer = Color(0xFF1E3A5F),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF8CB4FF),
    onSecondary = Color(0xFF0F172A),
    secondaryContainer = Color(0xFF1E293B),
    onSecondaryContainer = Color(0xFFE2E8F0),
    tertiary = Color(0xFF34D399),       // Green
    onTertiary = Color(0xFF06281E),
    tertiaryContainer = Color(0xFF064E3B),
    onTertiaryContainer = Color(0xFFA7F3D0),
    error = Color(0xFFF87171),
    onError = Color(0xFF2A0808),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2),
    background = Color(0xFF0F172A),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF162236),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF24334A),
    onSurfaceVariant = Color(0xFFCBD5E1),
    outline = Color(0xFF475569),
    outlineVariant = Color(0xFF334155),
    inverseSurface = Color(0xFFF8FAFC),
    inverseOnSurface = Color(0xFF0F172A),
    surfaceContainer = Color(0xFF1E293B),
    surfaceContainerHigh = Color(0xFF24334A),
    surfaceContainerHighest = Color(0xFF334155),
)

// AMOLED theme - true pitch black for OLED screens
private val AmoledColors = darkColorScheme(
    primary = Color(0xFF9FC5F8),
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF0D1B2E),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF8CB4FF),
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF0A0A0A),
    onSecondaryContainer = Color(0xFFE2E8F0),
    tertiary = Color(0xFF34D399),
    onTertiary = Color.Black,
    tertiaryContainer = Color(0xFF032219),
    onTertiaryContainer = Color(0xFFA7F3D0),
    error = Color(0xFFF87171),
    onError = Color.Black,
    errorContainer = Color(0xFF3B0B0B),
    onErrorContainer = Color(0xFFFEE2E2),
    background = Color.Black,
    onBackground = Color.White,
    surface = Color.Black,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF070707),
    onSurfaceVariant = Color(0xFFB8C2CC),
    outline = Color(0xFF262626),
    outlineVariant = Color(0xFF1A1A1A),
    inverseSurface = Color.White,
    inverseOnSurface = Color.Black,
    surfaceContainer = Color.Black,
    surfaceContainerHigh = Color(0xFF070707),
    surfaceContainerHighest = Color(0xFF121212),
)

@Composable
fun NetTheme(content: @Composable () -> Unit) {
    val themeMode by remember {
        Preferences.state.map { it.theme }.distinctUntilChanged()
    }.collectAsState(initial = Preferences.current().theme)
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }
    val colors = when (themeMode) {
        ThemeMode.SYSTEM -> if (systemDark) DarkColors else LightColors
        ThemeMode.LIGHT -> LightColors
        ThemeMode.DARK -> DarkColors
        ThemeMode.AMOLED -> AmoledColors
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
        }
    }
    MaterialTheme(colorScheme = colors, content = content)
}

// Spacing tokens for consistency
object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
    val xxl = 48.dp
}

// Corner radius tokens
object Radius {
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val full = 9999.dp
}

// Animation durations
object Motion {
    val fast = 150
    val medium = 250
    val slow = 350
}