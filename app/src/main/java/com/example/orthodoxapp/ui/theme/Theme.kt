package com.example.orthodoxapp.ui.theme

import android.app.Activity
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

private val DarkColorScheme = darkColorScheme(
    primary = OrthodoxBlueLight,
    secondary = OrthodoxGold,
    tertiary = OrthodoxGold,
    background = Color(0xFF000F26),
    surface = Color(0xFF001A45),
    surfaceVariant = Color(0xFF0F2954),
    onPrimary = Color.White,
    onSecondary = Color.Black,
    onBackground = PureLinen,
    onSurface = PureLinen,
    onSurfaceVariant = Color(0xFFCBD5E1),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    outline = Color(0xFF334155)
)

private val LightColorScheme = lightColorScheme(
    primary = OrthodoxBlue,
    secondary = OrthodoxGold,
    tertiary = OrthodoxGold,
    background = BackgroundLight,
    surface = SurfaceWhite,
    surfaceVariant = SurfaceVariantLight,
    onPrimary = SurfaceWhite,
    onSecondary = Color.Black,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextSecondary,
    error = ErrorRed,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = Color(0xFF7F1D1D),
    outline = OutlineLight
)

@Composable
fun ORTHODOXAPPTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is disabled by default to keep the branding
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}