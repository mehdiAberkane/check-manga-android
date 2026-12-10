package com.mangareminder.releases

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeriesSuggestionTest {

    private val today = LocalDate.of(2026, 12, 8)

    private fun book(title: String, date: String? = null, cover: String? = null) = FoundBook(title, null, date, cover)

    @Test
    fun `regroupe par série, la plus fournie d'abord`() {
        val found = groupSeries(
            listOf(
                book("Samurai Deeper Kyo Star Edition - Tome 3", "2025-08-29", cover = "c3"),
                book("Hero Skill : Achats en ligne T03", "2025-08-20"),
                book("Hero Skill : Achats en ligne Tome 1", "2020-03-18", cover = "c1"),
                book("Hero Skill : Achats en ligne T11", "2026-02-05", cover = "c11"),
                book("Kyo - 20 ans, le livre-anniversaire"),
            ),
            today,
        )
        assertEquals(listOf("Hero Skill : Achats en ligne", "Samurai Deeper Kyo Star Edition"), found.map { it.title })
        assertEquals(11, found[0].lastVolume)
        assertEquals("c1", found[0].cover)
    }

    @Test
    fun `un tome à venir n'est pas compté comme paru`() {
        val found =
            groupSeries(listOf(book("Frieren Tome 14", "2027-01-05"), book("Frieren Tome 13", "2026-10-01")), today)
        assertEquals(13, found.single().lastVolume)
        assertNull(groupSeries(listOf(book("Frieren Tome 14", "2027-01-05")), today).single().lastVolume)
    }

    @Test
    fun `édition originale rattachée à la série`() {
        val found =
            groupSeries(listOf(book("One Piece - Édition originale - Tome 105"), book("One Piece Tome 104")), today)
        assertEquals("One Piece", found.single().title)
        assertEquals(105, found.single().lastVolume)
    }

    @Test
    fun `nombre de propositions limité`() {
        val books = (1..20).map { book("Série numéro$it Tome 1") }
        assertEquals(MAX_SUGGESTIONS, groupSeries(books, today).size)
    }

    @Test
    fun `réponse lue, livres étrangers écartés`() {
        val json = """{"items":[
            {"volumeInfo":{"title":"Naruto Tome 1","language":"fr","publishedDate":"2002-03-07T00:00:00+01:00",
              "imageLinks":{"thumbnail":"http://evil.example/x.jpg"}}},
            {"volumeInfo":{"title":"Naruto 1","language":"ja"}}
        ]}"""
        val books = parseFoundBooks(json)
        assertEquals(listOf("Naruto Tome 1"), books.map { it.title })
        assertEquals("2002-03-07", books[0].date)
        assertNull(books[0].cover)
    }
}
