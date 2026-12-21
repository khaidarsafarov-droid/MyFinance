package com.truckerload.presentation.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.truckerload.data.preferences.AppThemeMode
import com.truckerload.presentation.motion.CelebrationHost
import com.truckerload.presentation.motion.OverlayDepthHost

/** Kit light scheme — purple chrome, near-black body text for AA. */
internal fun forestLightColorScheme(): ColorScheme = lightColorScheme(
    primary = SoftUiColors.ForestPrimary,
    onPrimary = Color.White,
    primaryContainer = SoftUiColors.Sage,
    onPrimaryContainer = SoftUiColors.OnContainerLight,
    secondary = SoftUiColors.ForestAccent,
    onSecondary = Color.White,
    secondaryContainer = SoftUiColors.ShellBg,
    onSecondaryContainer = SoftUiColors.TextPrimaryLight,
    tertiary = SemanticColors.Light.success,
    onTertiary = Color.White,
    tertiaryContainer = SemanticColors.Light.successContainer,
    onTertiaryContainer = SoftUiColors.TextPrimaryLight,
    error = SemanticColors.Light.danger,
    onError = Color.White,
    background = SoftUiColors.ContentBg,
    onBackground = SoftUiColors.TextPrimaryLight,
    surface = SoftUiColors.SurfaceLight,
    onSurface = SoftUiColors.TextPrimaryLight,
    surfaceVariant = SoftUiColors.ShellBg,
    onSurfaceVariant = SoftUiColors.TextSecondaryLight,
    outline = SoftUiColors.CardBorder,
    outlineVariant = SoftUiColors.SageBorder,
)

/** Dedicated dark-cabin scheme — indigo, not a programmatic invert. */
internal fun forestDarkColorScheme(): ColorScheme {
    val background = SoftUiColors.BackgroundDark
    val surface = SoftUiColors.SurfaceDark
    val surfaceVariant = SoftUiColors.SurfaceMutedDark
    val semantic = SemanticColors.Dark
    return darkColorScheme(
        primary = SoftUiColors.ForestAccentDark,
        onPrimary = SoftUiColors.OnForestAccentDark,
        primaryContainer = SoftUiColors.SurfaceMutedDark,
        onPrimaryContainer = SoftUiColors.OnContainerDark,
        secondary = SoftUiColors.ForestSoft,
        onSecondary = background,
        secondaryContainer = surfaceVariant,
        onSecondaryContainer = SoftUiColors.ForestSoft,
        tertiary = semantic.success,
        onTertiary = background,
        tertiaryContainer = semantic.successContainer,
        onTertiaryContainer = SoftUiColors.ForestSoft,
        error = semantic.danger,
        onError = SoftUiColors.OnDangerDark,
        background = background,
        onBackground = SoftUiColors.TextPrimaryDark,
        surface = surface,
        onSurface = SoftUiColors.TextPrimaryDark,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = SoftUiColors.TextSecondaryDark,
        outline = SoftUiColors.CardBorderDark,
        outlineVariant = SoftUiColors.BorderStrongDark,
    )
}

@Composable
private fun resolveColorScheme(darkTheme: Boolean, dynamicColor: Boolean): ColorScheme {
    val context = LocalContext.current
    return when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> forestDarkColorScheme()

        else -> forestLightColorScheme()
    }
}

/**
 * App-level Compose theme: One UI shapes, Material You accents, and OLED-safe dark mode.
 */
@Composable
fun TruckerLoadTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    oledDark: Boolean = false,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val systemReduced = rememberSystemReduceMotion()
    val effectiveReduceMotion = reduceMotion || systemReduced
    val baseScheme = resolveColorScheme(darkTheme, dynamicColor)
    val oledActive = oledDark && darkTheme
    val colorScheme = remember(baseScheme, oledActive) {
        overlayOledIfNeeded(baseScheme, oled = oledActive)
    }
    val semantic = SemanticColors.forDark(darkTheme)
    val truckColors = remember(colorScheme, semantic) {
        truckPaletteFrom(colorScheme, semantic)
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity ?: return@SideEffect
            val window = activity.window
            if (Build.VERSION.SDK_INT < 35) {
                @Suppress("DEPRECATION")
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                @Suppress("DEPRECATION")
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
            }
            val lightBars = !darkTheme
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = lightBars
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = lightBars
        }
    }

    CompositionLocalProvider(
        LocalTruckColors provides truckColors,
        LocalSemanticColors provides semantic,
        LocalAppThemeMode provides themeMode,
        LocalDynamicColorEnabled provides dynamicColor,
        LocalReduceMotion provides effectiveReduceMotion,
        LocalOledDarkEnabled provides (oledDark && darkTheme),
        LocalBrandPalette provides if (darkTheme) BrandPalettes.Dark else BrandPalettes.Light,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = Shapes,
        ) {
            OverlayDepthHost {
                CelebrationHost(content = content)
            }
        }
    }
}

val LocalAppThemeMode = compositionLocalOf { AppThemeMode.SYSTEM }

val LocalDynamicColorEnabled = compositionLocalOf { false }

val LocalOledDarkEnabled = compositionLocalOf { false }
