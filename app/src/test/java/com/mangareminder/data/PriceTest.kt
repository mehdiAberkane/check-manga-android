package com.mangareminder.data

import com.mangareminder.data.SeriesRepository.Companion.fromJson
import com.mangareminder.data.SeriesRepository.Companion.fromStorage
import com.mangareminder.data.SeriesRepository.Companion.toJson
import com.mangareminder.releases.Release
import java.util.concurrent.Executor
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PriceTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun entry(extra: String) = """[{"id":1,"title":"Naruto","owned":[1,2],$extra"total":5}]"""

    @Test
    fun `saisie et affichage des prix`() {
        assertEquals(750, parsePrice("7,5"))
        assertEquals(750, parsePrice("7.50"))
        assertEquals(800, parsePrice(" 8 "))
        assertEquals(705, parsePrice("7,05"))
        assertEquals(0, parsePrice("0"))
        assertEquals(MAX_PRICE_CENTS, parsePrice("1000"))
        listOf("", "abc", "-3", "7,555", "1000,01", "12345", "7,").forEach { assertNull(it, parsePrice(it)) }
        assertEquals("7,50 €", formatPrice(750))
        assertEquals("0,05 €", formatPrice(5))
        assertEquals("7,50", priceInput(750))
        assertEquals("", priceInput(null))
    }

    @Test
    fun `le prix du tome l'emporte sur celui de la série`() {
        val s = Series(1, "A", price = 700).withVolumePrice(3, 1200)
        assertEquals(1200, s.priceOf(3))
        assertEquals(700, s.priceOf(4))
        assertNull(Series(1, "A").priceOf(1))
        assertEquals(700, s.withVolumePrice(3, null).priceOf(3))
        assertEquals(
            s,
            s.withVolumePrice(3, -1).withVolumePrice(0, 100).withVolumePrice(2, MAX_PRICE_CENTS + 1).let {
                it.withVolumePrice(3, 1200)
            },
        )
    }

    @Test
    fun `aller-retour dans le fichier, ancienne sauvegarde sans prix`() {
        val series = listOf(
            Series(
                1,
                "Naruto",
                totalVolumes = 5,
                ownedVolumes = setOf(1, 2),
                price = 750,
                volumePrices = mapOf(2 to 1500),
                bought = mapOf(1 to "2026-11", 2 to "2026-12"),
            ),
            Series(2, "Bleach"),
        )
        assertEquals(series, fromJson(toJson(series)))
        val old = fromJson(entry("")).single()
        assertNull(old.price)
        assertTrue(old.volumePrices.isEmpty() && old.bought.isEmpty())
        assertFalse(toJson(listOf(Series(1, "A"))).contains("price"))
    }

    @Test
    fun `prix négatif ou absurde refusé à l'import, ignoré dans series json`() {
        listOf(
            entry(""""price":-1,"""),
            entry(""""price":100001,"""),
            entry(""""prices":[{"volume":1,"price":-5}],"""),
            entry(""""prices":[{"volume":0,"price":500}],"""),
            entry(""""bought":[{"volume":1,"month":"2026-13"}],"""),
            entry(""""bought":[{"volume":1,"month":"hier"}],"""),
        ).forEach { json -> assertThrows(json, JSONException::class.java) { fromJson(json) } }
        val lenient =
            fromStorage(
                entry(""""price":-1,"prices":[{"volume":1,"price":999999}],"bought":[{"volume":1,"month":"x"}],"""),
            )
        assertNull(lenient.single().price)
        assertTrue(lenient.single().volumePrices.isEmpty())
        assertTrue(lenient.single().bought.isEmpty())
    }

    @Test
    fun `le mois d'achat est noté à l'entrée du tome et effacé à sa sortie`() {
        val store =
            CollectionStore(SeriesRepository(tmp.root), Executor { it.run() }, { 1_800_000_000_000L }, afterSaved = {})
        store.load()
        val id = store.addSeries("Naruto", 5)!!
        store.toggleVolume(id, 1)
        store.addVolumes(id, setOf(1, 2))
        val month = store.series.value.single().bought
        assertEquals(setOf(1, 2), month.keys)
        // Un tome déjà possédé garde son mois d'origine.
        assertEquals(month[1], store.series.value.single().bought[1])
        assertTrue(month.values.all { isValidMonth(it) })
        store.toggleVolume(id, 2)
        assertEquals(setOf(1), store.series.value.single().bought.keys)
        store.setVolumePrice(id, 3, 900)
        assertEquals(900, store.series.value.single().priceOf(3))
        assertEquals(LoadResult.Ok(store.series.value), SeriesRepository(tmp.root).load())
    }

    @Test
    fun `liste à acheter, total des prix connus`() {
        val naruto = Series(1, "Naruto", totalVolumes = 5, ownedVolumes = setOf(1, 2), price = 750)
            .withVolumePrice(5, 1000)
        val bleach = Series(2, "Bleach", totalVolumes = 3, ownedVolumes = setOf(1)) // sans prix
        val entries = shoppingList(listOf(naruto, bleach), emptyMap())
        // Naruto : 3 (7,50) + 4 (7,50) + 5 (10,00) ; Bleach ne compte pas.
        assertEquals(2500, shoppingTotal(entries))
        val watched = naruto.copy(watched = true)
        val releases = mapOf(
            1L to com.mangareminder.releases.SeriesReleases(0, listOf(Release(6, "T6", "2027-01-01", "t", null)), 0),
        )
        assertEquals(3250, shoppingTotal(shoppingList(listOf(watched), releases)))
    }

    @Test
    fun `statistiques, valeur et dépense par mois`() {
        val naruto = Series(
            1,
            "Naruto",
            ownedVolumes = setOf(1, 2, 3),
            price = 700,
            bought = mapOf(
                1 to "2026-10",
                2 to "2026-12",
                3 to "2026-12",
            ),
        ).withVolumePrice(3, 1000)
        val bleach = Series(2, "Bleach", ownedVolumes = setOf(1), bought = mapOf(1 to "2026-12")) // sans prix
        val wish = Series(3, "Frieren", price = 900, wish = true)
        val stats = collectionStats(listOf(naruto, bleach, wish))
        assertEquals(700 + 700 + 1000, stats.collectionValue)
        assertEquals(listOf(MonthlySpending("2026-12", 1700), MonthlySpending("2026-10", 700)), stats.monthlySpending)
        assertEquals(0, collectionStats(listOf(bleach)).collectionValue)
    }

    @Test
    fun `la fusion garde les prix de la collection et complète les autres`() {
        val mine = Series(1, "Naruto", ownedVolumes = setOf(1), price = 700, volumePrices = mapOf(1 to 800))
        val theirs = Series(
            9,
            "Naruto",
            ownedVolumes = setOf(1, 2),
            price = 999,
            volumePrices = mapOf(1 to 1, 2 to 1200),
            bought = mapOf(1 to "2026-01", 2 to "2026-02"),
        )
        val merged = mergeCollections(listOf(mine), listOf(theirs)).series.single()
        assertEquals(700, merged.price)
        assertEquals(mapOf(1 to 800, 2 to 1200), merged.volumePrices)
        assertEquals(mapOf(2 to "2026-02"), merged.bought)
    }
}
