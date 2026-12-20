package com.mangareminder.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IsbnTest {
    private val opm = Series(id = 7, title = "One Punch Man", ownedVolumes = (1..10).toSet())

    /** Tome dont le titre n'est que le sien (cas réel : tome 11 de One-Punch Man). */
    private val insect = ScannedBook(
        title = "L'insectomonstre",
        volume = 11,
        context = "Saitama et l'Association des héros face aux monstres : le tome 11 de One-Punch Man !",
    )

    @Test
    fun `numéro à part et description lus, valeurs douteuses ignorées`() {
        val book = parseIsbnBook(
            """{"items":[{"volumeInfo":{"title":"L'insectomonstre","seriesInfo":{"bookDisplayNumber":"11"},
            "description":"${"d".repeat(5000)}"}}]}""",
        )!!
        assertEquals(11, book.volume)
        assertEquals(MAX_BOOK_CONTEXT, book.context.length)
        listOf("\"0\"", "\"1000\"", "\"11a\"", "\" \"").forEach { number ->
            val odd =
                parseIsbnBook("""{"items":[{"volumeInfo":{"title":"X","seriesInfo":{"bookDisplayNumber":$number}}}]}""")
            assertNull(number, odd!!.volume)
        }
    }

    @Test
    fun `titre du tome seul, série retrouvée dans la description`() {
        assertEquals(ScanMatch.InCollection(opm, 11), matchScannedBook(listOf(Series(1, "One Piece"), opm), insect))
        assertEquals(ScanMatch.InCollection(opm, 11), matchScannedBookFor(opm, insect))
        // Sans numéro donné à part, on ne devine pas : rien n'est ajouté sans que l'utilisateur choisisse.
        val noNumber = insect.copy(volume = null)
        assertEquals(
            ScanMatch.NewSeries("L'insectomonstre", "L'insectomonstre", null),
            matchScannedBook(listOf(opm), noNumber),
        )
        assertEquals(ScanMatch.OtherBook(opm, "L'insectomonstre", null), matchScannedBookFor(opm, noNumber))
    }

    @Test
    fun `titre du tome seul, série absente, aucun nom proposé`() {
        assertEquals(
            ScanMatch.NewSeries("L'insectomonstre", "", 11, titleIsVolumeTitle = true),
            matchScannedBook(listOf(Series(1, "Naruto")), insect),
        )
        // Un titre avec son numéro reste proposé comme avant.
        assertEquals(
            ScanMatch.NewSeries("Frieren - Tome 3", "Frieren", 3),
            matchScannedBook(emptyList(), ScannedBook("Frieren - Tome 3", volume = 3)),
        )
    }

    @Test
    fun `nom de série cherché en mots entiers`() {
        val ken = Series(id = 2, title = "Ken")
        val book = ScannedBook("Le dernier combat", volume = 4, context = "Kenshin le vagabond revient.")
        assertTrue(matchScannedBook(listOf(ken), book) is ScanMatch.NewSeries)
    }

    @Test
    fun `série déjà nommée ainsi, casse et ponctuation ignorées`() {
        assertEquals(opm, seriesNamed(listOf(Series(1, "Naruto"), opm), " one-punch MAN "))
        assertNull(seriesNamed(listOf(opm), "One Punch"))
        assertNull(seriesNamed(listOf(opm), "  "))
    }

    @Test
    fun `isbn valides, avec ou sans tirets`() {
        assertEquals("9782723434621", normalizeIsbn("978-2-7234-3462-1"))
        assertEquals("9782723434621", normalizeIsbn(" 9782723434621 "))
        assertEquals("2723434621", normalizeIsbn("2-7234-3462-1"))
        assertEquals("080442957X", normalizeIsbn("0-8044-2957-x"))
    }

    @Test
    fun `codes invalides refusés`() {
        assertNull(normalizeIsbn("9782723434622")) // mauvaise clé
        assertNull(normalizeIsbn("1234567890128")) // EAN qui n'est pas un livre
        assertNull(normalizeIsbn("2723434622"))
        assertNull(normalizeIsbn("abc"))
        assertNull(normalizeIsbn(""))
    }

    @Test
    fun `titre du livre dans la réponse Google Books`() {
        assertEquals(
            "One Piece - Tome 45",
            parseIsbnLookup("""{"items": [{"volumeInfo": {"title": "One Piece", "subtitle": "Tome 45"}}]}"""),
        )
        assertNull(parseIsbnLookup("""{"totalItems": 0}"""))
        assertNull(parseIsbnLookup("<html>"))
    }

    @Test
    fun `couverture du livre lue, en https et seulement chez Google Books`() {
        val book = parseIsbnBook(
            """{"items": [{"volumeInfo": {"title": "Naruto", "subtitle": "Tome 3",
                "imageLinks": {"thumbnail": "http://books.google.com/books/content?id=abc&printsec=frontcover&img=1&edge=curl"}}}]}""",
        )
        assertEquals("Naruto - Tome 3", book?.title)
        assertEquals("https://books.google.com/books/content?id=abc&printsec=frontcover&img=1", book?.cover)
        // Hôte inconnu : couverture ignorée, le titre reste.
        val evil = parseIsbnBook(
            """{"items": [{"volumeInfo": {"title": "Naruto", "imageLinks": {"thumbnail": "https://evil.example/x.jpg"}}}]}""",
        )
        assertEquals(ScannedBook("Naruto"), evil)
        assertNull(parseIsbnBook("""{"items": [{"volumeInfo": {"title": " "}}]}"""))
        // Titre borné.
        val long = parseIsbnBook("""{"items": [{"volumeInfo": {"title": "${"x".repeat(500)}"}}]}""")
        assertEquals(SeriesRepository.MAX_TITLE_LENGTH, long?.title?.length)
    }

    @Test
    fun `scan depuis la fiche, rapproché seulement de cette série`() {
        val naruto = Series(2, "Naruto", ownedVolumes = setOf(1))
        assertEquals(ScanMatch.InCollection(naruto, 3), matchScannedBookFor(naruto, "Naruto - Tome 3"))
        // Un autre livre n'est jamais rattaché à la série sans confirmation : numéro proposé, ou rien.
        assertEquals(ScanMatch.OtherBook(naruto, "Bleach - Tome 7", 7), matchScannedBookFor(naruto, "Bleach - Tome 7"))
        assertEquals(ScanMatch.OtherBook(naruto, "Akira", null), matchScannedBookFor(naruto, "Akira"))
    }

    @Test
    fun `couverture proposée, case cochée d'office seulement sans couverture choisie`() {
        val cover = "https://books.google.com/books/content?id=abc"
        val noCover = Series(1, "Naruto")
        val chosen = noCover.copy(cover = "https://books.google.com/books/content?id=old")
        assertEquals(cover, coverToOffer(noCover, cover))
        assertTrue(coverCheckedByDefault(noCover))
        assertEquals(cover, coverToOffer(chosen, cover))
        assertFalse(coverCheckedByDefault(chosen))
        // Déjà la sienne, ou pas de couverture : rien à proposer.
        assertNull(coverToOffer(chosen.copy(cover = cover), cover))
        assertNull(coverToOffer(noCover, null))
    }

    @Test
    fun `tome d'une série de la collection`() {
        val onePiece = Series(1, "One Piece", ownedVolumes = setOf(44))
        val naruto = Series(2, "Naruto")
        val shippuden = Series(3, "Naruto Shippuden")
        val match = matchScannedBook(listOf(onePiece, naruto), "One Piece - Tome 45") as ScanMatch.InCollection
        assertEquals(onePiece, match.series)
        assertEquals(45, match.volume)
        assertFalse(match.owned)
        assertTrue((matchScannedBook(listOf(onePiece), "ONE PIECE T44") as ScanMatch.InCollection).owned)
        // Le titre de série le plus précis l'emporte.
        assertEquals(
            shippuden,
            (matchScannedBook(listOf(naruto, shippuden), "Naruto Shippuden Vol. 2") as ScanMatch.InCollection).series,
        )
    }

    @Test
    fun `série inconnue, titre proposé sans le numéro du tome`() {
        assertEquals(
            ScanMatch.NewSeries("Frieren - Tome 3", "Frieren", 3),
            matchScannedBook(emptyList(), "Frieren - Tome 3"),
        )
        assertEquals("Blue Lock", suggestSeriesTitle("Blue Lock T12"))
        assertEquals("Dandadan", suggestSeriesTitle("Dandadan 22"))
        assertEquals("L'Attaque des Titans", suggestSeriesTitle("L'Attaque des Titans, vol. 34"))
        assertEquals("Akira", suggestSeriesTitle("Akira"))
    }
}
