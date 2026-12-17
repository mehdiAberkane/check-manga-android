package com.mangareminder.widget

import com.mangareminder.data.Series
import com.mangareminder.releases.Release
import com.mangareminder.releases.SeriesReleases
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NextReleaseTest {
    private val today = LocalDate.of(2026, 12, 17)

    private fun release(volume: Int, date: String?, cover: String? = null) =
        Release(volume, "Tome $volume", date, "test", null, cover)

    private fun watched(id: Long, title: String, cover: String? = null) =
        Series(id, title, ownedVolumes = setOf(1), watched = true, cover = cover)

    @Test
    fun `la sortie la plus proche, avec les jours restants`() {
        val series = listOf(watched(1, "A"), watched(2, "B"))
        val releases = mapOf(
            1L to SeriesReleases(0, listOf(release(2, "2027-01-10")), 0),
            2L to SeriesReleases(0, listOf(release(2, "2026-12-20")), 0),
        )
        val next = nextRelease(series, releases, today)!!
        assertEquals("B", next.title)
        assertEquals(2, next.volume)
        assertEquals(3, next.daysLeft)
        assertEquals(2L, next.seriesId)
    }

    @Test
    fun `date approximative, pas de jours restants`() {
        val releases = mapOf(1L to SeriesReleases(0, listOf(release(2, "2027-02")), 0))
        val next = nextRelease(listOf(watched(1, "A")), releases, today)!!
        assertNull(next.daysLeft)
        assertEquals("2027-02", next.date)
    }

    @Test
    fun `aucune sortie à paraître, série non surveillée ou tome déjà possédé`() {
        assertNull(nextRelease(emptyList(), emptyMap(), today))
        val unwatched = Series(1, "A", ownedVolumes = setOf(1), watched = false)
        val future = mapOf(1L to SeriesReleases(0, listOf(release(2, "2027-01-10")), 0))
        assertNull(nextRelease(listOf(unwatched), future, today))
        val owned = watched(1, "A").copy(ownedVolumes = setOf(1, 2))
        assertNull(nextRelease(listOf(owned), future, today))
        val past = mapOf(1L to SeriesReleases(0, listOf(release(2, "2026-12-01")), 0))
        assertNull(nextRelease(listOf(watched(1, "A")), past, today))
    }

    @Test
    fun `couverture choisie, sinon celle de la sortie, sinon automatique`() {
        val future = release(2, "2027-01-10", cover = "https://books.google.com/b.jpg")
        val releases = mapOf(
            1L to
                SeriesReleases(
                    0,
                    listOf(release(1, "2020-01-01", cover = "https://books.google.com/a.jpg"), future),
                    0,
                ),
        )
        assertEquals(
            "https://books.google.com/chosen.jpg",
            nextRelease(listOf(watched(1, "A", "https://books.google.com/chosen.jpg")), releases, today)!!.cover,
        )
        assertEquals("https://books.google.com/b.jpg", nextRelease(listOf(watched(1, "A")), releases, today)!!.cover)
        val noCover = mapOf(1L to SeriesReleases(0, listOf(release(2, "2027-01-10")), 0))
        assertNull(nextRelease(listOf(watched(1, "A")), noCover, today)!!.cover)
    }

    @Test
    fun `une sortie du jour même n'est plus à paraître`() {
        val releases = mapOf(1L to SeriesReleases(0, listOf(release(2, "2026-12-17")), 0))
        assertNull(nextRelease(listOf(watched(1, "A")), releases, today))
    }
}
