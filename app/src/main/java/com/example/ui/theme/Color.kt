package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

// Warm Editorial Light Palette
val CottonParchment = Color(0xFFFAF6F0)
val IvoryCard = Color(0xFFFFFDF9)
val WarmParchmentContainer = Color(0xFFF3ECE1)
val WarmParchmentHigh = Color(0xFFEBE2D4)
val WarmParchmentHighest = Color(0xFFE2D7C7)
val DeepEspressoInk = Color(0xFF2A211C)
val WarmSepiaInk = Color(0xFF6B5B51)
val ParchmentOutline = Color(0xFFCFC2B3)
val ParchmentHairline = Color(0xFFE6DDD0)

// Signature Accents
val Terracotta = Color(0xFFB55D3C)
val TerracottaContainer = Color(0xFFF4DFD5)
val OnTerracottaContainer = Color(0xFF5C2714)

val AntiqueOchre = Color(0xFFC58B2A)
val AntiqueOchreContainer = Color(0xFFF7E9CE)

val SageOlive = Color(0xFF56785E)
val SageOliveContainer = Color(0xFFDCE8DF)
val OnSageOliveContainer = Color(0xFF1E3824)

val DustyPlum = Color(0xFF7D556A)
val DustyPlumContainer = Color(0xFFEEDDE6)
val OnDustyPlumContainer = Color(0xFF3B1E2E)

val CrimsonClayError = Color(0xFFA63D32)
val CrimsonClayContainer = Color(0xFFF9DEDB)
val OnCrimsonClayContainer = Color(0xFF5C1812)

// Warm Editorial Dark Palette
val EspressoDarkBg = Color(0xFF191411)
val WarmUmberCard = Color(0xFF231C18)
val WarmUmberLow = Color(0xFF1F1915)
val WarmUmberContainer = Color(0xFF2C241F)
val WarmUmberHigh = Color(0xFF362C26)
val WarmUmberHighest = Color(0xFF41352E)
val WarmParchmentText = Color(0xFFF4ECE2)
val MutedSandstoneText = Color(0xFFBBAEA2)
val DarkUmberOutline = Color(0xFF5E5047)
val DarkUmberHairline = Color(0xFF3C322B)

val DarkTerracotta = Color(0xFFD98260)
val DarkTerracottaContainer = Color(0xFF5A2C1B)
val DarkOnTerracottaContainer = Color(0xFFFCE3D8)

val DarkSageOlive = Color(0xFF83AA8C)
val DarkSageOliveContainer = Color(0xFF2A4130)
val DarkOnSageOliveContainer = Color(0xFFD7EBDC)

val DarkDustyPlum = Color(0xFFB88AA3)
val DarkDustyPlumContainer = Color(0xFF4A2E3D)
val DarkOnDustyPlumContainer = Color(0xFFF3E1EB)

val DarkError = Color(0xFFE37E72)
val DarkErrorContainer = Color(0xFF60201A)
val DarkOnErrorContainer = Color(0xFFFADCD8)

data class InkSwatch(
    val name: String,
    val hex: String,
    val colorLong: Long
)

val WarmInkSwatches: List<InkSwatch> = listOf(
    InkSwatch("Terracotta", "#B55D3C", 0xFFB55D3C),
    InkSwatch("Antique Ochre", "#C58B2A", 0xFFC58B2A),
    InkSwatch("Dusty Plum", "#7D556A", 0xFF7D556A),
    InkSwatch("Sage Olive", "#56785E", 0xFF56785E),
    InkSwatch("Burnt Sienna", "#9E4A32", 0xFF9E4A32),
    InkSwatch("Slate Teal", "#476D73", 0xFF476D73),
    InkSwatch("Warm Clay", "#A66E54", 0xFFA66E54),
    InkSwatch("Deep Mulberry", "#6A3E52", 0xFF6A3E52),
    InkSwatch("Moss Umber", "#6E744B", 0xFF6E744B),
    InkSwatch("Amber Ochre", "#B57B24", 0xFFB57B24)
)

fun parseHexColor(hex: String): Color {
    val clean = hex.removePrefix("#")
    val parsed = clean.toLongOrNull(16) ?: 0xB55D3C
    return if (clean.length == 6) {
        Color(0xFF000000L or parsed)
    } else {
        Color(parsed)
    }
}

fun adaptiveInkColor(hex: String, isDark: Boolean): Color {
    val base = parseHexColor(hex)
    return if (isDark) {
        // Gently brighten editorial inks on warm dark umber surfaces for comfortable readability
        lerp(base, Color(0xFFF5E9DC), 0.28f)
    } else {
        base
    }
}
