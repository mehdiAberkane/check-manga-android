package com.mangareminder

import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.mangareminder.data.Series
import org.junit.Test

/** Prix : le total de la liste « À acheter » et la valeur de la collection. */
class PriceTest : AppTest() {
    // Manquent les tomes 3 à 5 : 7,50 + 7,50 + 10,00.
    private val naruto = Series(
        id = 1,
        title = "Naruto",
        totalVolumes = 5,
        ownedVolumes = setOf(1, 2),
        price = 750,
        volumePrices = mapOf(5 to 1000),
    )

    private fun openMenu(item: String) {
        awaitText(str(R.string.app_name))
        compose.onNodeWithContentDescription(str(R.string.more_options)).performClick()
        click(item)
    }

    @Test
    fun shoppingList_showsItsTotal() {
        seed(naruto)
        launch()
        openMenu(str(R.string.menu_shopping))
        awaitText(str(R.string.shopping_total, "25,00 €"))
    }

    @Test
    fun stats_showTheCollectionValue() {
        seed(naruto)
        launch()
        openMenu(str(R.string.stats_title))
        awaitText(str(R.string.stats_value))
        awaitText("15,00 €")
    }
}
