package com.godrill.app.core.designsystem

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import com.godrill.app.core.datastore.FontScale
import com.godrill.app.core.datastore.ThemeMode

private val GoBlue = Color(0xFF00ADD8)
private val GoBlueDark = Color(0xFF007D9C)
private val GoTeal = Color(0xFF5DC9E2)

private val DarkColorScheme = darkColorScheme(
    primary = GoTeal,
    onPrimary = Color(0xFF003544),
    primaryContainer = Color(0xFF004D61),
    secondary = Color(0xFFB3CAD5),
    tertiary = Color(0xFFC3C3EB),
)

private val LightColorScheme = lightColorScheme(
    primary = GoBlueDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFBBE9FF),
    secondary = Color(0xFF4C626B),
    tertiary = Color(0xFF5B5B7E),
)

val LocalQuestionFontScale = staticCompositionLocalOf { 1.0f }

@Composable
fun GoDrillAppTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    fontScale: FontScale = FontScale.MEDIUM,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val scaleFactor = when (fontScale) {
        FontScale.SMALL -> 0.9f
        FontScale.MEDIUM -> 1.0f
        FontScale.LARGE -> 1.15f
    }

    val base = Typography()
    val scaledTypography = Typography(
        displayLarge = base.displayLarge.scale(scaleFactor),
        headlineLarge = base.headlineLarge.scale(scaleFactor),
        headlineMedium = base.headlineMedium.scale(scaleFactor),
        headlineSmall = base.headlineSmall.scale(scaleFactor),
        titleLarge = base.titleLarge.scale(scaleFactor),
        titleMedium = base.titleMedium.scale(scaleFactor),
        titleSmall = base.titleSmall.scale(scaleFactor),
        bodyLarge = base.bodyLarge.scale(scaleFactor),
        bodyMedium = base.bodyMedium.scale(scaleFactor),
        bodySmall = base.bodySmall.scale(scaleFactor),
        labelLarge = base.labelLarge.scale(scaleFactor),
        labelMedium = base.labelMedium.scale(scaleFactor),
        labelSmall = base.labelSmall.scale(scaleFactor),
    )

    CompositionLocalProvider(LocalQuestionFontScale provides scaleFactor) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = scaledTypography,
            content = content,
        )
    }
}

private fun TextStyle.scale(factor: Float): TextStyle =
    copy(
        fontSize = fontSize * factor,
        lineHeight = lineHeight * factor,
    )
