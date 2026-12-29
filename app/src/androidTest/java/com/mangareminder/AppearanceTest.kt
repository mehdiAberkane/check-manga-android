package com.mangareminder

import android.content.Context
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.mangareminder.ui.theme.Accent
import com.mangareminder.ui.theme.AppTheme
import com.mangareminder.ui.theme.themeScheme
import org.junit.Assert.assertEquals
import org.junit.Test

/** Page Apparence : le thème choisi colore le menu du bas, et reste après un redémarrage. */
class AppearanceTest : AppTest() {
    private fun choose(theme: Int) {
        compose.onNodeWithText(str(theme)).performScrollTo().performClick()
    }

    /** Couleur du menu du bas, lue sur l'écran juste au-dessus du libellé d'un onglet, au bord gauche. */
    private fun menuColor(): Int {
        val tab = compose.onNode(hasText(str(R.string.tab_home))).fetchSemanticsNode().boundsInRoot
        val image = compose.onNode(isRoot()).captureToImage().asAndroidBitmap()
        return image.getPixel(3, tab.center.y.toInt())
    }

    @Test
    fun chosenTheme_coloursTheBottomMenu_andIsKept() {
        launch()
        openOption(str(R.string.appearance_title))
        choose(R.string.theme_neon)
        // Néon n'existe qu'en sombre et ignore la couleur principale : ces réglages sont grisés.
        awaitText(str(R.string.appearance_only_dark))
        compose.onNodeWithText(str(R.string.appearance_theme_light)).performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText(str(R.string.appearance_pure_black)).performScrollTo().assertIsNotEnabled()
        pressBack()
        val neon = themeScheme(AppTheme.NEON, Accent.RED, dark = true).surfaceContainer.toArgb()
        awaitText(str(R.string.tab_home))
        assertEquals(neon, menuColor())

        closeApp()
        launch()
        awaitText(str(R.string.tab_home))
        assertEquals(neon, menuColor())
        val saved = context.getSharedPreferences("appearance", Context.MODE_PRIVATE).getString("app_theme", null)
        assertEquals("NEON", saved)
    }

    @Test
    fun classicTheme_keepsItsSettings() {
        launch()
        openOption(str(R.string.appearance_title))
        choose(R.string.theme_ocean)
        choose(R.string.theme_classic)
        compose.onNodeWithText(str(R.string.appearance_theme_light)).performScrollTo().assertIsEnabled()
        compose.onNodeWithText(str(R.string.appearance_pure_black)).performScrollTo().assertIsEnabled()
    }
}
