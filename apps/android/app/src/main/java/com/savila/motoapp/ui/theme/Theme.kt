package com.savila.motoapp.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColors = lightColorScheme(
    primary = Naranja700,
    onPrimary = Blanco,
    primaryContainer = Naranja100,
    onPrimaryContainer = Naranja900,
    secondary = Asfalto600,
    onSecondary = Blanco,
    secondaryContainer = Naranja100,
    onSecondaryContainer = Naranja900,
    background = Asfalto50,
    onBackground = Asfalto950,
    surface = Asfalto50,
    onSurface = Asfalto950,
    surfaceVariant = Asfalto100,
    onSurfaceVariant = Asfalto600,
    surfaceContainer = Asfalto100,
    surfaceContainerHigh = Blanco,
    surfaceContainerHighest = Blanco,
    outline = Asfalto600
)

private val DarkColors = darkColorScheme(
    primary = Naranja400,
    onPrimary = Asfalto950,
    primaryContainer = Naranja900,
    onPrimaryContainer = Naranja100,
    secondary = Asfalto300,
    onSecondary = Asfalto950,
    secondaryContainer = Naranja900,
    onSecondaryContainer = Naranja100,
    background = Asfalto950,
    onBackground = Asfalto100,
    surface = Asfalto950,
    onSurface = Asfalto100,
    surfaceVariant = Asfalto800,
    onSurfaceVariant = Asfalto300,
    surfaceContainer = Asfalto900,
    surfaceContainerHigh = Asfalto800,
    surfaceContainerHighest = Asfalto800,
    outline = Asfalto300
)

@Composable
fun MotoAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // Sin color dinámico: la app mantiene su identidad en todos los teléfonos.
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography,
        content = content
    )
}
