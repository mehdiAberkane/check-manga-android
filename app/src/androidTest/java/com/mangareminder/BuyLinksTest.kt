package com.mangareminder

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import com.mangareminder.data.BuyFormat
import com.mangareminder.data.BuyVolume
import com.mangareminder.data.Retailer
import com.mangareminder.data.Series
import com.mangareminder.ui.BuyDialog
import com.mangareminder.ui.BuyLinkPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fenêtre « Acheter » : les liens sont reçus par un faux gestionnaire, le navigateur n'est jamais ouvert.
 */
class BuyLinksTest : AppTest() {
    private val opened = mutableListOf<String>()

    private fun show(volumes: List<BuyVolume>) {
        val scenario = ActivityScenario.launch(ComponentActivity::class.java)
        val handler = object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }
        scenario.onActivity { activity ->
            activity.setContent {
                MaterialTheme {
                    CompositionLocalProvider(LocalUriHandler provides handler) {
                        BuyDialog("Naruto", volumes, onDismiss = {})
                    }
                }
            }
        }
    }

    private fun clickFirst(text: String) {
        awaitText(text)
        compose.onAllNodes(hasText(text), useUnmergedTree = true).onFirst().performClick()
    }

    @Test
    fun buyButton_opensTheDefaultRetailer_andTheMenuTheOthers() {
        show(listOf(BuyVolume(3, "9782871292258"), BuyVolume(5)))
        awaitText(str(R.string.buy_title, "Naruto"))
        clickFirst(Retailer.AMAZON.label)
        compose.waitUntil(TIMEOUT_MS) { opened.isNotEmpty() }
        assertEquals("https://www.amazon.fr/s?k=9782871292258&i=stripbooks", opened.last())

        compose.onNodeWithContentDescription(str(R.string.buy_search_at_volume, 5)).performClick()
        awaitText(Retailer.MOMOX.label)
        click(Retailer.FNAC.label)
        compose.waitUntil(TIMEOUT_MS) { opened.size == 2 }
        assertEquals("https://www.fnac.com/SearchResult/ResultList.aspx?Search=Naruto+tome+5", opened.last())
    }

    @Test
    fun retailerSettings_changeTheButtonAndTheMenu_andAreKept() {
        show(listOf(BuyVolume(3)))
        click(str(R.string.buy_retailers))
        awaitText(str(R.string.buy_default_retailer))
        // Premier « Momox » : le bouton radio du revendeur par défaut ; le dernier « Fnac » : sa case du menu.
        clickFirst(Retailer.MOMOX.label)
        compose.onAllNodes(hasText(Retailer.FNAC.label), useUnmergedTree = true).let { it[1].performClick() }
        click(str(R.string.action_back))

        clickFirst(Retailer.MOMOX.label)
        compose.waitUntil(TIMEOUT_MS) { opened.isNotEmpty() }
        assertTrue(opened.last().startsWith("https://www.momox-shop.fr/angebote?searchparam=Naruto+tome+3"))

        val saved = BuyLinkPrefs.read(context)
        assertEquals(Retailer.MOMOX, saved.default)
        assertEquals(setOf(Retailer.FNAC), saved.hidden)

        compose.onNodeWithContentDescription(str(R.string.buy_search_at_volume, 3)).performClick()
        awaitText(Retailer.CULTURA.label)
        assertTrue(compose.onAllNodes(hasText(Retailer.FNAC.label)).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun ebookChoice_searchesByTitleInTheDigitalShelf_andIsKept() {
        show(listOf(BuyVolume(3, "9782871292258")))
        click(str(R.string.buy_format_ebook))
        clickFirst(Retailer.AMAZON.label)
        compose.waitUntil(TIMEOUT_MS) { opened.isNotEmpty() }
        // L'ISBN connu est celui du papier : l'e-book se cherche par titre, au rayon Kindle.
        assertEquals("https://www.amazon.fr/s?k=Naruto+tome+3&i=digital-text", opened.last())
        assertEquals(BuyFormat.EBOOK, BuyLinkPrefs.read(context).format)

        compose.onNodeWithContentDescription(str(R.string.buy_search_at_volume, 3)).performClick()
        awaitText(Retailer.KOBO.label)
        assertTrue(compose.onAllNodes(hasText(Retailer.MOMOX.label)).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun shoppingList_hasABuyButtonPerSeries() {
        seed(Series(id = 1, title = "Naruto", totalVolumes = 5, ownedVolumes = setOf(1, 2)))
        launch()
        awaitText(str(R.string.app_name))
        compose.onNodeWithContentDescription(str(R.string.more_options)).performClick()
        click(str(R.string.menu_shopping))
        click(str(R.string.buy_action))
        awaitText(str(R.string.buy_title, "Naruto"))
        awaitText(str(R.string.volume_n, 5))
    }

    @Test
    fun seriesScreen_hasABuyButtonWhenVolumesAreMissing() {
        seed(Series(id = 1, title = "Naruto", totalVolumes = 5, ownedVolumes = setOf(1, 2)))
        launch()
        click("Naruto")
        click(str(R.string.buy_action))
        awaitText(str(R.string.buy_title, "Naruto"))
    }
}
