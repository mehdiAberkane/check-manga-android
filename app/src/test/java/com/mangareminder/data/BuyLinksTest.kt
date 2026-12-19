package com.mangareminder.data

import com.mangareminder.releases.Release
import com.mangareminder.releases.SeriesReleases
import java.net.URI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BuyLinksTest {

    @Test
    fun `recherche par ISBN si connu, sinon titre et tome`() {
        assertEquals("9782723488525", buyQuery("One Piece", 1, "9782723488525"))
        assertEquals("One Piece tome 12", buyQuery("  One Piece ", 12, null))
        assertEquals("x".repeat(MAX_BUY_QUERY_TITLE) + " tome 3", buyQuery("x".repeat(5000), 3, null))
    }

    @Test
    fun `espaces, accents, esperluette et dièse encodés dans un paramètre`() {
        val url = buyUrl(Retailer.AMAZON, "Skèt & Dance #2 tome 1")
        assertEquals("https://www.amazon.fr/s?k=Sk%C3%A8t+%26+Dance+%232+tome+1&i=stripbooks", url)
        // Le paramètre ne déborde pas sur les autres : une seule « & » non encodée, celle du gabarit.
        assertEquals("k=Sk%C3%A8t+%26+Dance+%232+tome+1&i=stripbooks", URI(url).rawQuery)
    }

    @Test
    fun `dans un chemin, seuls lettres, chiffres et espaces restent`() {
        assertEquals(
            "https://www.cdiscount.com/search/10/Sk%C3%A8t+Dance+2+tome+1.html",
            buyUrl(Retailer.CDISCOUNT, "Skèt / Dance #2 ?%  tome 1"),
        )
        assertEquals(
            "https://www.cdiscount.com/search/10/9782723488525.html",
            buyUrl(Retailer.CDISCOUNT, "9782723488525"),
        )
    }

    @Test
    fun `toutes les adresses en HTTPS, valides, hôte du revendeur`() {
        val query = buyQuery("L'Attaque des Titans : édition \"colossale\" <b>", 34, null)
        BuyFormat.entries.forEach { format ->
            Retailer.entries.filter { it.sells(format) }.forEach { retailer ->
                val uri = URI(buyUrl(retailer, query, format)!!)
                assertEquals("https", uri.scheme)
                assertTrue(retailer.name, uri.host.endsWith(".fr") || uri.host.endsWith(".com"))
                assertFalse(retailer.name, "{q}" in uri.toString())
            }
        }
    }

    @Test
    fun `e-book cherché par titre au rayon numérique, jamais par ISBN papier`() {
        assertEquals("One Piece tome 3", buyQuery("One Piece", 3, "9782723489775", BuyFormat.EBOOK))
        assertEquals(
            "https://www.amazon.fr/s?k=One+Piece+tome+3&i=digital-text",
            buyUrl(Retailer.AMAZON, "One Piece tome 3", BuyFormat.EBOOK),
        )
        assertNull(buyUrl(Retailer.MOMOX, "One Piece tome 3", BuyFormat.EBOOK))
        assertNull(buyUrl(Retailer.KOBO, "One Piece tome 3"))
        assertTrue(Retailer.entries.any { it.sells(BuyFormat.EBOOK) } && Retailer.AMAZON.sells(BuyFormat.PAPER))
    }

    @Test
    fun `revendeurs et bouton suivent le format choisi`() {
        val paper = BuyLinkSettings(Retailer.MOMOX)
        assertEquals(Retailer.MOMOX, paper.defaultForFormat)
        assertFalse(Retailer.KOBO in paper.shownForFormat)
        val ebook = paper.copy(format = BuyFormat.EBOOK)
        // Momox ne vend pas d'e-book : le bouton passe au premier revendeur d'e-books du menu.
        assertEquals(Retailer.AMAZON, ebook.defaultForFormat)
        assertEquals(listOf(Retailer.AMAZON, Retailer.KOBO, Retailer.GOOGLE_PLAY), ebook.shownForFormat)
        // Tous les revendeurs d'e-books masqués : ils restent proposés plutôt qu'un menu vide.
        val allHidden = ebook.toggle(Retailer.AMAZON).toggle(Retailer.KOBO).toggle(Retailer.GOOGLE_PLAY)
        assertEquals(listOf(Retailer.AMAZON, Retailer.KOBO, Retailer.GOOGLE_PLAY), allHidden.shownForFormat)
    }

    @Test
    fun `tomes à acheter avec leur ISBN`() {
        val series = Series(1, "One Piece", totalVolumes = 6, ownedVolumes = setOf(1, 2, 4), watched = true)
        val releases = SeriesReleases(
            0,
            listOf(
                Release(8, "One Piece 8", null, "test", null, isbn = "9782723489775"),
                Release(3, "One Piece 3", null, "test", null, isbn = "2723489779"),
                Release(2, "One Piece 2", null, "test", null, isbn = "9782723488532"),
            ),
            0,
        )
        assertEquals(
            listOf(BuyVolume(3, "2723489779"), BuyVolume(5), BuyVolume(6), BuyVolume(8, "9782723489775")),
            buyVolumes(series, releases),
        )
    }

    @Test
    fun `série en cours sans trou, le tome suivant, rien pour une envie`() {
        val ongoing = Series(1, "Frieren", ownedVolumes = (1..13).toSet())
        assertEquals(listOf(BuyVolume(14)), buyVolumes(ongoing, null))
        assertEquals(emptyList<BuyVolume>(), buyVolumes(ongoing.copy(wish = true), null))
        val complete = Series(2, "Akira", totalVolumes = 6, ownedVolumes = (1..6).toSet())
        assertEquals(emptyList<BuyVolume>(), buyVolumes(complete, null))
        val many = Series(3, "Golgo", totalVolumes = 200, ownedVolumes = setOf(200))
        assertEquals(MAX_BUY_VOLUMES, buyVolumes(many, null).size)
    }

    @Test
    fun `réglages relus, valeurs inconnues ignorées`() {
        assertEquals(BuyLinkSettings(), buyLinkSettingsFrom(null, null))
        assertEquals(BuyLinkSettings(), buyLinkSettingsFrom("EBAY", "N'IMPORTE,QUOI"))
        val read = buyLinkSettingsFrom("MOMOX", "FNAC, CULTURA,MOMOX")
        assertEquals(Retailer.MOMOX, read.default)
        assertEquals(setOf(Retailer.FNAC, Retailer.CULTURA), read.hidden)
        assertEquals(read, buyLinkSettingsFrom(read.default.name, read.hiddenValue()))
        assertEquals(BuyFormat.PAPER, buyLinkSettingsFrom(null, null, "PDF").format)
        assertEquals(BuyFormat.EBOOK, buyLinkSettingsFrom(null, null, " EBOOK").format)
    }

    @Test
    fun `le revendeur par défaut reste affiché`() {
        val s = BuyLinkSettings(Retailer.FNAC).toggle(Retailer.FNAC).toggle(Retailer.AMAZON)
        assertTrue(Retailer.FNAC in s.shown)
        assertFalse(Retailer.AMAZON in s.shown)
        val back = s.withDefault(Retailer.AMAZON)
        assertTrue(Retailer.AMAZON in back.shown)
        assertEquals(Retailer.entries, back.toggle(Retailer.FNAC).toggle(Retailer.FNAC).shown)
    }
}
