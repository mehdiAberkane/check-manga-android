package com.mangareminder.ui

import com.mangareminder.data.MAX_VOLUME
import com.mangareminder.data.Series
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfTest {
    private fun series(total: Int?, vararg owned: Int) =
        Series(id = 1, title = "Naruto", totalVolumes = total, ownedVolumes = owned.toSet())

    @Test
    fun `total connu, un emplacement par tome`() {
        assertEquals(72, shelfSize(series(72, 1, 2)))
        assertEquals("tome possédé au-delà du total", 74, shelfSize(series(72, 74)))
    }

    @Test
    fun `total inconnu, un emplacement vide pour le prochain tome`() {
        assertEquals(3, shelfSize(series(null, 1, 2)))
        assertEquals(1, shelfSize(series(null)))
        assertEquals(MAX_VOLUME, shelfSize(series(null, MAX_VOLUME)))
    }

    @Test
    fun `une seule rangée si tout tient`() {
        assertEquals(listOf(1..72), shelfRows(72, 76))
        assertEquals(listOf(1..1), shelfRows(1, 76))
        assertEquals(emptyList<IntRange>(), shelfRows(0, 76))
    }

    @Test
    fun `longue série, rangées de même longueur`() {
        assertEquals(listOf(1..55, 56..110), shelfRows(110, 76))
        assertEquals(listOf(1..38, 39..75), shelfRows(75, 74))
    }

    @Test
    fun `chaque tome apparaît une fois, sur quatre rangées au plus`() {
        for (count in 1..MAX_VOLUME) {
            for (perRow in listOf(0, 1, 40, 76)) {
                val rows = shelfRows(count, perRow)
                assertEquals((1..count).toList(), rows.flatten())
                assertTrue(rows.size <= 4)
            }
        }
    }
}
