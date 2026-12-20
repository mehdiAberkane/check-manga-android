package com.mangareminder

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.mangareminder.data.MAX_RATING
import com.mangareminder.data.PublicationStatus
import com.mangareminder.data.Series
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Parcours de la collection : ajouter, cocher, chercher, supprimer et annuler. */
class CollectionTest : AppTest() {
    private val naruto = Series(id = 1, title = "Naruto", totalVolumes = 5, ownedVolumes = setOf(1))
    private val bleach = Series(id = 2, title = "Bleach", totalVolumes = 3, ownedVolumes = setOf(1, 2, 3))

    @Test
    fun emptyCollection_showsTheHint() {
        launch()
        awaitText(str(R.string.empty_collection))
    }

    @Test
    fun newSeriesButton_offersToScanOrToType() {
        launch()
        click(str(R.string.new_series))
        awaitText(str(R.string.add_by_scan))
        awaitText(str(R.string.add_by_typing))
        // Le scanner de Google n'est pas pilotable : on vérifie le choix, puis l'annulation.
        click(str(R.string.action_cancel))
        compose.waitUntil(TIMEOUT_MS) {
            compose.onAllNodes(hasText(str(R.string.add_by_scan))).fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun addSeries_opensItAndKeepsItOnTheList() {
        launch()
        click(str(R.string.new_series))
        click(str(R.string.add_by_typing))
        awaitText(str(R.string.field_title))
        compose.onNodeWithText(str(R.string.field_title)).performTextInput("One Piece")
        compose.onNodeWithText(str(R.string.field_total)).performTextInput("3")
        click(str(R.string.action_save))

        // La série ouverte : trois tomes, aucun possédé.
        awaitText(str(R.string.tap_hint))
        compose.onNodeWithContentDescription(str(R.string.volume_n, 3)).assertIsOff()
        compose.onNodeWithContentDescription(str(R.string.action_back)).performClick()
        awaitText("One Piece")
        awaitSaved { saved -> saved.any { it.title == "One Piece" && it.totalVolumes == 3 } }
    }

    @Test
    fun tapAVolume_ownsItAndSavesIt() {
        seed(naruto)
        launch()
        click("Naruto")
        awaitText(str(R.string.tap_hint))
        compose.onNodeWithContentDescription(str(R.string.volume_n, 1)).assertIsOn()
        compose.onNodeWithContentDescription(str(R.string.volume_n, 2)).assertIsOff()

        compose.onNodeWithContentDescription(str(R.string.volume_n, 2)).performClick()
        compose.onNodeWithContentDescription(str(R.string.volume_n, 2)).assertIsOn()
        awaitSaved { saved -> saved.single().ownedVolumes == setOf(1, 2) }

        // Un second toucher le décoche.
        compose.onNodeWithContentDescription(str(R.string.volume_n, 2)).performClick()
        compose.onNodeWithContentDescription(str(R.string.volume_n, 2)).assertIsOff()
        awaitSaved { saved -> saved.single().ownedVolumes == setOf(1) }
    }

    @Test
    fun addVolumesByRange_ownsThemAll() {
        seed(naruto)
        launch()
        click("Naruto")
        click(str(R.string.add_volumes_title))
        awaitText(str(R.string.field_owned))
        compose.onNodeWithText(str(R.string.field_owned)).performTextInput("3-5")
        click(str(R.string.action_add))

        compose.onNodeWithContentDescription(str(R.string.volume_n, 5)).assertIsOn()
        awaitSaved { saved -> saved.single().ownedVolumes == setOf(1, 3, 4, 5) }
    }

    @Test
    fun search_keepsOnlyMatchingSeries() {
        seed(naruto, bleach)
        launch()
        awaitText("Bleach")
        // Recherche repliée derrière la loupe.
        assertTrue(compose.onAllNodes(hasText(str(R.string.search_placeholder))).fetchSemanticsNodes().isEmpty())
        compose.onNodeWithContentDescription(str(R.string.action_search)).performClick()
        compose.onNodeWithText(str(R.string.search_placeholder)).performTextInput("nar")
        compose.waitUntil(TIMEOUT_MS) {
            compose.onAllNodes(hasText("Bleach")).fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText("Naruto").assertIsDisplayed()

        compose.onNodeWithContentDescription(str(R.string.action_clear)).performClick()
        awaitText("Bleach")
    }

    @Test
    fun deleteSeries_thenUndo_bringsItBack() {
        seed(naruto, bleach)
        launch()
        click("Naruto")
        awaitText(str(R.string.tap_hint))
        compose.onNodeWithContentDescription(str(R.string.action_delete)).performClick()
        awaitText(str(R.string.delete_title))
        click(str(R.string.action_delete))

        // Retour à la liste : « Naruto » a disparu, le message propose d'annuler.
        awaitText(str(R.string.series_deleted, "Naruto"))
        compose.onNodeWithText("Bleach").assertIsDisplayed()
        awaitSaved { saved -> saved.map { it.title } == listOf("Bleach") }

        click(str(R.string.action_cancel))
        awaitText("Naruto")
        awaitSaved { saved -> saved.map { it.title }.toSet() == setOf("Naruto", "Bleach") }
    }

    @Test
    fun editStatus_toFinished_isShownAndSaved() {
        seed(naruto)
        launch()
        click("Naruto")
        awaitText(str(R.string.tap_hint))
        compose.onNodeWithContentDescription(str(R.string.action_edit)).performClick()
        awaitText(str(R.string.status_label))
        click(str(R.string.status_finished))
        click(str(R.string.action_save))

        awaitText(str(R.string.status_summary_finished))
        awaitSaved { saved -> saved.single().status == PublicationStatus.FINISHED }
    }

    @Test
    fun editDialog_chipsAreNotSquashed_andFiveStarsIsSaved() {
        seed(naruto)
        launch()
        click("Naruto")
        awaitText(str(R.string.tap_hint))
        compose.onNodeWithContentDescription(str(R.string.action_edit)).performClick()
        awaitText(str(R.string.rating_label))

        // Une puce écrasée par le bord de la boîte est plus étroite (note) ou passe sur deux lignes (parution).
        val oneStar = compose.onNodeWithText(str(R.string.rating_chip, 1)).performScrollTo().getUnclippedBoundsInRoot()
        val fiveStars = compose.onNodeWithText(str(R.string.rating_chip, MAX_RATING)).performScrollTo()
        val fiveBounds = fiveStars.getUnclippedBoundsInRoot()
        assertTrue("5 ★ écrasée", fiveBounds.width >= oneStar.width)
        val ongoing = compose.onNodeWithText(str(R.string.status_ongoing)).performScrollTo().getUnclippedBoundsInRoot()
        val paused = compose.onNodeWithText(str(R.string.status_paused)).performScrollTo().getUnclippedBoundsInRoot()
        assertEquals("« En pause » sur deux lignes", ongoing.height.value, paused.height.value, 0.5f)

        fiveStars.assertIsDisplayed().performClick()
        click(str(R.string.action_save))
        awaitText(str(R.string.rating_summary, MAX_RATING, MAX_RATING))
        awaitSaved { saved -> saved.single().rating == MAX_RATING }
    }

    @Test
    fun editDetails_areShownSavedAndFoundBySearch() {
        seed(naruto, bleach)
        launch()
        click("Naruto")
        awaitText(str(R.string.tap_hint))
        compose.onNodeWithContentDescription(str(R.string.action_edit)).performClick()
        awaitText(str(R.string.rating_label))
        // La boîte défile : chaque champ est amené à l'écran avant d'être rempli.
        compose.onNodeWithText(str(R.string.rating_chip, 4)).performScrollTo().performClick()
        compose.onNodeWithText(str(R.string.location_label)).performScrollTo().performTextInput("étagère du salon")
        compose.onNodeWithText(str(R.string.comment_label)).performScrollTo().performTextInput("Très bon")
        click(str(R.string.action_save))

        awaitText(str(R.string.rating_summary, 4, 5))
        awaitText(str(R.string.location_summary, "étagère du salon"))
        awaitText("Très bon")
        awaitSaved { saved ->
            saved.first { it.title == "Naruto" }.let {
                it.rating == 4 && it.location == "étagère du salon" && it.comment == "Très bon"
            }
        }

        // L'emplacement se cherche depuis la liste.
        compose.onNodeWithContentDescription(str(R.string.action_back)).performClick()
        awaitText("Bleach")
        compose.onNodeWithContentDescription(str(R.string.action_search)).performClick()
        compose.onNodeWithText(str(R.string.search_placeholder)).performTextInput("salon")
        compose.waitUntil(TIMEOUT_MS) {
            compose.onAllNodes(hasText("Bleach")).fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText("Naruto").assertIsDisplayed()
    }
}
