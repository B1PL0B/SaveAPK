package com.saveapk.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val FallbackLightColorScheme =
  lightColorScheme(
    primary = TealLightPrimary,
    onPrimary = TealLightOnPrimary,
    primaryContainer = TealLightPrimaryContainer,
    onPrimaryContainer = TealLightOnPrimaryContainer,
    secondary = TealLightSecondary,
    onSecondary = TealLightOnSecondary,
    secondaryContainer = TealLightSecondaryContainer,
    onSecondaryContainer = TealLightOnSecondaryContainer,
    tertiary = TealLightTertiary,
    onTertiary = TealLightOnTertiary,
    tertiaryContainer = TealLightTertiaryContainer,
    onTertiaryContainer = TealLightOnTertiaryContainer,
    error = TealLightError,
    onError = TealLightOnError,
    errorContainer = TealLightErrorContainer,
    onErrorContainer = TealLightOnErrorContainer,
    background = TealLightBackground,
    onBackground = TealLightOnBackground,
    surface = TealLightSurface,
    onSurface = TealLightOnSurface,
    surfaceVariant = TealLightSurfaceVariant,
    onSurfaceVariant = TealLightOnSurfaceVariant,
    surfaceContainerLowest = TealLightSurfaceContainerLowest,
    surfaceContainerLow = TealLightSurfaceContainerLow,
    surfaceContainer = TealLightSurfaceContainer,
    surfaceContainerHigh = TealLightSurfaceContainerHigh,
    surfaceContainerHighest = TealLightSurfaceContainerHighest,
    outline = TealLightOutline,
    outlineVariant = TealLightOutlineVariant,
  )

private val FallbackDarkColorScheme =
  darkColorScheme(
    primary = TealDarkPrimary,
    onPrimary = TealDarkOnPrimary,
    primaryContainer = TealDarkPrimaryContainer,
    onPrimaryContainer = TealDarkOnPrimaryContainer,
    secondary = TealDarkSecondary,
    onSecondary = TealDarkOnSecondary,
    secondaryContainer = TealDarkSecondaryContainer,
    onSecondaryContainer = TealDarkOnSecondaryContainer,
    tertiary = TealDarkTertiary,
    onTertiary = TealDarkOnTertiary,
    tertiaryContainer = TealDarkTertiaryContainer,
    onTertiaryContainer = TealDarkOnTertiaryContainer,
    error = TealDarkError,
    onError = TealDarkOnError,
    errorContainer = TealDarkErrorContainer,
    onErrorContainer = TealDarkOnErrorContainer,
    background = TealDarkBackground,
    onBackground = TealDarkOnBackground,
    surface = TealDarkSurface,
    onSurface = TealDarkOnSurface,
    surfaceVariant = TealDarkSurfaceVariant,
    onSurfaceVariant = TealDarkOnSurfaceVariant,
    surfaceContainerLowest = TealDarkSurfaceContainerLowest,
    surfaceContainerLow = TealDarkSurfaceContainerLow,
    surfaceContainer = TealDarkSurfaceContainer,
    surfaceContainerHigh = TealDarkSurfaceContainerHigh,
    surfaceContainerHighest = TealDarkSurfaceContainerHighest,
    outline = TealDarkOutline,
    outlineVariant = TealDarkOutlineVariant,
  )

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SaveApkTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  dynamicColor: Boolean = true,
  content: @Composable () -> Unit,
) {
  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }
      darkTheme -> FallbackDarkColorScheme
      else -> FallbackLightColorScheme
    }

  MaterialExpressiveTheme(
    colorScheme = colorScheme,
    motionScheme = MotionScheme.expressive(),
    shapes = SaveApkShapes,
    typography = SaveApkTypography,
    content = content,
  )
}
