package com.mangareminder.data

import com.mangareminder.data.SeriesRepository.Companion.fromJson
import com.mangareminder.data.SeriesRepository.Companion.toJson
import com.mangareminder.releases.SeriesReleases
import java.util.concurrent.Executor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WishlistTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val naruto = Series(1, "Naruto", totalVolumes = 5, ownedVolumes = setOf(1, 2))
    private val frieren = Series(2, "Frieren", totalVolumes = 10, wish = true)
    private val all = listOf(frieren, naruto)

    private fun store() = CollectionStore(
        SeriesRepository(tmp.root),
        Executor {
            it.run()
        },
        { 1_000L },
        afterSaved = {},
    )
        .also { it.load() }

    private fun titles(filter: ListFilter) = applyListOptions(all, filter, ListSort.TITLE) { false }.map { it.title }

    @Test
    fun `une envie n'apparaît que dans son filtre`() {
        assertEquals(listOf("Frieren"), titles(ListFilter.WISHLIST))
        listOf(ListFilter.ALL, ListFilter.INCOMPLETE, ListFilter.COMPLETE, ListFilter.WATCHED, ListFilter.LENT)
            .forEach { assertFalse(it.name, "Frieren" in titles(it)) }
    }

    @Test
    fun `une envie n'entre ni dans les statistiques ni dans la liste à acheter`() {
        val stats = collectionStats(all)
        assertEquals(1, stats.series)
        assertEquals(2, stats.ownedVolumes)
        assertEquals(3, stats.missingVolumes)
        assertEquals(listOf("Naruto"), shoppingList(all, emptyMap<Long, SeriesReleases>()).map { it.series.title })
    }

    @Test
    fun `le premier tome possédé fait passer l'envie dans la collection`() {
        val s = store()
        val id = s.addSeries("Frieren", 10, wish = true)!!
        assertTrue(s.series.value.single().wish)
        s.addVolumes(id, emptySet())
        assertTrue(s.series.value.single().wish)
        s.toggleVolume(id, 1)
        assertFalse(s.series.value.single().wish)
        assertEquals(setOf(1), s.series.value.single().ownedVolumes)
    }

    @Test
    fun `ajouter des tomes par plage fait aussi passer l'envie dans la collection`() {
        val s = store()
        val id = s.addSeries("Frieren", null, wish = true)!!
        s.addVolumes(id, setOf(1, 2))
        assertFalse(s.series.value.single().wish)
    }

    @Test
    fun `aller-retour dans le fichier, et ancienne sauvegarde sans le champ`() {
        assertEquals(all, fromJson(toJson(all)))
        assertFalse(toJson(listOf(naruto)).contains("wish"))
        assertFalse(fromJson("""[{"id":1,"title":"Naruto","owned":[1]}]""").single().wish)
    }

    @Test
    fun `une envie qui possède un tome n'est pas lue comme une envie`() {
        val json = """[{"id":1,"title":"Naruto","owned":[1],"wish":true}]"""
        assertFalse(fromJson(json).single().wish)
    }

    @Test
    fun `la modification ne garde l'envie que sans tome possédé`() {
        assertTrue(frieren.withDetails(frieren.details.copy(wish = true)).wish)
        assertFalse(frieren.withDetails(SeriesDetails(wish = false)).wish)
        assertFalse(naruto.withDetails(SeriesDetails(wish = true)).wish)
        assertTrue(frieren.details.canWish)
        assertFalse(naruto.details.canWish)
    }
}
