package com.mangareminder

import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.mangareminder.data.Series
import org.junit.Test

/** Écrans ouverts depuis le menu : liste à acheter et statistiques. */
class MenuScreensTest : AppTest() {
    private val naruto = Series(id = 1, title = "Naruto", totalVolumes = 5, ownedVolumes = setOf(1, 2))

    private fun openMenu(item: String) {
        awaitText(str(R.string.app_name))
        compose.onNodeWithContentDescription(str(R.string.more_options)).performClick()
        click(item)
    }

    @Test
    fun shoppingList_proposesTheNextVolume() {
        seed(naruto)
        launch()
        openMenu(str(R.string.menu_shopping))
        awaitText(str(R.string.shopping_title))
        awaitText("Naruto")

        compose.onNodeWithContentDescription(str(R.string.action_back)).performClick()
        awaitText(str(R.string.new_series))
    }

    @Test
    fun stats_showTheCollectionFigures() {
        seed(naruto)
        launch()
        openMenu(str(R.string.stats_title))
        awaitText(str(R.string.stats_series))
        awaitText(str(R.string.stats_owned))

        compose.onNodeWithContentDescription(str(R.string.action_back)).performClick()
        awaitText(str(R.string.new_series))
    }
}
