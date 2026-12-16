package com.vanshavali.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.vanshavali.core.model.Gender

private val Maroon = Color(0xFF7A1F1F)
private val Saffron = Color(0xFFB45F06)

private val LightColors = lightColorScheme(
    primary = Maroon,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD4),
    onPrimaryContainer = Color(0xFF3B0907),
    secondary = Saffron,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE0B8),
    onSecondaryContainer = Color(0xFF3A1E00),
    tertiary = Color(0xFF4D6630),
    background = Color(0xFFFFFBF5),
    surface = Color(0xFFFFFBF5),
    surfaceVariant = Color(0xFFF5E6DA),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFB4A8),
    onPrimary = Color(0xFF5C1010),
    primaryContainer = Color(0xFF7A1F1F),
    onPrimaryContainer = Color(0xFFFFDAD4),
    secondary = Color(0xFFFFB870),
    onSecondary = Color(0xFF4A2800),
    secondaryContainer = Color(0xFF6A3C00),
    onSecondaryContainer = Color(0xFFFFDDB8),
    tertiary = Color(0xFFB3D18E),
)

@Composable
fun VanshavaliTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, content = content)
}

/** Soft background colour for a person's avatar and tree box. */
fun genderTint(gender: Gender, dark: Boolean): Color = when (gender) {
    Gender.MALE -> if (dark) Color(0xFF26415C) else Color(0xFFDCEBFA)
    Gender.FEMALE -> if (dark) Color(0xFF5C2645) else Color(0xFFFADCEB)
    Gender.UNKNOWN -> if (dark) Color(0xFF444444) else Color(0xFFE8E4E0)
}
