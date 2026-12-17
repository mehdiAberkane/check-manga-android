package com.mangareminder.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CollectionCsvTest {

    private val labels = CsvLabels(
        columns = listOf(
            "Titre",
            "Possédés",
            "Tomes",
            "Manquants",
            "Total",
            "Parution",
            "Note",
            "Emplacement",
            "Commentaire",
        ),
        status = {
            when (it) {
                PublicationStatus.ONGOING -> "En cours"
                PublicationStatus.FINISHED -> "Terminée"
                PublicationStatus.PAUSED -> "En pause"
            }
        },
    )

    private fun lines(series: List<Series>) = collectionCsv(series, labels).removePrefix(CSV_BOM).split("\r\n")

    @Test
    fun `fichier pour un tableur, avec marque UTF-8, séparateur point-virgule et fins de ligne CRLF`() {
        val csv = collectionCsv(listOf(Series(1, "Été", totalVolumes = 3, ownedVolumes = setOf(1, 3))), labels)
        assertTrue(csv.startsWith(CSV_BOM))
        assertEquals(
            listOf(
                "Titre;Possédés;Tomes;Manquants;Total;Parution;Note;Emplacement;Commentaire",
                "Été;2;1, 3;2;3;En cours;;;",
                "",
            ),
            lines(listOf(Series(1, "Été", totalVolumes = 3, ownedVolumes = setOf(1, 3)))),
        )
    }

    @Test
    fun `un titre qui commence par un signe de formule n'est pas interprété comme une formule`() {
        listOf("=1+1", "+33", "-2", "@SOMME(A1)", "\t=1", "\r=1").forEach { title ->
            val cell = lines(listOf(Series(1, title)))[1].substringBefore(";")
            assertTrue("$title : $cell", cell.trimStart('"').startsWith("'"))
        }
        // Un titre à la fois formule et guillemets : protégé puis entre guillemets.
        assertEquals(
            "\"'=HYPERLINK(\"\"x\"\")\"",
            lines(listOf(Series(1, "=HYPERLINK(\"x\")")))[1].substringBefore(";"),
        )
    }

    @Test
    fun `l'emplacement et le commentaire sont protégés eux aussi`() {
        val row = lines(listOf(Series(1, "A", location = "=cmd", comment = "@x")))[1]
        assertTrue(row, row.endsWith(";'=cmd;'@x"))
    }

    @Test
    fun `une cellule avec un point-virgule, un guillemet ou un saut de ligne est entre guillemets`() {
        val csv = collectionCsv(listOf(Series(1, "A;B", comment = "dit \"oui\"\npuis non")), labels)
        assertTrue(csv, csv.contains("\"A;B\""))
        assertTrue(csv, csv.contains("\"dit \"\"oui\"\"\npuis non\""))
    }

    @Test
    fun `une série sans total liste ses trous, et un texte ordinaire reste tel quel`() {
        val row = lines(
            listOf(Series(1, "One Piece", ownedVolumes = setOf(1, 2, 5), rating = 5, location = "salon")),
        )[1]
        assertEquals("One Piece;3;1-2, 5;3-4;;En cours;5;salon;", row)
    }

    @Test
    fun `des en-têtes en trop ou en moins sont refusés`() {
        val short = CsvLabels(listOf("Titre"), labels.status)
        val error = runCatching { collectionCsv(emptyList(), short) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }
}
