package com.mangareminder

import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.mangareminder.data.Series
import org.junit.Assert.assertTrue
import org.junit.Test

/** Liste d'envies : une série à commencer reste hors de la collection jusqu'à son premier tome. */
class WishlistTest : AppTest() {
    private val naruto = Series(id = 1, title = "Naruto", totalVolumes = 5, ownedVolumes = setOf(1))

    private fun listed(text: String) =
        compose.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun wish_staysOutOfTheCollectionUntilItsFirstVolume() {
        seed(naruto)
        launch()
        click(str(R.string.new_series))
        click(str(R.string.add_by_typing))
        awaitText(str(R.string.field_title))
        compose.onNodeWithText(str(R.string.field_title)).performTextInput("Frieren")
        compose.onNodeWithText(str(R.string.field_total)).performTextInput("3")
        click(str(R.string.wish_label))
        click(str(R.string.action_save))
        awaitText(str(R.string.tap_hint))
        awaitSaved { saved -> saved.any { it.title == "Frieren" && it.wish } }

        // Retour à la liste : l'envie n'y est pas, mais son filtre est proposé.
        compose.onNodeWithContentDescription(str(R.string.action_back)).performClick()
        awaitText("Naruto")
        assertTrue(!listed("Frieren"))
        // Dernière puce d'une ligne qui défile : à faire apparaître avant de la toucher.
        awaitText(str(R.string.filter_wishlist))
        compose.onAllNodes(hasText(str(R.string.filter_wishlist)), useUnmergedTree = true).onFirst()
            .performScrollTo().performClick()
        awaitText("Frieren")

        // Premier tome coché : la série entre dans la collection.
        click("Frieren")
        awaitText(str(R.string.tap_hint))
        compose.onNodeWithContentDescription(str(R.string.volume_n, 1)).assertIsOff()
        compose.onNodeWithContentDescription(str(R.string.volume_n, 1)).performClick()
        awaitSaved { saved -> saved.any { it.title == "Frieren" && !it.wish && it.ownedVolumes == setOf(1) } }
    }
}
