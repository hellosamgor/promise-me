package com.promiseme.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Light Mode (Daylight Optimism — Default)
val WarmAlabaster = Color(0xFFFAF9F6)
val CrispWhite = Color(0xFFFFFFFF)
val CoralTangerine = Color(0xFFFF6B4A)
val CoralTangerineContainer = Color(0xFFFFEAE4)
val FreshMintEmerald = Color(0xFF22C58B)
val FreshMintContainer = Color(0xFFE3F9F0)
val WarmAmberGold = Color(0xFFFFB830)
val WarmAmberContainer = Color(0xFFFFF4DC)
val DeepSlateCharcoal = Color(0xFF1E2430)
val MutedSlateText = Color(0xFF5A6475)
val SoftNeutralGrey = Color(0xFFE2E8F0)
val CalmIndigo = Color(0xFF5B6AF0)
val CalmIndigoContainer = Color(0xFFECEEFF)

// Dark Mode (Cozy Late-Night Focus)
val DeepVelvetSlate = Color(0xFF12141A)
val DarkMutedSlate = Color(0xFF1C1F29)
val DarkElevatedSlate = Color(0xFF252936)
val SoftenedTangerine = Color(0xFFFF7D5F)
val SoftenedTangerineContainer = Color(0xFF3A231E)
val SoftEmeraldMint = Color(0xFF34D399)
val SoftEmeraldContainer = Color(0xFF163329)
val SoftAmberGold = Color(0xFFFBBF24)
val SoftAmberContainer = Color(0xFF362C17)
val OffWhiteAlabaster = Color(0xFFF3F4F6)
val DarkMutedText = Color(0xFF9CA3AF)
val DarkDividerGrey = Color(0xFF2D3343)
val SoftIndigo = Color(0xFF818CF8)
val SoftIndigoContainer = Color(0xFF232645)

/**
 * Semantic extended palette tokens for Promise-Me beyond Material 3's base slots.
 * Enforces the Anti-Shame rule: calm indigo and warm amber replace aggressive red alerts.
 */
@Immutable
data class PromiseMeExtendedColors(
    val mintSuccess: Color,
    val mintSuccessContainer: Color,
    val amberStreak: Color,
    val amberStreakContainer: Color,
    val calmIndigo: Color,
    val calmIndigoContainer: Color,
    val cardSurface: Color,
    val subtleDivider: Color,
    val secondaryText: Color
)

val LightExtendedColors = PromiseMeExtendedColors(
    mintSuccess = FreshMintEmerald,
    mintSuccessContainer = FreshMintContainer,
    amberStreak = WarmAmberGold,
    amberStreakContainer = WarmAmberContainer,
    calmIndigo = CalmIndigo,
    calmIndigoContainer = CalmIndigoContainer,
    cardSurface = CrispWhite,
    subtleDivider = SoftNeutralGrey,
    secondaryText = MutedSlateText
)

val DarkExtendedColors = PromiseMeExtendedColors(
    mintSuccess = SoftEmeraldMint,
    mintSuccessContainer = SoftEmeraldContainer,
    amberStreak = SoftAmberGold,
    amberStreakContainer = SoftAmberContainer,
    calmIndigo = SoftIndigo,
    calmIndigoContainer = SoftIndigoContainer,
    cardSurface = DarkMutedSlate,
    subtleDivider = DarkDividerGrey,
    secondaryText = DarkMutedText
)

val LocalPromiseMeColors = staticCompositionLocalOf { LightExtendedColors }
