package com.mangareminder.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/** Couleurs d'un thème dans un mode, reprises des thèmes de Todoom. Contrastes vérifiés par ThemeColorsTest. */
private class ThemeColors(
    val background: Long,
    /** Menu du bas, et barre du haut quand la page défile. */
    val bar: Long,
    val dialog: Long,
    val low: Long,
    val card: Long,
    val variant: Long,
    val edge: Long,
    val outline: Long,
    val text: Long,
    val muted: Long,
    val accent: Long,
    val onAccent: Long,
    val second: Long,
    val error: Long,
)

private fun lightColors(theme: AppTheme): ThemeColors? = when (theme) {
    AppTheme.MANGA -> ThemeColors(
        background = 0xFFF1EDE2,
        bar = 0xFFE8E2D2,
        dialog = 0xFFFBF8EF,
        low = 0xFFF8F4E9,
        card = 0xFFFFFFFF,
        variant = 0xFFF4F0E4,
        edge = 0xFF111111,
        outline = 0xFF111111,
        text = 0xFF111111,
        muted = 0xFF55514A,
        accent = 0xFFC8001C,
        onAccent = 0xFFFFFFFF,
        second = 0xFF9C0016,
        error = 0xFFB00019,
    )

    AppTheme.SAKURA -> ThemeColors(
        background = 0xFFFFF5F7,
        bar = 0xFFFDE8EE,
        dialog = 0xFFFFFAFB,
        low = 0xFFFDEEF2,
        card = 0xFFFFFFFF,
        variant = 0xFFFFF0F4,
        edge = 0xFFF3C6D3,
        outline = 0xFFB8607A,
        text = 0xFF3A1F2B,
        muted = 0xFF75485A,
        accent = 0xFFB0125A,
        onAccent = 0xFFFFFFFF,
        second = 0xFF8C2A6B,
        error = 0xFFB3162D,
    )

    AppTheme.OCEAN -> ThemeColors(
        background = 0xFFEAF8F6,
        bar = 0xFFD5F0EE,
        dialog = 0xFFF6FCFB,
        low = 0xFFE1F4F1,
        card = 0xFFFFFFFF,
        variant = 0xFFFBF5E6,
        edge = 0xFFB8DCD7,
        outline = 0xFF3F8F8C,
        text = 0xFF0D2F3A,
        muted = 0xFF3F6370,
        accent = 0xFF006670,
        onAccent = 0xFFFFFFFF,
        second = 0xFF0A5AA0,
        error = 0xFFB3162D,
    )

    AppTheme.FOREST -> ThemeColors(
        background = 0xFFEEF3E6,
        bar = 0xFFE3EBD8,
        dialog = 0xFFFBFAF3,
        low = 0xFFDFE8D2,
        card = 0xFFFFFDF6,
        variant = 0xFFF6F2E4,
        edge = 0xFFC5D1B4,
        outline = 0xFF5F7D4C,
        text = 0xFF1F2A1C,
        muted = 0xFF56664D,
        accent = 0xFF276B33,
        onAccent = 0xFFFFFFFF,
        second = 0xFF33691A,
        error = 0xFFB3261E,
    )

    AppTheme.PAPER -> ThemeColors(
        background = 0xFFF3EAD3,
        bar = 0xFFEBE0C4,
        dialog = 0xFFFAF3E0,
        low = 0xFFFBF6E6,
        card = 0xFFFFFDF4,
        variant = 0xFFFFF8DC,
        edge = 0xFFC9BD9C,
        outline = 0xFF8A7C55,
        text = 0xFF1B2A4A,
        muted = 0xFF4F5A73,
        accent = 0xFF1F4FA8,
        onAccent = 0xFFFFFDF4,
        second = 0xFFB3261E,
        error = 0xFFA3201A,
    )

    AppTheme.CONTRAST -> ThemeColors(
        background = 0xFFFFFFFF,
        bar = 0xFFFFFFFF,
        dialog = 0xFFFFFFFF,
        low = 0xFFFFFFFF,
        card = 0xFFECECEC,
        variant = 0xFFECECEC,
        edge = 0xFF000000,
        outline = 0xFF000000,
        text = 0xFF000000,
        muted = 0xFF2B2B2B,
        accent = 0xFF5E4A00,
        onAccent = 0xFFFFFFFF,
        second = 0xFF574400,
        error = 0xFFA00000,
    )

    else -> null
}

private fun darkColors(theme: AppTheme): ThemeColors? = when (theme) {
    AppTheme.MANGA -> ThemeColors(
        background = 0xFF0B0B0B,
        bar = 0xFF131313,
        dialog = 0xFF171717,
        low = 0xFF1C1C1C,
        card = 0xFF242424,
        variant = 0xFF2E2E2E,
        edge = 0xFFF1EDE2,
        outline = 0xFFF1EDE2,
        text = 0xFFF6F2E8,
        muted = 0xFFBDB8AB,
        accent = 0xFFFF6379,
        onAccent = 0xFF111111,
        second = 0xFFFF8A9A,
        error = 0xFFFF8A9A,
    )

    AppTheme.SAKURA -> ThemeColors(
        background = 0xFF1C0F1F,
        bar = 0xFF231226,
        dialog = 0xFF291630,
        low = 0xFF2E1A36,
        card = 0xFF3A2244,
        variant = 0xFF46294F,
        edge = 0xFF54345E,
        outline = 0xFF8A5A98,
        text = 0xFFFBEAF1,
        muted = 0xFFCFB0C0,
        accent = 0xFFFF8FB8,
        onAccent = 0xFF2A0F1C,
        second = 0xFFFFBF5E,
        error = 0xFFFF9AA8,
    )

    AppTheme.OCEAN -> ThemeColors(
        background = 0xFF04121F,
        bar = 0xFF061B2E,
        dialog = 0xFF082237,
        low = 0xFF0A2940,
        card = 0xFF123A56,
        variant = 0xFF19486A,
        edge = 0xFF25607F,
        outline = 0xFF3A86AD,
        text = 0xFFE6F6FF,
        muted = 0xFF9FC4D9,
        accent = 0xFF2DE2E6,
        onAccent = 0xFF03212B,
        second = 0xFF66C0FF,
        error = 0xFFFF9A9A,
    )

    AppTheme.FOREST -> ThemeColors(
        background = 0xFF0C1812,
        bar = 0xFF0F1E17,
        dialog = 0xFF13251C,
        low = 0xFF182E23,
        card = 0xFF2B2C21,
        variant = 0xFF35362A,
        edge = 0xFF2E4436,
        outline = 0xFF5A8A68,
        text = 0xFFECE8DA,
        muted = 0xFFA3AE99,
        accent = 0xFFE0A43A,
        onAccent = 0xFF1F1405,
        second = 0xFFF2C869,
        error = 0xFFFFB4A6,
    )

    AppTheme.NEON -> ThemeColors(
        background = 0xFF0D0221,
        bar = 0xFF12042E,
        dialog = 0xFF1B0745,
        low = 0xFF170640,
        card = 0xFF240B58,
        variant = 0xFF2E1272,
        edge = 0xFF3B1A85,
        outline = 0xFF7A4BD1,
        text = 0xFFFBF6FF,
        muted = 0xFFBBA9E8,
        accent = 0xFFFF4AA8,
        onAccent = 0xFF1A0026,
        second = 0xFF19E6FF,
        error = 0xFFFF9AB0,
    )

    AppTheme.TERMINAL -> ThemeColors(
        background = 0xFF050A05,
        bar = 0xFF070F07,
        dialog = 0xFF0A140A,
        low = 0xFF0C180C,
        card = 0xFF0F200F,
        variant = 0xFF143014,
        edge = 0xFF1F5A1F,
        outline = 0xFF2F8F2F,
        text = 0xFF5DFF7A,
        muted = 0xFF4FCF6A,
        accent = 0xFF5DFF7A,
        onAccent = 0xFF031003,
        second = 0xFFFFB000,
        error = 0xFFFF7A6A,
    )

    AppTheme.CONTRAST -> ThemeColors(
        background = 0xFF000000,
        bar = 0xFF000000,
        dialog = 0xFF000000,
        low = 0xFF000000,
        card = 0xFF1F1F1F,
        variant = 0xFF1F1F1F,
        edge = 0xFFFFFFFF,
        outline = 0xFFFFFFFF,
        text = 0xFFFFFFFF,
        muted = 0xFFD6D6D6,
        accent = 0xFFFFD500,
        onAccent = 0xFF000000,
        second = 0xFFFFE14D,
        error = 0xFFFF9D94,
    )

    else -> null
}

/** Noir ou blanc, le plus lisible sur [color]. */
private fun readableOn(color: Color): Color = if (color.luminance() > 0.18f) Color.Black else Color.White

/** Part de la couleur principale dans les fonds teintés (onglet actif, boutons discrets). */
private const val SOFT = 0.22f

private fun ThemeColors.toScheme(dark: Boolean): ColorScheme {
    val soft = lerp(Color(card), Color(accent), SOFT)
    return (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = Color(accent),
        onPrimary = Color(onAccent),
        primaryContainer = soft,
        onPrimaryContainer = Color(text),
        inversePrimary = Color(background),
        secondary = Color(second),
        onSecondary = readableOn(Color(second)),
        secondaryContainer = soft,
        onSecondaryContainer = Color(text),
        tertiary = Color(second),
        onTertiary = readableOn(Color(second)),
        tertiaryContainer = lerp(Color(card), Color(second), SOFT),
        onTertiaryContainer = Color(text),
        background = Color(background),
        onBackground = Color(text),
        surface = Color(background),
        onSurface = Color(text),
        surfaceVariant = Color(variant),
        onSurfaceVariant = Color(muted),
        surfaceTint = Color(accent),
        inverseSurface = Color(text),
        inverseOnSurface = Color(background),
        error = Color(error),
        onError = readableOn(Color(error)),
        errorContainer = lerp(Color(card), Color(error), SOFT),
        onErrorContainer = Color(text),
        outline = Color(outline),
        outlineVariant = Color(edge),
        surfaceBright = Color(variant),
        surfaceDim = Color(background),
        surfaceContainerLowest = Color(background),
        surfaceContainerLow = Color(low),
        surfaceContainer = Color(bar),
        surfaceContainerHigh = Color(dialog),
        surfaceContainerHighest = Color(card),
    )
}

/** Couleurs d'un thème ; un mode qu'il n'a pas donne l'autre. [accent] ne compte que pour le thème d'origine. */
fun themeScheme(theme: AppTheme, accent: Accent, dark: Boolean): ColorScheme {
    val useDark = if (dark) theme.hasDark else !theme.hasLight
    val colors = if (useDark) darkColors(theme) else lightColors(theme)
    return colors?.toScheme(useDark) ?: classicScheme(accent, useDark)
}
