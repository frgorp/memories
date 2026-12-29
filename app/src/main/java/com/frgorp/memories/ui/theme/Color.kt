package com.frgorp.memories.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// --- Light Palette: "Archival Study" (Warm Parchment, Terracotta & Cinema Slate) ---

val ParchmentBackground = Color(0xFFFAF6EE)
val VellumSurface = Color(0xFFFFFDF9)
val LinenSurfaceLow = Color(0xFFF6F0E4)
val LinenSurfaceContainer = Color(0xFFF1E9DA)
val LinenSurfaceHigh = Color(0xFFEAE0CE)
val LinenSurfaceHighest = Color(0xFFE1D5C0)

val ArchivalInk = Color(0xFF1F1A15)
val WalnutInkSecondary = Color(0xFF5A5045)
val ArchivalOutline = Color(0xFF8C7E6D)
val ArchivalOutlineVariant = Color(0xFFDDD1BF)

val TerracottaPrimary = Color(0xFF8A3B23)
val OnTerracottaPrimary = Color(0xFFFFFDF9)
val TerracottaContainer = Color(0xFFF9DFD4)
val OnTerracottaContainer = Color(0xFF3A1308)

val CinemaSlateSecondary = Color(0xFF28465C)
val OnCinemaSlateSecondary = Color(0xFFF7FBFE)
val CinemaSlateContainer = Color(0xFFDCE8F2)
val OnCinemaSlateContainer = Color(0xFF0E2332)

val BurnishedBrassTertiary = Color(0xFF7B591B)
val OnBurnishedBrassTertiary = Color(0xFFFFFDF7)
val BurnishedBrassContainer = Color(0xFFF4E6C3)
val OnBurnishedBrassContainer = Color(0xFF2B1C03)

val ArchivalError = Color(0xFFA63228)
val OnArchivalError = Color(0xFFFFFFFF)
val ArchivalErrorContainer = Color(0xFFFCE2DF)
val OnArchivalErrorContainer = Color(0xFF420E0A)

val ArchivalSuccess = Color(0xFF276246)
val ArchivalSuccessContainer = Color(0xFFD9EFE3)
val OnArchivalSuccessContainer = Color(0xFF0C301F)

val TranslatorSageLight = Color(0xFF2A5C4C)
val TranslatorSageContainerLight = Color(0xFFDCEEE7)
val OnTranslatorSageContainerLight = Color(0xFF0C2E24)
val TranslatorSageBorderLight = Color(0xFFA7CDBE)

val TranslatorSageDark = Color(0xFF83CEB1)
val TranslatorSageContainerDark = Color(0xFF173D31)
val OnTranslatorSageContainerDark = Color(0xFFD7F0E6)
val TranslatorSageBorderDark = Color(0xFF336C5A)

// --- Dark Palette: "Candlelit Screening Room" (Espresso Ink, Warm Amber & Slate) ---

val EspressoBackground = Color(0xFF15120F)
val DarkWalnutSurface = Color(0xFF1D1814)
val DarkSurfaceLow = Color(0xFF191511)
val DarkSurfaceContainer = Color(0xFF231E18)
val DarkSurfaceHigh = Color(0xFF2D261F)
val DarkSurfaceHighest = Color(0xFF383027)

val ParchmentInkDark = Color(0xFFF2EAE0)
val MutedParchmentDark = Color(0xFFC2B5A5)
val DarkOutline = Color(0xFF857869)
val DarkOutlineVariant = Color(0xFF3F362C)

val TerracottaDark = Color(0xFFE7997D)
val OnTerracottaDark = Color(0xFF451608)
val TerracottaContainerDark = Color(0xFF662714)
val OnTerracottaContainerDark = Color(0xFFFDE4DA)

val CinemaSlateDark = Color(0xFF93BEDB)
val OnCinemaSlateDark = Color(0xFF0E2536)
val CinemaSlateContainerDark = Color(0xFF1D3A4E)
val OnCinemaSlateContainerDark = Color(0xFFDCEBF5)

val BurnishedBrassDark = Color(0xFFE2BE74)
val OnBurnishedBrassDark = Color(0xFF352400)
val BurnishedBrassContainerDark = Color(0xFF563E0C)
val OnBurnishedBrassContainerDark = Color(0xFFFAECBF)

val ErrorDark = Color(0xFFF2968D)
val OnErrorDark = Color(0xFF53100B)
val ErrorContainerDark = Color(0xFF781E17)
val OnErrorContainerDark = Color(0xFFFCE2DF)

val SuccessDark = Color(0xFF84CFA8)
val SuccessContainerDark = Color(0xFF18442F)
val OnSuccessContainerDark = Color(0xFFD9EFE3)

val MemoriesLightColorScheme = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = OnTerracottaPrimary,
    primaryContainer = TerracottaContainer,
    onPrimaryContainer = OnTerracottaContainer,
    secondary = CinemaSlateSecondary,
    onSecondary = OnCinemaSlateSecondary,
    secondaryContainer = CinemaSlateContainer,
    onSecondaryContainer = OnCinemaSlateContainer,
    tertiary = BurnishedBrassTertiary,
    onTertiary = OnBurnishedBrassTertiary,
    tertiaryContainer = BurnishedBrassContainer,
    onTertiaryContainer = OnBurnishedBrassContainer,
    background = ParchmentBackground,
    onBackground = ArchivalInk,
    surface = VellumSurface,
    onSurface = ArchivalInk,
    surfaceVariant = LinenSurfaceContainer,
    onSurfaceVariant = WalnutInkSecondary,
    surfaceContainerLowest = VellumSurface,
    surfaceContainerLow = LinenSurfaceLow,
    surfaceContainer = LinenSurfaceContainer,
    surfaceContainerHigh = LinenSurfaceHigh,
    surfaceContainerHighest = LinenSurfaceHighest,
    outline = ArchivalOutline,
    outlineVariant = ArchivalOutlineVariant,
    error = ArchivalError,
    onError = OnArchivalError,
    errorContainer = ArchivalErrorContainer,
    onErrorContainer = OnArchivalErrorContainer,
)

val MemoriesDarkColorScheme = darkColorScheme(
    primary = TerracottaDark,
    onPrimary = OnTerracottaDark,
    primaryContainer = TerracottaContainerDark,
    onPrimaryContainer = OnTerracottaContainerDark,
    secondary = CinemaSlateDark,
    onSecondary = OnCinemaSlateDark,
    secondaryContainer = CinemaSlateContainerDark,
    onSecondaryContainer = OnCinemaSlateContainerDark,
    tertiary = BurnishedBrassDark,
    onTertiary = OnBurnishedBrassDark,
    tertiaryContainer = BurnishedBrassContainerDark,
    onTertiaryContainer = OnBurnishedBrassContainerDark,
    background = EspressoBackground,
    onBackground = ParchmentInkDark,
    surface = DarkWalnutSurface,
    onSurface = ParchmentInkDark,
    surfaceVariant = DarkSurfaceContainer,
    onSurfaceVariant = MutedParchmentDark,
    surfaceContainerLowest = EspressoBackground,
    surfaceContainerLow = DarkSurfaceLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceHigh,
    surfaceContainerHighest = DarkSurfaceHighest,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
)

/**
 * Semantic medium & archival accent tokens shared across Books, Movies, locked Voices, and Sync status.
 */
@Immutable
data class MemoriesExtendedColors(
    val bookAccent: Color,
    val bookContainer: Color,
    val onBookContainer: Color,
    val bookBorder: Color,
    val translatorAccent: Color,
    val translatorContainer: Color,
    val onTranslatorContainer: Color,
    val translatorBorder: Color,
    val movieAccent: Color,
    val movieContainer: Color,
    val onMovieContainer: Color,
    val movieBorder: Color,
    val voiceBrass: Color,
    val voiceBrassContainer: Color,
    val onVoiceBrassContainer: Color,
    val voiceBrassBorder: Color,
    val userBubbleContainer: Color,
    val onUserBubbleContainer: Color,
    val creatorBubbleContainer: Color,
    val creatorBubbleBorder: Color,
    val disclaimerContainer: Color,
    val onDisclaimerContainer: Color,
    val disclaimerBorder: Color,
    val statusSuccess: Color,
    val statusSuccessContainer: Color,
    val onStatusSuccessContainer: Color,
)

val LightMemoriesExtendedColors = MemoriesExtendedColors(
    bookAccent = TerracottaPrimary,
    bookContainer = Color(0xFFF9E5DC),
    onBookContainer = Color(0xFF47180B),
    bookBorder = Color(0xFFE2B9A8),
    translatorAccent = TranslatorSageLight,
    translatorContainer = TranslatorSageContainerLight,
    onTranslatorContainer = OnTranslatorSageContainerLight,
    translatorBorder = TranslatorSageBorderLight,
    movieAccent = CinemaSlateSecondary,
    movieContainer = Color(0xFFDFECF5),
    onMovieContainer = Color(0xFF102A3D),
    movieBorder = Color(0xFFB3CCE0),
    voiceBrass = BurnishedBrassTertiary,
    voiceBrassContainer = Color(0xFFF6EACD),
    onVoiceBrassContainer = Color(0xFF3A2705),
    voiceBrassBorder = Color(0xFFDEC58E),
    userBubbleContainer = Color(0xFFEDE2D1),
    onUserBubbleContainer = ArchivalInk,
    creatorBubbleContainer = VellumSurface,
    creatorBubbleBorder = Color(0xFFDED2C0),
    disclaimerContainer = Color(0xFFF3ECE0),
    onDisclaimerContainer = Color(0xFF4C4339),
    disclaimerBorder = Color(0xFFD8CBB7),
    statusSuccess = ArchivalSuccess,
    statusSuccessContainer = ArchivalSuccessContainer,
    onStatusSuccessContainer = OnArchivalSuccessContainer,
)

val DarkMemoriesExtendedColors = MemoriesExtendedColors(
    bookAccent = TerracottaDark,
    bookContainer = Color(0xFF4D1F12),
    onBookContainer = Color(0xFFFBE1D6),
    bookBorder = Color(0xFF7D3B26),
    translatorAccent = TranslatorSageDark,
    translatorContainer = TranslatorSageContainerDark,
    onTranslatorContainer = OnTranslatorSageContainerDark,
    translatorBorder = TranslatorSageBorderDark,
    movieAccent = CinemaSlateDark,
    movieContainer = Color(0xFF1A3548),
    onMovieContainer = Color(0xFFD9EAF6),
    movieBorder = Color(0xFF345A75),
    voiceBrass = BurnishedBrassDark,
    voiceBrassContainer = Color(0xFF42300A),
    onVoiceBrassContainer = Color(0xFFF7E7BC),
    voiceBrassBorder = Color(0xFF75571B),
    userBubbleContainer = Color(0xFF2E261E),
    onUserBubbleContainer = ParchmentInkDark,
    creatorBubbleContainer = Color(0xFF211C17),
    creatorBubbleBorder = Color(0xFF3D342A),
    disclaimerContainer = Color(0xFF241F19),
    onDisclaimerContainer = Color(0xFFCBBFAF),
    disclaimerBorder = Color(0xFF42392E),
    statusSuccess = SuccessDark,
    statusSuccessContainer = SuccessContainerDark,
    onStatusSuccessContainer = OnSuccessContainerDark,
)
