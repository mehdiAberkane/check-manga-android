package com.mangareminder

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.mangareminder.data.Series
import org.junit.Assert.assertTrue
import org.junit.Test

/** Écrans ouverts depuis le menu : liste à acheter et statistiques. */
class MenuScreensTest : AppTest() {
    private val naruto = Series(id = 1, title = "Naruto", totalVolumes = 5, ownedVolumes = setOf(1, 2))

    private fun openMenu(item: String) {
        awaitText(str(R.string.home_title))
        openOption(item)
    }

    @Test
    fun shoppingList_proposesTheNextVolume() {
        seed(naruto)
        launch()
        openMenu(str(R.string.menu_shopping))
        awaitText(str(R.string.shopping_title))
        awaitText("Naruto")

        // Retour à l'onglet Options d'où l'écran a été ouvert.
        compose.onNodeWithContentDescription(str(R.string.action_back)).performClick()
        awaitText(str(R.string.options_volumes))
    }

    @Test
    fun stats_showTheCollectionFigures() {
        seed(naruto)
        launch()
        openMenu(str(R.string.stats_title))
        awaitText(str(R.string.stats_series))
        awaitText(str(R.string.stats_owned))

        compose.onNodeWithContentDescription(str(R.string.action_back)).performClick()
        awaitText(str(R.string.options_volumes))
    }

    @Test
    fun tabs_showUpcomingThenOptions_andBackReturnsHome() {
        seed(naruto)
        launch()
        awaitText("Naruto")
        click(str(R.string.tab_upcoming))
        awaitText(str(R.string.upcoming_title))
        click(str(R.string.tab_options))
        awaitText(str(R.string.options_backup))
        // La version installée est affichée sous « Rechercher une mise à jour ».
        val version = str(R.string.options_version, BuildConfig.VERSION_NAME)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(version))
        awaitText(version)
        // Plus de menu ⋮ sur l'accueil.
        pressBack()
        awaitText(str(R.string.new_series))
        assertTrue(
            compose.onAllNodes(hasContentDescription(str(R.string.more_options))).fetchSemanticsNodes().isEmpty(),
        )
    }
}
