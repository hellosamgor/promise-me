package com.promiseme.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val PromiseMeLightColorScheme = lightColorScheme(
    primary = CoralTangerine,
    onPrimary = Color.White,
    primaryContainer = CoralTangerineContainer,
    onPrimaryContainer = DeepSlateCharcoal,
    secondary = FreshMintEmerald,
    onSecondary = Color.White,
    secondaryContainer = FreshMintContainer,
    onSecondaryContainer = DeepSlateCharcoal,
    tertiary = WarmAmberGold,
    onTertiary = DeepSlateCharcoal,
    tertiaryContainer = WarmAmberContainer,
    onTertiaryContainer = DeepSlateCharcoal,
    background = WarmAlabaster,
    onBackground = DeepSlateCharcoal,
    surface = WarmAlabaster,
    onSurface = DeepSlateCharcoal,
    surfaceVariant = CrispWhite,
    onSurfaceVariant = MutedSlateText,
    surfaceContainerLowest = CrispWhite,
    surfaceContainerLow = WarmAlabaster,
    surfaceContainer = CrispWhite,
    surfaceContainerHigh = Color(0xFFF3F1EC),
    outline = SoftNeutralGrey,
    outlineVariant = SoftNeutralGrey,
    // Anti-shame: calm indigo replaces aggressive red even for error slot
    error = CalmIndigo,
    onError = Color.White,
    errorContainer = CalmIndigoContainer,
    onErrorContainer = DeepSlateCharcoal
)

private val PromiseMeDarkColorScheme = darkColorScheme(
    primary = SoftenedTangerine,
    onPrimary = Color(0xFF1F120E),
    primaryContainer = SoftenedTangerineContainer,
    onPrimaryContainer = OffWhiteAlabaster,
    secondary = SoftEmeraldMint,
    onSecondary = Color(0xFF0A241A),
    secondaryContainer = SoftEmeraldContainer,
    onSecondaryContainer = OffWhiteAlabaster,
    tertiary = SoftAmberGold,
    onTertiary = Color(0xFF241B05),
    tertiaryContainer = SoftAmberContainer,
    onTertiaryContainer = OffWhiteAlabaster,
    background = DeepVelvetSlate,
    onBackground = OffWhiteAlabaster,
    surface = DeepVelvetSlate,
    onSurface = OffWhiteAlabaster,
    surfaceVariant = DarkMutedSlate,
    onSurfaceVariant = DarkMutedText,
    surfaceContainerLowest = DeepVelvetSlate,
    surfaceContainerLow = DarkMutedSlate,
    surfaceContainer = DarkMutedSlate,
    surfaceContainerHigh = DarkElevatedSlate,
    outline = DarkDividerGrey,
    outlineVariant = DarkDividerGrey,
    error = SoftIndigo,
    onError = DeepVelvetSlate,
    errorContainer = SoftIndigoContainer,
    onErrorContainer = OffWhiteAlabaster
)

val PromiseMeShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

/**
 * Promise-Me Material 3 theme.
 * Defaults to Light Mode ("Daylight Optimism") unless dark mode is explicitly enabled.
 */
@Composable
fun PromiseMeTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) PromiseMeDarkColorScheme else PromiseMeLightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalPromiseMeColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PromiseMeTypography,
            shapes = PromiseMeShapes,
            content = content
        )
    }
}

object PromiseMeThemeTokens {
    val colors: PromiseMeExtendedColors
        @Composable
        get() = LocalPromiseMeColors.current
}
