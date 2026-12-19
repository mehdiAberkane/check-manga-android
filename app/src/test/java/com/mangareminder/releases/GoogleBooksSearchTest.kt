package com.mangareminder.releases

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class GoogleBooksSearchTest {

    @Test
    fun `recherche par titre puis libre, sans tri par date`() {
        val queries = GoogleBooksSource.searchQueries("Hero Skill: Achat en ligne")
        assertEquals(2, queries.size)
        assertEquals(
            "intitle%3A%22Hero+Skill%3A+Achat+en+ligne%22&langRestrict=fr&printType=books&maxResults=40",
            queries[0],
        )
        assertEquals("Hero+Skill%3A+Achat+en+ligne&printType=books&maxResults=40", queries[1])
        queries.forEach { assertFalse("orderBy" in it) }
    }

    @Test
    fun `dates avec une heure et livres en français seulement`() {
        val json = """{"items":[
            {"volumeInfo":{"title":"Samurai Deeper Kyo Tome 11","language":"fr","publishedDate":"2026-12-11T00:00:00+01:00"}},
            {"volumeInfo":{"title":"Samurai Deeper Kyo 38","language":"ja","publishedDate":"2006-07"}}
        ]}"""
        val releases = GoogleBooksSource.parse(json, "Samurai Deeper Kyo")
        assertEquals(listOf(11), releases.map { it.volume })
        assertEquals("2026-12-11", releases[0].date)
    }

    @Test
    fun `un s d'écart toléré dans un titre long seulement`() {
        assertEquals(3, extractVolume("Hero Skill : Achats en ligne T03", "Hero Skill: Achat en ligne"))
        assertEquals(9, extractVolume("Hero Skill : Achat en ligne Tome 9", "Hero Skill: Achats en ligne"))
        assertNull(extractVolume("One Pieces Tome 3", "One Piece"))
        assertNull(extractVolume("Hero Skill : Ventes en ligne T03", "Hero Skill: Achat en ligne"))
        assertNull(extractVolume("Hero Skill T03", "Hero Skill: Achat en ligne"))
    }

    @Test
    fun `réédition ignorée et couverture conservée`() {
        val merged = mergeReleases(
            listOf(
                Release(1, "T01", "2025-08-20", "test", null, cover = "c"),
                Release(1, "Tome 1", "2020-03-18", "test", null),
            ),
        )
        assertEquals("2020-03-18", merged.single().date)
        assertEquals("c", merged.single().cover)
    }

    private fun isbnOf(identifiers: String, saleInfo: String = "{}"): String? {
        val json = """{"items":[{"saleInfo":$saleInfo,"volumeInfo":{"title":"One Piece Tome 3","language":"fr",
            "industryIdentifiers":$identifiers}}]}"""
        return GoogleBooksSource.parse(json, "One Piece").single().isbn
    }

    @Test
    fun `ISBN d'un e-book ignoré, le tome reste trouvé`() {
        val isbn = """[{"type":"ISBN_13","identifier":"9782723489775"}]"""
        assertNull(isbnOf(isbn, """{"isEbook":true,"saleability":"FOR_SALE"}"""))
        assertEquals("9782723489775", isbnOf(isbn, """{"isEbook":false}"""))
        assertEquals("9782723489775", isbnOf(isbn, """{"isEbook":"oui"}"""))
    }

    @Test
    fun `la fusion garde l'ISBN papier quand l'e-book vient en premier`() {
        val json = """{"items":[
            {"saleInfo":{"isEbook":true},"volumeInfo":{"title":"One Piece Tome 3","language":"fr",
              "industryIdentifiers":[{"type":"ISBN_13","identifier":"9791032712345"}]}},
            {"saleInfo":{"isEbook":false},"volumeInfo":{"title":"One Piece Tome 3","language":"fr",
              "industryIdentifiers":[{"type":"ISBN_13","identifier":"9782723489775"}]}}]}"""
        assertEquals("9782723489775", mergeReleases(GoogleBooksSource.parse(json, "One Piece")).single().isbn)
    }

    @Test
    fun `ISBN_13 préféré à ISBN_10`() {
        val both = """[{"type":"ISBN_10","identifier":"2723489779"},{"type":"ISBN_13","identifier":"9782723489775"}]"""
        assertEquals("9782723489775", isbnOf(both))
    }

    @Test
    fun `ISBN_10 seul gardé`() {
        assertEquals(
            "2723489779",
            isbnOf("""[{"type":"OTHER","identifier":"UOM:39015"},{"type":"ISBN_10","identifier":"2723489779"}]"""),
        )
    }

    @Test
    fun `sans identifiant ou identifiant piégé, pas d'ISBN`() {
        assertNull(isbnOf("[]"))
        assertNull(isbnOf("\"pas un tableau\""))
        assertNull(isbnOf("""[{"type":"ISBN_13","identifier":"97827234897AB"}]"""))
        assertNull(isbnOf("""[{"type":"ISBN_13","identifier":"9782723489776"}]"""))
        assertNull(isbnOf("""[{"type":"ISBN_13","identifier":"${"9".repeat(5000)}9782723489775"}]"""))
        // Un mauvais ISBN_13 n'empêche pas de garder un ISBN_10 valide.
        assertEquals(
            "2723489779",
            isbnOf("""[{"type":"ISBN_13","identifier":"abc"},{"type":"ISBN_10","identifier":"2723489779"}]"""),
        )
    }

    @Test
    fun `fusion garde le premier ISBN connu`() {
        val merged = mergeReleases(
            listOf(
                Release(1, "T01", "2025-08-20", "test", null),
                Release(1, "Tome 1", "2020-03", "test", null, isbn = "9782723489775"),
            ),
        )
        assertEquals("9782723489775", merged.single().isbn)
    }
}
