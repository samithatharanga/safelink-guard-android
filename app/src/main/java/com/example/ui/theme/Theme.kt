package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.domain.AppLanguage
import com.example.domain.AppThemeMode

@Immutable
data class SafeLinkSemanticColors(
    val isDark: Boolean,
    val cardBorder: Color,
    val safeAccent: Color,
    val safeContainer: Color,
    val suspiciousAccent: Color,
    val suspiciousContainer: Color,
    val highRiskAccent: Color,
    val highRiskContainer: Color
)

private val LightSemanticColors = SafeLinkSemanticColors(
    isDark = false,
    cardBorder = LightBorder,
    safeAccent = LightSafeText,
    safeContainer = LightSafeContainer,
    suspiciousAccent = LightSuspiciousText,
    suspiciousContainer = LightSuspiciousContainer,
    highRiskAccent = LightHighRiskText,
    highRiskContainer = LightHighRiskContainer
)

private val DarkSemanticColors = SafeLinkSemanticColors(
    isDark = true,
    cardBorder = DarkBorder,
    safeAccent = DarkSafeText,
    safeContainer = DarkSafeContainer,
    suspiciousAccent = DarkSuspiciousText,
    suspiciousContainer = DarkSuspiciousContainer,
    highRiskAccent = DarkHighRiskText,
    highRiskContainer = DarkHighRiskContainer
)

val LocalSafeLinkColors = staticCompositionLocalOf { LightSemanticColors }

private val SafeLinkLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightPrimary,
    onSecondary = LightOnPrimary,
    secondaryContainer = LightPrimaryContainer,
    onSecondaryContainer = LightOnPrimaryContainer,
    background = LightBackground,
    onBackground = LightPrimaryText,
    surface = LightSurface,
    onSurface = LightPrimaryText,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightSecondaryText,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = LightSurfaceVariant,
    outline = LightBorder,
    outlineVariant = LightBorder,
    error = LightHighRiskText,
    onError = Color.White,
    errorContainer = LightHighRiskContainer,
    onErrorContainer = LightHighRiskText
)

private val SafeLinkDarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkPrimary,
    onSecondary = DarkOnPrimary,
    secondaryContainer = DarkPrimaryContainer,
    onSecondaryContainer = DarkOnPrimaryContainer,
    background = DarkBackground,
    onBackground = DarkPrimaryText,
    surface = DarkSurface,
    onSurface = DarkPrimaryText,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkSecondaryText,
    surfaceContainerLowest = DarkSurface,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceVariant,
    surfaceContainerHigh = DarkSurfaceVariant,
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = DarkHighRiskText,
    onError = Color(0xFF2D0D10),
    errorContainer = DarkHighRiskContainer,
    onErrorContainer = DarkHighRiskText
)

val SafeLinkShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

object SafeLinkTheme {
    val colors: SafeLinkSemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalSafeLinkColors.current
}

@Composable
fun SafeLinkGuardTheme(
    themeMode: AppThemeMode = AppThemeMode.LIGHT,
    language: AppLanguage = AppLanguage.ENGLISH,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (useDark) SafeLinkDarkColorScheme else SafeLinkLightColorScheme
    val semanticColors = if (useDark) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalSafeLinkColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = safeLinkTypography(language),
            shapes = SafeLinkShapes,
            content = content
        )
    }
}
