package com.mangareminder.releases

import com.mangareminder.data.Series
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

class CheckSeriesTest {

    private val series = listOf(Series(1, "A"), Series(2, "B"), Series(3, "C"))

    @Test
    fun `les séries vérifiées il y a le plus longtemps passent d'abord`() {
        val asked = mutableListOf<Long>()
        val checkedAt = mapOf(1L to 300L, 2L to 100L, 3L to 200L)
        checkSeries(series, { checkedAt.getValue(it.id) }, {
            asked.add(it.id)
            emptyList()
        }) { _, _ -> }
        assertEquals(listOf(2L, 3L, 1L), asked)
    }

    @Test
    fun `aucune requête après un dépassement de quota`() {
        val asked = mutableListOf<Long>()
        val failures = checkSeries(
            series,
            { 0 },
            {
                asked.add(it.id)
                if (it.id == 2L) throw HttpStatusException(429)
                emptyList()
            },
        ) { _, _ -> }
        assertEquals(listOf(1L, 2L), asked)
        assertEquals(listOf(CheckFailure.QUOTA, CheckFailure.QUOTA), failures)
    }

    @Test
    fun `une panne sur une série n'arrête pas les suivantes`() {
        val found = mutableListOf<Long>()
        val failures = checkSeries(
            series,
            { 0 },
            { if (it.id == 1L) throw IOException("réseau") else emptyList() },
        ) { s, _ -> found.add(s.id) }
        assertEquals(listOf(2L, 3L), found)
        assertEquals(listOf(CheckFailure.NETWORK), failures)
    }
}
