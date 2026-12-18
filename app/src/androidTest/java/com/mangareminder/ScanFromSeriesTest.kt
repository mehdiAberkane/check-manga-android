package com.mangareminder

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import com.mangareminder.data.ScanMatch
import com.mangareminder.data.Series
import com.mangareminder.ui.ScanDialog
import com.mangareminder.ui.ScanState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Scan d'un tome depuis la fiche d'une série. Le scanner de Google n'est pas pilotable : on vérifie le
 * bouton de la fiche, puis la fenêtre de résultat affichée directement, avec un livre déjà trouvé.
 */
class ScanFromSeriesTest : AppTest() {
    private val cover = "https://books.google.com/books/content?id=test&printsec=frontcover&img=1"
    private val naruto = Series(id = 1, title = "Naruto", totalVolumes = 5, ownedVolumes = setOf(1))

    /** Dernier appel reçu par la fenêtre : (bouton, couverture). */
    private var call: Pair<String, String?>? = null

    private fun show(match: ScanMatch, bookCover: String? = cover) {
        val scenario = ActivityScenario.launch(ComponentActivity::class.java)
        scenario.onActivity { activity ->
            activity.setContent {
                MaterialTheme {
                    ScanDialog(
                        state = ScanState.Found("9782871292258", match, bookCover),
                        onIsbn = {},
                        onScanAgain = { call = "again" to null },
                        onMarkOwned = { _, c -> call = "owned" to c },
                        onApplyCover = { _, c -> call = "cover" to c },
                        onAddOtherBook = { call = "other" to null },
                        onCreateSeries = {},
                        onDismiss = {},
                    )
                }
            }
        }
    }

    @Test
    fun seriesScreen_hasAScanButton() {
        seed(naruto)
        launch()
        click("Naruto")
        awaitText(str(R.string.tap_hint))
        compose.onNodeWithContentDescription(str(R.string.scan_volume)).assertIsDisplayed()
    }

    @Test
    fun missingVolume_withoutChosenCover_takesTheBookCover() {
        show(ScanMatch.InCollection(naruto, 3))
        awaitText(str(R.string.answer_missing, "Naruto", 3))
        compose.onNodeWithText(str(R.string.scan_use_cover)).assertIsOn()
        click(str(R.string.action_bought))
        compose.waitUntil(TIMEOUT_MS) { call != null }
        assertEquals("owned" to cover, call)
    }

    @Test
    fun chosenCover_isNotReplacedUnlessTicked() {
        val withCover = naruto.copy(cover = "https://books.google.com/books/content?id=old")
        show(ScanMatch.InCollection(withCover, 3))
        compose.onNodeWithText(str(R.string.scan_replace_cover)).assertIsOff()
        click(str(R.string.action_bought))
        compose.waitUntil(TIMEOUT_MS) { call != null }
        assertEquals("owned" to null, call)
    }

    @Test
    fun ownedVolume_canStillTakeTheCover() {
        val withCover = naruto.copy(cover = "https://books.google.com/books/content?id=old")
        show(ScanMatch.InCollection(withCover, 1))
        awaitText(str(R.string.answer_owned, "Naruto", 1))
        // Case décochée : on propose seulement de scanner un autre tome.
        awaitText(str(R.string.scan_again))
        click(str(R.string.scan_replace_cover))
        click(str(R.string.scan_apply_cover))
        compose.waitUntil(TIMEOUT_MS) { call != null }
        assertEquals("cover" to cover, call)
    }

    @Test
    fun bookOfAnotherSeries_isOnlyAddedAfterConfirmation() {
        show(ScanMatch.OtherBook(naruto, "Bleach - Tome 7", 7))
        awaitText(str(R.string.scan_other_book, "Naruto"))
        assertTrue(compose.onAllNodes(hasText(str(R.string.action_bought))).fetchSemanticsNodes().isEmpty())
        click(str(R.string.scan_add_as_volume, 7))
        compose.waitUntil(TIMEOUT_MS) { call != null }
        assertEquals("other" to null, call)
    }
}
