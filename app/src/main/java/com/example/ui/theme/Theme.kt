package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

val LocalIsWarmDark = staticCompositionLocalOf { false }

private val WarmEditorialLightColorScheme = lightColorScheme(
    primary = Terracotta,
    onPrimary = IvoryCard,
    primaryContainer = TerracottaContainer,
    onPrimaryContainer = OnTerracottaContainer,
    secondary = SageOlive,
    onSecondary = IvoryCard,
    secondaryContainer = SageOliveContainer,
    onSecondaryContainer = OnSageOliveContainer,
    tertiary = DustyPlum,
    onTertiary = IvoryCard,
    tertiaryContainer = DustyPlumContainer,
    onTertiaryContainer = OnDustyPlumContainer,
    background = CottonParchment,
    onBackground = DeepEspressoInk,
    surface = IvoryCard,
    onSurface = DeepEspressoInk,
    surfaceVariant = WarmParchmentContainer,
    onSurfaceVariant = WarmSepiaInk,
    surfaceContainerLowest = IvoryCard,
    surfaceContainerLow = IvoryCard,
    surfaceContainer = WarmParchmentContainer,
    surfaceContainerHigh = WarmParchmentHigh,
    surfaceContainerHighest = WarmParchmentHighest,
    outline = ParchmentOutline,
    outlineVariant = ParchmentHairline,
    error = CrimsonClayError,
    onError = IvoryCard,
    errorContainer = CrimsonClayContainer,
    onErrorContainer = OnCrimsonClayContainer
)

private val WarmEditorialDarkColorScheme = darkColorScheme(
    primary = DarkTerracotta,
    onPrimary = EspressoDarkBg,
    primaryContainer = DarkTerracottaContainer,
    onPrimaryContainer = DarkOnTerracottaContainer,
    secondary = DarkSageOlive,
    onSecondary = EspressoDarkBg,
    secondaryContainer = DarkSageOliveContainer,
    onSecondaryContainer = DarkOnSageOliveContainer,
    tertiary = DarkDustyPlum,
    onTertiary = EspressoDarkBg,
    tertiaryContainer = DarkDustyPlumContainer,
    onTertiaryContainer = DarkOnDustyPlumContainer,
    background = EspressoDarkBg,
    onBackground = WarmParchmentText,
    surface = WarmUmberCard,
    onSurface = WarmParchmentText,
    surfaceVariant = WarmUmberContainer,
    onSurfaceVariant = MutedSandstoneText,
    surfaceContainerLowest = WarmUmberLow,
    surfaceContainerLow = WarmUmberCard,
    surfaceContainer = WarmUmberContainer,
    surfaceContainerHigh = WarmUmberHigh,
    surfaceContainerHighest = WarmUmberHighest,
    outline = DarkUmberOutline,
    outlineVariant = DarkUmberHairline,
    error = DarkError,
    onError = EspressoDarkBg,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer
)

val SamikshaShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SamikshaTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) WarmEditorialDarkColorScheme else WarmEditorialLightColorScheme

    CompositionLocalProvider(LocalIsWarmDark provides darkTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SamikshaTypography,
            shapes = SamikshaShapes,
            content = content
        )
    }
}
