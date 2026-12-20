package com.mangareminder

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import com.mangareminder.data.SOURCE_BNF
import com.mangareminder.data.SOURCE_GOOGLE_BOOKS
import com.mangareminder.data.ScanMatch
import com.mangareminder.data.Series
import com.mangareminder.data.SeriesChoice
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
    private var created: ScanMatch.NewSeries? = null

    private fun show(match: ScanMatch, bookCover: String? = cover, collection: List<Series> = emptyList()) {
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
                        onCreateSeries = { created = it },
                        onDismiss = {},
                        collection = collection,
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
    fun volumeTitle_asksForTheSeriesName_andAddsToTheExistingSeries() {
        val opm = Series(id = 2, title = "One Punch Man", ownedVolumes = (1..10).toSet())
        show(
            ScanMatch.NewSeries("L'insectomonstre", "", 11, titleIsVolumeTitle = true),
            collection = listOf(naruto, opm),
        )
        awaitText(str(R.string.scan_volume_title, "L'insectomonstre"))
        // Aucun nom proposé : le bouton reste inactif tant que la série n'est pas indiquée.
        compose.onNodeWithText(str(R.string.scan_create_series, "")).assertIsNotEnabled()
        compose.onNodeWithText(str(R.string.scan_series_name)).performTextInput("one-punch man")
        awaitText(str(R.string.scan_series_exists))
        click(str(R.string.scan_add_to_series, "One Punch Man"))
        compose.waitUntil(TIMEOUT_MS) { created != null }
        assertEquals("one-punch man", created!!.suggestedTitle)
        assertEquals(11, created!!.volume)
    }

    @Test
    fun severalSources_letTheUserPickTheSeriesName() {
        val match = ScanMatch.NewSeries(
            bookTitle = "L'insectomonstre",
            suggestedTitle = "L'insectomonstre",
            volume = null,
            choices = listOf(
                SeriesChoice("L'insectomonstre", null, SOURCE_GOOGLE_BOOKS),
                SeriesChoice("One-punch man", 11, SOURCE_BNF),
            ),
        )
        show(match)
        awaitText(str(R.string.scan_choose_series))
        click(str(R.string.scan_choice, "One-punch man", SOURCE_BNF))
        click(str(R.string.scan_create_series, "One-punch man"))
        compose.waitUntil(TIMEOUT_MS) { created != null }
        assertEquals("One-punch man", created!!.suggestedTitle)
        assertEquals(11, created!!.volume)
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
