package com.mangareminder.data

import com.mangareminder.releases.bnfIsbnUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BnfLookupTest {
    private fun record(title: String) =
        """<?xml version="1.0" encoding="UTF-8"?><srw:searchRetrieveResponse xmlns:srw="http://www.loc.gov/zing/srw/">
        <srw:numberOfRecords>1</srw:numberOfRecords><srw:records><srw:record><srw:recordData>
        <oai_dc:dc xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier>ark</dc:identifier>
        <dc:title>$title</dc:title><dc:publisher>Kurokawa (Paris)</dc:publisher></oai_dc:dc>
        </srw:recordData></srw:record></srw:records></srw:searchRetrieveResponse>"""

    /** Réponse réelle de la BnF pour 9782368525562 (One-Punch Man, tome 11, Kurokawa), abrégée. */
    private val onePunchMan11 = record("One-punch man. 11 / oeuvre originale, One ; manga, Yusuke Murata")

    /** Ce que Google Books renvoie pour ce tome : son seul titre. */
    private val googleInsect = ScannedBook("L'insectomonstre", cover = "https://books.google.com/x")

    @Test
    fun `titre BnF numéroté lu comme série et tome`() {
        assertEquals(
            ScannedBook("One-punch man - Tome 11", volume = 11, source = SOURCE_BNF),
            parseBnfBook(onePunchMan11),
        )
        assertEquals(6, parseBnfBook(record("Frieren. Vol. 6 / scénario, Kanehito Yamada"))!!.volume)
        val reissue = parseBnfBook(record("One Piece. 114 (Nouvelle éd.) "))!!
        assertEquals("One Piece - Tome 114", reissue.title)
        assertEquals("(Nouvelle éd.)", reissue.context)
        val subtitled = parseBnfBook(record("One-punch man. 11, L&apos;insectomonstre / One"))!!
        assertEquals("L'insectomonstre", subtitled.context)
    }

    @Test
    fun `titre BnF sans numéro, entités, notice absente`() {
        assertEquals(
            ScannedBook("Akira & co", source = SOURCE_BNF),
            parseBnfBook(record("Akira &amp; co / Katsuhiro Otomo")),
        )
        assertNull(parseBnfBook(record("Série. 1000 / x"))!!.volume)
        assertNull(parseBnfBook("""<srw:numberOfRecords>0</srw:numberOfRecords>"""))
        assertNull(parseBnfBook(record(" / ")))
        assertEquals("é<", unescapeXml("&#233;&#x3c;&#0;&#xFFFFFF;"))
    }

    @Test
    fun `One Punch Man 11 retrouvé grâce à la BnF`() {
        val opm = Series(id = 7, title = "One Punch Man", ownedVolumes = (1..10).toSet())
        val books = listOf(googleInsect, parseBnfBook(onePunchMan11)!!)
        assertEquals(ScanMatch.InCollection(opm, 11), matchScannedBooks(listOf(Series(1, "Naruto"), opm), books))
        assertEquals(ScanMatch.InCollection(opm, 11), matchScannedBooksFor(opm, books))
    }

    @Test
    fun `série absente, nom de la BnF proposé, l'autre en choix`() {
        val match = matchScannedBooks(emptyList(), listOf(googleInsect, parseBnfBook(onePunchMan11)!!))
            as ScanMatch.NewSeries
        assertEquals("One-punch man", match.suggestedTitle)
        assertEquals(11, match.volume)
        assertEquals(
            listOf(
                SeriesChoice("L'insectomonstre", null, SOURCE_GOOGLE_BOOKS),
                SeriesChoice("One-punch man", 11, SOURCE_BNF),
            ),
            match.choices,
        )
        // Un seul référentiel, ou deux qui s'accordent : pas de choix à faire.
        val alone = matchScannedBooks(emptyList(), listOf(parseBnfBook(onePunchMan11)!!)) as ScanMatch.NewSeries
        assertTrue(alone.choices.isEmpty())
        assertNull(matchScannedBooks(emptyList(), emptyList()))
    }

    @Test
    fun `adresse BnF seulement pour un ISBN normalisé`() {
        assertEquals("catalogue.bnf.fr", bnfIsbnUrl("9782368525562").host)
        assertTrue(runCatching { bnfIsbnUrl("97823&x=1") }.isFailure)
    }
}
