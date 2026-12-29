package com.mangareminder.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeColorsTest {
    /** Tous les thèmes dans leurs modes, et le thème d'origine dans chaque couleur. */
    private val schemes: Map<String, ColorScheme> = buildMap {
        for (dark in listOf(false, true)) {
            Accent.entries.forEach { put("CLASSIC $it sombre=$dark", themeScheme(AppTheme.CLASSIC, it, dark)) }
            AppTheme.entries.filter { it != AppTheme.CLASSIC && if (dark) it.hasDark else it.hasLight }
                .forEach { put("$it sombre=$dark", themeScheme(it, Accent.RED, dark)) }
        }
    }

    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun `textes lisibles dans tous les thèmes`() {
        val unreadable = mutableListOf<String>()
        schemes.forEach { (name, s) ->
            val min = if (name.startsWith("CONTRAST")) 7f else 4.5f
            fun check(what: String, text: Color, on: Color) {
                val ratio = contrast(text, on)
                if (ratio < min) unreadable += "$name, $what : $ratio"
            }
            val surfaces = mapOf(
                "fond" to s.background,
                "menu" to s.surfaceContainer,
                "fenêtre" to s.surfaceContainerHigh,
                "carte" to s.surfaceContainerHighest,
                "carte basse" to s.surfaceContainerLow,
            )
            surfaces.forEach { (where, surface) ->
                check("texte sur $where", s.onSurface, surface)
                check("texte discret sur $where", s.onSurfaceVariant, surface)
                check("couleur principale sur $where", s.primary, surface)
                check("erreur sur $where", s.error, surface)
            }
            check("tome possédé, bouton", s.onPrimary, s.primary)
            check("onglet actif", s.onSecondaryContainer, s.secondaryContainer)
            check("conteneur principal", s.onPrimaryContainer, s.primaryContainer)
            check("conteneur d'erreur", s.onErrorContainer, s.errorContainer)
            check("message du bas", s.inverseOnSurface, s.inverseSurface)
            check("action du message du bas", s.inversePrimary, s.inverseSurface)
        }
        assertTrue(unreadable.joinToString("\n"), unreadable.isEmpty())
    }

    @Test
    fun `le menu du bas change avec le thème et avec la couleur`() {
        for (dark in listOf(false, true)) {
            val bars = Accent.entries.map { themeScheme(AppTheme.CLASSIC, it, dark).surfaceContainer }
            assertEquals(bars.size, bars.toSet().size)
        }
        val classic = themeScheme(AppTheme.CLASSIC, Accent.RED, dark = true).surfaceContainer
        AppTheme.entries.filter { it != AppTheme.CLASSIC }.forEach {
            assertNotEquals(it.name, classic, themeScheme(it, Accent.RED, dark = true).surfaceContainer)
        }
    }

    @Test
    fun `mode absent d'un thème, l'autre est utilisé`() {
        assertEquals(
            themeScheme(AppTheme.NEON, Accent.RED, dark = true).background,
            themeScheme(AppTheme.NEON, Accent.RED, dark = false).background,
        )
        assertEquals(
            themeScheme(AppTheme.PAPER, Accent.RED, dark = false).background,
            themeScheme(AppTheme.PAPER, Accent.RED, dark = true).background,
        )
    }
}
