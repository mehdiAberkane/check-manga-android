package com.mangareminder

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.mangareminder.data.LoadResult
import com.mangareminder.data.Series
import com.mangareminder.data.SeriesRepository
import org.junit.Assert.assertEquals
import org.junit.Test

/** La collection en étagères : accueil et fiche d'une série. */
class ShelfTest : AppTest() {
    private fun assertShown(text: String) =
        compose.onAllNodes(hasText(text), useUnmergedTree = true).onFirst().assertIsDisplayed()

    @Test
    fun home_saysWhatIsMissingUnderEachShelf() {
        seed(
            Series(id = 1, title = "Frieren", ownedVolumes = setOf(1, 2)),
            Series(id = 2, title = "Naruto", totalVolumes = 72, ownedVolumes = (1..70).toSet()),
            Series(id = 3, title = "One Piece", totalVolumes = 110, ownedVolumes = (1..110).toSet()),
        )
        launch()
        awaitText(str(R.string.home_title))
        awaitText("Frieren")
        assertShown(str(R.string.next_to_buy, 3))
        assertShown(str(R.string.missing_volumes, "71-72"))
        assertShown(str(R.string.complete_badge))
    }

    @Test
    fun smallestTiles_stayLargeEnoughToTouch() {
        context.getSharedPreferences("appearance", 0).edit().putString("grid", "SMALL").commit()
        seed(Series(id = 1, title = "Naruto", totalVolumes = 20, ownedVolumes = setOf(1)))
        launch()
        click("Naruto")
        awaitText(str(R.string.tap_hint))
        compose.onNodeWithContentDescription(str(R.string.volume_n, 1))
            .assertIsOn()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun scrollingTheShelves_ticksNothing_andKeepsTheTitleInTheBar() {
        val owned = setOf(1, 2, 3)
        seed(Series(id = 1, title = "Naruto", totalVolumes = 200, ownedVolumes = owned))
        launch()
        click("Naruto")
        awaitText(str(R.string.tap_hint))
        repeat(2) { compose.onNode(hasScrollToNodeAction()).performTouchInput { swipeUp() } }
        compose.waitForIdle()
        assertShown("Naruto")
        val saved = SeriesRepository(context).load(setAside = false) as LoadResult.Ok
        assertEquals(owned, saved.series.single().ownedVolumes)
    }
}
