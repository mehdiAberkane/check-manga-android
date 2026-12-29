package com.mangareminder.releases

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenLibraryTest {
    @Test
    fun `seuls les livres de la série avec une image sont gardés`() {
        val json = """
            {"numFound": 7, "docs": [
              {"title": "Radiant", "cover_i": 10},
              {"title": "Radiant, tome 12", "cover_i": 12859400},
              {"title": "Radiant Child", "cover_i": 7905646},
              {"title": "The radiant dove", "cover_i": 12970489},
              {"title": "Radiant, tome 3"},
              {"title": "Radiant, tome 4", "cover_i": -1},
              {"title": "Radiant, tome 5", "cover_i": "../x"},
              "abc"
            ]}
        """.trimIndent()
        val covers = OpenLibrarySource.parse(json, "Radiant")
        assertEquals(listOf(null, 12), covers.map { it.volume })
        assertEquals("https://covers.openlibrary.org/b/id/12859400-M.jpg", covers[1].url)
        assertTrue(covers.all { isSafeCoverUrl(it.url) && it.source == "Open Library" })
    }

    @Test
    fun `réponse sans résultat`() {
        assertTrue(OpenLibrarySource.parse("""{"docs": []}""", "Radiant").isEmpty())
        assertTrue(OpenLibrarySource.parse("{}", "Radiant").isEmpty())
    }

    @Test
    fun `titre encodé dans l'adresse`() {
        val url = OpenLibrarySource.searchUrl("L'Été & moi").toString()
        assertTrue(url, url.startsWith("https://openlibrary.org/search.json?title=L%27%C3%89t%C3%A9+%26+moi&"))
    }

    @Test
    fun `sources réunies sans doublon, tomes d'abord`() {
        val a = CoverChoice("u1", "Google Books", "T3", 3)
        val b = CoverChoice("u2", "Open Library", "Naruto")
        val c = CoverChoice("u3", "Open Library", "T1", 1)
        assertEquals(listOf(c, a, b), mergeChoices(listOf(a, b, c, a.copy(title = "autre"))))
    }
}
