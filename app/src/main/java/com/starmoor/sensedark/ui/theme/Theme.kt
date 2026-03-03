package com.starmoor.sensedark.ui.theme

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

private val DeepBlueLightColors = lightColorScheme(
    primary = Color(0xFF1E2B6B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE2FF),
    onPrimaryContainer = Color(0xFF0A1445),
    secondary = Color(0xFF4C5978),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE2F9),
    onSecondaryContainer = Color(0xFF151E34),
    background = Color(0xFFF6F7FB),
    onBackground = Color(0xFF11131C),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF11131C),
    surfaceVariant = Color(0xFFE6E8F2),
    onSurfaceVariant = Color(0xFF44485A)
)

private val DeepBlueDarkColors = darkColorScheme(
    primary = Color(0xFFB4C3FF),
    onPrimary = Color(0xFF0D194E),
    primaryContainer = Color(0xFF131A3D),
    onPrimaryContainer = Color(0xFFDDE2FF),
    secondary = Color(0xFFB8C4DF),
    onSecondary = Color(0xFF212C43),
    secondaryContainer = Color(0xFF2C3650),
    onSecondaryContainer = Color(0xFFDCE2F9),
    background = Color(0xFF05060D),
    onBackground = Color(0xFFE6E8F2),
    surface = Color(0xFF0D1021),
    onSurface = Color(0xFFE6E8F2),
    surfaceVariant = Color(0xFF191F38),
    onSurfaceVariant = Color(0xFFC0C5D8)
)

@Composable
fun SenseDarkTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DeepBlueDarkColors
        else -> DeepBlueLightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
