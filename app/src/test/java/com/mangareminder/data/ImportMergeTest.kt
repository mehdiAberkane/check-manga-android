package com.mangareminder.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportMergeTest {

    @Test
    fun `séries rapprochées par titre, rien n'est retiré`() {
        val current = listOf(
            Series(
                5,
                "L'Attaque des Titans",
                totalVolumes = 34,
                ownedVolumes = setOf(1, 2),
                watched = true,
                cover = "mine",
            ),
        )
        val imported = listOf(
            Series(1, "l’attaque des titans", totalVolumes = 30, ownedVolumes = setOf(2, 3), cover = "other"),
        )
        val result = mergeCollections(current, imported)
        val series = result.series.single()
        assertEquals(setOf(1, 2, 3), series.ownedVolumes)
        assertEquals(34, series.totalVolumes)
        assertEquals("mine", series.cover)
        assertTrue(series.watched)
        assertEquals(5L, series.id)
        assertEquals(listOf(0, 1, 1), listOf(result.added, result.completed, result.volumesAdded))
    }

    @Test
    fun `série absente ajoutée avec un id libre`() {
        val result = mergeCollections(
            listOf(Series(7, "Naruto")),
            listOf(Series(7, "Bleach", ownedVolumes = setOf(1, 2)), Series(8, "BLEACH", ownedVolumes = setOf(3))),
        )
        assertEquals(listOf(7L, 8L), result.series.map { it.id })
        assertEquals(setOf(1, 2, 3), result.series[1].ownedVolumes)
        assertEquals(listOf(1, 0, 3), listOf(result.added, result.completed, result.volumesAdded))
    }

    @Test
    fun `un prêt rendu depuis la sauvegarde ne revient pas`() {
        val loan = Loan("Sam")
        val current = listOf(Series(1, "Naruto", ownedVolumes = setOf(1)))
        val imported = listOf(
            Series(
                1,
                "Naruto",
                ownedVolumes = setOf(1, 2),
                readVolumes = setOf(1),
                loans = mapOf(1 to loan, 2 to loan),
            ),
        )
        val series = mergeCollections(current, imported).series.single()
        assertEquals(mapOf(2 to loan), series.loans)
        assertEquals(setOf(1), series.readVolumes)
    }

    @Test
    fun `même sauvegarde, rien ne change`() {
        val current = listOf(Series(1, "Naruto", totalVolumes = 72, ownedVolumes = setOf(1)))
        assertTrue(mergeCollections(current, current).changesNothing)
    }

    @Test
    fun `nombre de séries borné`() {
        val result = mergeCollections(listOf(Series(1, "A")), listOf(Series(2, "B"), Series(3, "C")), maxSeries = 2)
        assertEquals(listOf("A", "B"), result.series.map { it.title })
        assertEquals(1, result.skipped)
    }

    @Test
    fun `la fusion garde la note de la collection et complète ce qui manque avec la sauvegarde`() {
        val current = Series(1, "Naruto", ownedVolumes = setOf(1), rating = 4)
        val backup = Series(2, "Naruto", ownedVolumes = setOf(1), rating = 2, comment = "à relire", location = "salon")
        val merged = mergeCollections(listOf(current), listOf(backup), 100).series.single()
        assertEquals(4, merged.rating)
        assertEquals("à relire", merged.comment)
        assertEquals("salon", merged.location)
    }
}
